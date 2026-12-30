package app.cuelens.connectivity

import app.cuelens.domain.*
import java.io.IOException
import java.security.KeyPair

internal class Refused : IOException()
internal object StudioProtocol {
    suspend fun accept(stream: PairStream, pin: String, approve: suspend (String, String) -> Boolean): String {
        val nonce = PeerProof.challenge()
        stream.write(Operation.Challenge, listOf(nonce))
        val proof = stream.read(auth = true)
        require(proof.op == Operation.Proof)
        val peer = PeerProof.verify(proof.fields, pin, nonce)
        if (!approve(peer, proof.fields[1])) {
            stream.write(Operation.Denied)
            throw Refused()
        }
        stream.write(Operation.Ready)
        return peer
    }

    fun join(stream: PairStream, key: KeyPair, invite: Invitation) {
        val challenge = stream.read(auth = true)
        require(challenge.op == Operation.Challenge)
        stream.write(Operation.Proof, PeerProof.sign(key, invite.pin, challenge.fields.single(), invite.code))
        if (stream.read(auth = true).op != Operation.Ready) throw Refused()
    }
}

internal enum class Delivery { None, Sending, Delivered }

// A random sender epoch distinguishes a new app session from a redial of the same session.
internal class Exchange {
    private val epoch = PeerProof.challenge()
    private var next = 0L
    private var toSend = ""
    private var data = ""
    private var ack = ""
    private var retryAt = 0L
    private val receipts = mutableMapOf<String, Receipts>()
    @Synchronized fun enqueue(snapshot: Snapshot) {
        check(toSend.isEmpty())
        data = snapshot.encode()
        retryAt = 0
        toSend = "$epoch.${++next}"
    }
    @Synchronized fun fields(status: String, now: Long = android.os.SystemClock.elapsedRealtime()): List<String> {
        // A full inbox withholds its receipt. Keep control traffic independent of large retries.
        if (toSend.isEmpty() || now < retryAt) return listOf(ack, "", "", status)
        retryAt = now + 3000
        return listOf(ack, toSend, data, status)
    }

    @Synchronized fun receive(fields: List<String>, room: Boolean = true, delivered: () -> Unit): Snapshot? {
        val (confirmation, id, text) = fields
        require(confirmation.length <= 64 && id.length <= 64 && text.isEmpty() == id.isEmpty())
        if (confirmation.isNotEmpty() && confirmation == toSend) {
            data = ""
            toSend = ""
            delivered()
        }
        if (id.isEmpty() || !room) return null
        val source = id.substringBefore('.')
        require(source.matches(Regex("[A-Za-z0-9_-]{43}")) && (source in receipts || receipts.size < 32))
        val number = id.substringAfter('.').toLong()
        require(id == "$source.$number" && number > 0)
        if (id == ack) return null
        val snapshot = Snapshot.decode(text)
        require(receipts.getOrPut(source) { Receipts() }.accept(number))
        ack = id
        return snapshot
    }
}
