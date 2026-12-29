package app.cuelens.domain

import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

class PairProtocolTest {
    @Test fun hotspotRoutesRespectActualSubnetMask() {
        val local = java.net.InetAddress.getByName("192.168.25.129")
        fun match(host: String, prefix: Int) = sameLan(local, java.net.InetAddress.getByName(host), prefix)
        assertTrue(match("192.168.25.150", 25))
        assertFalse(match("192.168.25.126", 25))
        assertTrue(match("192.168.25.126", 24))
        assertFalse(match("192.168.24.129", 24))
        assertTrue(match("192.168.25.129", 32))
        assertFalse(match("192.168.25.130", 32))
        assertFalse(match("192.168.25.129", 0))
        assertFalse(match("::1", 24))
    }

    private fun identity() = KeyPairGenerator.getInstance("EC").apply {
        initialize(ECGenParameterSpec("secp256r1"))
    }.generateKeyPair()

    @Test fun readerProofIsBoundToBothIdentitiesCodeAndFreshChallenge() {
        val camera = PeerProof.fingerprint(identity().public)
        val reader = identity()
        val challenge = PeerProof.challenge()
        val code = PeerProof.code()
        val fields = PeerProof.sign(reader, camera, challenge, code)
        val original = PeerProof.fingerprint(reader.public)
        assertEquals(original, PeerProof.verify(fields, camera, challenge))
        assertThrows(Exception::class.java) { PeerProof.verify(fields, camera, PeerProof.challenge()) }
        assertThrows(Exception::class.java) { PeerProof.verify(fields, original, challenge) }
        assertThrows(Exception::class.java) { PeerProof.verify(listOf(fields.first(), "", fields.last()), camera, challenge) }
        val intruder = PeerProof.sign(identity(), camera, challenge, code)
        assertNotEquals(original, PeerProof.verify(intruder, camera, challenge))
        assertThrows(Exception::class.java) { PeerProof.verify(listOf(fields.first(), code, intruder.last()), camera, challenge) }
    }

    @Test fun qrRoundTripAndNonLocalRejection() {
        val text = Invitation(LocalEndpoint("192.168.1.24", 43321), PeerProof.fingerprint(identity().public),
            PeerProof.code()).qr()
        assertEquals(text, Invitation.parse(text).qr())
        for (host in listOf("8.8.8.8", "example.org", "127.0.0.1", "0.0.0.0", "192.168.0.999", "10.0.0.01")) {
            assertThrows(Exception::class.java) { Invitation.parse(text.replace("192.168.1.24", host)) }
        }
        for (bad in listOf(text + " ", "CL2" + text.drop(3), text.dropLast(1), "not an invitation")) {
            assertThrows(Exception::class.java) { Invitation.parse(bad) }
        }
    }

    @Test fun oneUseExpirationAttemptBudgetAndReconnectCap() {
        val secret = PeerProof.code()
        val gate = InvitationGate(secret, 120_000)
        assertTrue(gate.redeem(secret, 119_999))
        assertFalse(gate.redeem(secret, 119_999))
        assertFalse(InvitationGate(secret, 120_000).redeem(secret, 120_000))
        val limited = InvitationGate(secret, 120_000)
        repeat(5) { assertFalse(limited.redeem("", 12)) }
        assertFalse(limited.redeem(secret, 13))
        val session = SessionWindow(7200000)
        assertTrue(session.live(7199999))
        assertFalse(session.live(7200000))
        assertEquals(listOf(500L,1000L,2000L,4000L,8000L,8000L), (0..5).map(session::retryMillis))
    }

    @Test fun framesAreVersionedBoundedAndOrdered() {
        val buffer = ByteArrayOutputStream()
        val out = PairStream(ByteArrayInputStream(byteArrayOf()), buffer)
        val payload = listOf("", "epoch.1", "Chapter 🎬 नमस्ते", "idle")
        out.write(Operation.Reply, payload)
        val bytes = buffer.toByteArray()
        fun read(input: ByteArray) = PairStream(input.inputStream(), ByteArrayOutputStream())
        val source = read(bytes + bytes)
        val message = source.read()
        assertEquals(Operation.Reply, message.op)
        assertEquals(payload, message.fields)
        assertThrows(Exception::class.java) { source.read() }
        for (i in listOf(0, 4, 5, 13, 14, 17)) {
            val damaged = bytes.copyOf().also { it[i] = 127 }
            assertThrows(Exception::class.java) { read(damaged).read() }
        }
        assertThrows(EOFException::class.java) { read(bytes.copyOf(bytes.size - 1)).read() }
        val huge = ByteArrayOutputStream()
        PairStream(byteArrayOf().inputStream(), huge).write(Operation.Challenge, listOf("x".repeat(2048)))
        assertThrows(Exception::class.java) { read(huge.toByteArray()).read(auth = true) }
    }

    @Test fun receiptWindowSurvivesConnectionReset() {
        val receipts = Receipts()
        assertTrue(receipts.accept(1))
        assertFalse(receipts.accept(1))
        assertTrue(receipts.accept(4))
        assertFalse(receipts.accept(2))
        assertThrows(IllegalArgumentException::class.java) { receipts.accept(0) }
    }
}
