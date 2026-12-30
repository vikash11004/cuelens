package app.cuelens.connectivity

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import app.cuelens.domain.Invitation
import app.cuelens.domain.PeerProof
import app.cuelens.domain.StudioRole
import java.net.Socket
import java.security.*
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import javax.net.ssl.*

internal class Identity private constructor(val pair: KeyPair, private val certificate: X509Certificate) {
    val pin = PeerProof.fingerprint(pair.public)

    fun server(): SSLContext {
        val manager = object : X509ExtendedKeyManager() {
            override fun chooseServerAlias(keyType: String, issuers: Array<out Principal>?, socket: Socket?) =
                "studio".takeIf { keyType == "EC" }
            override fun getServerAliases(keyType: String, issuers: Array<out Principal>?) =
                arrayOf("studio").takeIf { keyType == "EC" }
            override fun getPrivateKey(alias: String) = pair.private.takeIf { alias == "studio" }
            override fun getCertificateChain(alias: String) = arrayOf(certificate).takeIf { alias == "studio" }
            override fun getClientAliases(type: String, issuers: Array<out Principal>?) = null
            override fun chooseClientAlias(types: Array<out String>?, issuers: Array<out Principal>?, socket: Socket?) = null
        }
        return SSLContext.getInstance("TLS").apply { init(arrayOf(manager), null, null) }
    }

    companion object {
        @Synchronized
        fun load(alias: String = "cuelens-studio-v1"): Identity {
            val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (!keys.containsAlias(alias)) {
                val spec = KeyGenParameterSpec.Builder(alias,
                    KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_NONE)
                    .setCertificateNotBefore(Date(0))
                    .setCertificateNotAfter(Date(4102444800000L)).build()
                KeyPairGenerator.getInstance("EC", "AndroidKeyStore").apply {
                    initialize(spec)
                    generateKeyPair()
                }
            }
            val cert = keys.getCertificate(alias) as X509Certificate
            cert.checkValidity()
            cert.verify(cert.publicKey)
            return Identity(KeyPair(cert.publicKey, keys.getKey(alias, null) as PrivateKey), cert)
        }

        // Peer certificates are self-signed. The out-of-band SPKI pin is the trust
        // anchor, never a network-provided CA. Check dates, pin and self-signature
        // before any application data. StudioDeviceTest verifies wrong-pin rejection.
        @android.annotation.SuppressLint("CustomX509TrustManager")
        fun client(pin: String): SSLContext {
            require(Invitation.validPin(pin))
            val trust = object : X509TrustManager {
                override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
                override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) {
                    throw CertificateException("Server authentication only")
                }
                override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) {
                    val leaf = chain.singleOrNull() ?: throw CertificateException("Expected one pinned identity")
                    if (leaf.publicKey.algorithm != "EC" || PeerProof.fingerprint(leaf.publicKey) != pin) {
                        throw CertificateException("Camera identity mismatch")
                    }
                    leaf.checkValidity()
                    try {
                        leaf.verify(leaf.publicKey)
                    } catch (failure: GeneralSecurityException) {
                        throw CertificateException("Invalid identity", failure)
                    }
                }
            }
            return SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
        }
    }
}

// A public pin is the only durable trust record. Never persist codes, addresses or scripts here.
internal class Trust(context: Context, name: String = "studio_v1") {
    private val prefs by lazy { context.getSharedPreferences(name, Context.MODE_PRIVATE) }
    fun peer(role: StudioRole) = prefs.getString(role.name, null)?.takeIf(Invitation::validPin)
    fun remember(role: StudioRole, pin: String) {
        require(Invitation.validPin(pin))
        persist { putString(role.name, pin) }
    }
    fun clear() = persist { clear() }

    // KTX edit returns Unit. Require the actual disk commit result for a trust change.
    private fun persist(change: android.content.SharedPreferences.Editor.() -> Unit) {
        val editor = prefs.edit()
        editor.change()
        check(editor.commit())
    }
}

internal fun handshake(socket: SSLSocket, client: Boolean): PairStreamHandle {
    socket.useClientMode = client
    socket.enabledProtocols = arrayOf("TLSv1.3")
    socket.sslParameters = socket.sslParameters.apply { applicationProtocols = arrayOf("cuelens/2") }
    socket.soTimeout = 6_000
    socket.tcpNoDelay = true
    socket.startHandshake()
    return PairStreamHandle(socket)
}

internal class PairStreamHandle(val socket: SSLSocket) {
    val controls = socket.applicationProtocol == "cuelens/2"
    val stream = app.cuelens.domain.PairStream(socket.inputStream, socket.outputStream)
}
