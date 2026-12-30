package app.cuelens.domain

import java.io.*
import java.net.InetAddress
import java.security.*
import java.security.interfaces.ECPublicKey
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

enum class StudioRole { Camera, Reader }

// A hotspot may have a local interface but no default route or Android Network.
fun sameLan(local: InetAddress, target: InetAddress, prefix: Int): Boolean {
    if (prefix !in 1..32 || local.address.size != 4 || target.address.size != 4) return false
    val left = java.nio.ByteBuffer.wrap(local.address).int
    val right = java.nio.ByteBuffer.wrap(target.address).int
    return ((left xor right) ushr (32 - prefix)) == 0
}

data class LocalEndpoint(val ip: String, val port: Int) {
    init {
        require(port in 1024..65535)
        val pieces = ip.split('.')
        require(pieces.size == 4 && pieces.all {
            it.length in 1..3 && it.toIntOrNull() in 0..255 && it.toInt().toString() == it
        })
        require(InetAddress.getByAddress(pieces.map { it.toInt().toByte() }.toByteArray()).isSiteLocalAddress)
    }
    override fun toString() = "$ip:$port"
}

class Invitation(val endpoint: LocalEndpoint, val pin: String, val code: String) {
    init {
        require(validPin(pin) && (code.isEmpty() || code.matches(Regex("[0-9]{10}"))))
    }
    fun qr(): String {
        require(code.isNotEmpty())
        return "CL1|$endpoint|$pin|$code"
    }

    companion object {
        fun validPin(value: String) = value.matches(Regex("[0-9A-F]{32}"))
        fun parse(value: String): Invitation {
            require(value.length in 48..80)
            val fields = value.split('|')
            require(fields.size == 4 && fields[0] == "CL1")
            val address = fields[1]
            val endpoint = LocalEndpoint(address.substringBefore(':'), address.substringAfter(':').toInt())
            return Invitation(endpoint, fields[2], fields[3]).also { require(it.qr() == value) }
        }
    }
}

class InvitationGate(private val code: String, private val until: Long) {
    @Volatile private var tries = 5
    fun active(now: Long) = tries > 0 && now < until
    fun redeem(candidate: String, now: Long): Boolean {
        if (!active(now)) return false
        tries--
        if (!MessageDigest.isEqual(code.encodeToByteArray(), candidate.encodeToByteArray())) return false
        tries = 0
        return true
    }
}

object PeerProof {
    private val random = SecureRandom()
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    fun challenge(): String = encoder.encodeToString(ByteArray(32).also(random::nextBytes))
    fun code() = buildString { repeat(10) { append(random.nextInt(10)) } }
    fun fingerprint(key: PublicKey): String = MessageDigest.getInstance("SHA-256")
        .digest(key.encoded).take(16).joinToString("") { "%02X".format(it) }

    private fun transcript(camera: String, nonce: String, key: String, code: String): ByteArray {
        require(Invitation.validPin(camera) && nonce.matches(Regex("[a-zA-Z0-9_-]{43}")))
        require(code.isEmpty() || code.matches(Regex("[0-9]{10}")))
        return "CueLens/1/reader|$camera|$nonce|$key|$code".encodeToByteArray()
    }

    fun sign(pair: KeyPair, camera: String, nonce: String, code: String): List<String> {
        val key = encoder.encodeToString(pair.public.encoded)
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(pair.private)
        signer.update(transcript(camera, nonce, key, code))
        return listOf(key, code, encoder.encodeToString(signer.sign()))
    }

    fun verify(fields: List<String>, camera: String, nonce: String): String {
        require(fields.size == 3 && fields[0].length <= 128 && fields[2].length <= 100)
        val (key, code, signature) = fields
        val bytes = Base64.getUrlDecoder().decode(key)
        val public = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes)) as ECPublicKey
        require(public.params.curve.field.fieldSize == 256 && bytes.contentEquals(public.encoded))
        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(public)
        verifier.update(transcript(camera, nonce, key, code))
        require(verifier.verify(Base64.getUrlDecoder().decode(signature)))
        return fingerprint(public)
    }
}

enum class Operation(val id: Int, val count: Int) {
    Challenge(1, 1), Proof(2, 3), Ready(3, 0), Denied(4, 0),
    Poll(5, 4), Reply(6, 4), Control(7, 6), Report(8, 6)
}

class Packet(val op: Operation, val fields: List<String>)

// Each direction owns an independent sequence number, reset only after a fresh TLS handshake.
class PairStream(input: InputStream, output: OutputStream) {
    private val source = DataInputStream(input)
    private val sink = DataOutputStream(output)
    private var received = 0L
    private var sent = 0L

    fun write(op: Operation, fields: List<String> = emptyList()) {
        require(fields.size == op.count)
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeByte(1)
            out.writeByte(op.id)
            out.writeLong(++sent)
            for (field in fields) {
                val encoded = field.encodeToByteArray(throwOnInvalidSequence = true)
                out.writeInt(encoded.size)
                out.write(encoded)
            }
        }
        require(bytes.size() <= 1_048_576)
        sink.writeInt(bytes.size())
        bytes.writeTo(sink)
        sink.flush()
    }

    fun read(auth: Boolean = false): Packet {
        val size = source.readInt()
        require(size in 10..(if (auth) 1024 else 1_048_576))
        val data = DataInputStream(ByteArray(size).also { source.readFully(it) }.inputStream())
        require(data.readUnsignedByte() == 1)
        val id = data.readUnsignedByte()
        val op = Operation.entries.single { it.id == id }
        require(data.readLong() == received + 1)
        val fields = List(op.count) {
            val length = data.readInt()
            require(length in 0..data.available())
            ByteArray(length).also { data.readFully(it) }.decodeToString(throwOnInvalidSequence = true)
        }
        require(data.available() == 0)
        received++
        return Packet(op, fields)
    }
}

class SessionWindow(private val deadline: Long) {
    fun live(now: Long) = now < deadline
    fun retryMillis(attempt: Int) = minOf(8_000L, 500L shl attempt.coerceIn(0, 4))
}

// The sender holds at most one unacknowledged snapshot. Receipt numbers survive redial.
class Receipts {
    private var last = 0L
    fun accept(number: Long): Boolean {
        require(number > 0)
        if (number <= last) return false
        last = number
        return true
    }
}
