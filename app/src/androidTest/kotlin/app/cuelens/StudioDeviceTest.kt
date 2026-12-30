package app.cuelens

import androidx.test.platform.app.InstrumentationRegistry
import app.cuelens.connectivity.*
import app.cuelens.data.Chapter
import app.cuelens.domain.*
import app.cuelens.feature.qrMatrix
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.*
import java.security.KeyStore
import java.util.UUID
import javax.net.ssl.SSLSocket

class StudioDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val first = "studio-test-" + UUID.randomUUID()
    private val second = "studio-test-" + UUID.randomUUID()

    @Test fun interruptedCommandIsDroppedAndGrantIsSessionScoped() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val camera = StudioControl()
            val reader = StudioControl()
            val owner = reader.instance
            val director = Director()
            val device = object : CameraPort {
                override fun observe(authorized: Boolean, now: Long) = CameraReport(standby = Standby.Ready)
                override fun execute(order: Order, authorized: () -> Boolean): Boolean = error("Unexpected command")
                override fun cancelCountdown() = Unit
            }
            fun report(id: String, connection: Director): Report = camera.answer(connection, id, null,
                android.os.SystemClock.elapsedRealtime()) { true }.first
            camera.attach(device)
            assertFalse(report(owner, director).authorized)
            camera.arm()
            val authorized = report(owner, director)
            assertTrue(authorized.authorized)
            reader.update(RemoteView(authorized, 0, authorized.sent), null, null)
            assertTrue(reader.submit(Action.Start, "3"))
            assertFalse(reader.submit(Action.Start, "3"))
            val pending = reader.state.value.pending!!
            reader.lost()
            camera.lost()
            assertNull(reader.state.value.pending)
            assertEquals(Answer.Unknown, reader.state.value.ack?.answer)
            val fresh = Director()
            val status = report(owner, fresh)
            assertTrue(status.authorized)
            assertEquals(Answer.Stale, camera.answer(fresh, owner, pending, status.sent) { true }.second?.answer)
            assertFalse(report(UUID.randomUUID().toString(), Director()).authorized)
            camera.arm()
            camera.detach(device)
            assertFalse(camera.state.value.armed)
            val style = PromptStyle(wpm = 176, horizontal = true)
            assertEquals(style, Snapshot.decodeStyle(Snapshot.encodeStyle(style)))
            assertThrows(Exception::class.java) { Snapshot.decodeStyle("[10]") }
        }
    }

    // Two disposable debug installations only. The test harness copies a short-lived
    // invitation and the other test identity between the private caches via run-as.
    @Test fun twoInstallations() = runBlocking {
        val side = InstrumentationRegistry.getArguments().getString("side")
        assumeTrue(side == "camera" || side == "reader")
        val camera = side == "camera"
        val model = StudioModel(context, Trust(context, first)) { Identity.load(first) }
        val local = java.io.File(context.cacheDir, "test-offer")
        val peer = java.io.File(context.cacheDir, "test-peer")
        suspend fun awaitStep(step: String, seconds: Long = 30, ready: (StudioState) -> Boolean) {
            if (withTimeoutOrNull(seconds * 1000) {
                while (!ready(model.state.value)) delay(100)
                true
            } != true) {
                val state = model.state.value
                fail("$side $step ${state.phase} ${state.problem} nsd=${state.nearby.size}")
            }
        }
        try {
            if (peer.exists()) check(peer.delete())
            withContext(Dispatchers.Main) { model.prepare() }
            awaitStep("identity") { it.pin.isNotEmpty() }
            withContext(Dispatchers.Main) { model.choose(if (camera) StudioRole.Camera else StudioRole.Reader) }
            if (camera) awaitStep("invitation") { it.code != null && it.addresses.isNotEmpty() }
            val state = model.state.value
            local.writeText(if (camera) Invitation(LocalEndpoint(state.addresses.first(), state.port),
                state.pin, state.code!!).qr() else state.pin)
            awaitStep("out of band", 85) { peer.exists() && peer.length() >= 32 }
            val credential = peer.readText().trim()
            if (camera) {
                awaitStep("approval") { it.candidate == credential }
                withContext(Dispatchers.Main) { model.approve(credential, true) }
            } else {
                val invitation = Invitation.parse(credential)
                val discovery = withTimeoutOrNull(8_000) {
                    while (model.state.value.nearby.none { it.endpoint == invitation.endpoint }) delay(100)
                    true
                }
                InstrumentationRegistry.getInstrumentation().sendStatus(1, android.os.Bundle().apply {
                    putString("stream", "mDNS endpoint match = ${discovery == true}\n")
                })
                withContext(Dispatchers.Main) { model.connect(invitation) }
            }
            awaitStep("online") { it.phase == Phase.Online && it.delayMs != null }
            withContext(Dispatchers.Main) {
                model.send(Snapshot("Example", "Studio test", emptyList(), PromptStyle(wpm = if (camera) 131 else 149)))
            }
            awaitStep("sync") { it.incoming?.style?.wpm == (if (camera) 149 else 131) && it.delivery == Delivery.Delivered }
            if (camera) {
                awaitStep("interruption") { it.phase == Phase.Retrying }
                awaitStep("resume") { it.phase == Phase.Online && it.delayMs != null }
                assertFalse(model.control.state.value.armed)
                delay(4000)
            } else {
                delay(3500)
                withContext(Dispatchers.Main) { model.background() }
                delay(3000)
                withContext(Dispatchers.Main) { model.foreground() }
                awaitStep("resume") { it.phase == Phase.Online && model.control.state.value.view?.report?.authorized == false }
                delay(1800)
            }
        } finally {
            withContext(Dispatchers.Main) { model.disconnect() }
            if (local.exists()) check(local.delete())
            if (peer.exists()) check(peer.delete())
        }
    }

    @org.junit.After fun cleanup() {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        for (id in listOf(first, second)) {
            if (store.containsAlias(id)) store.deleteEntry(id)
            context.deleteSharedPreferences(id)
        }
    }

    @Test fun qrAndSnapshotRoundTripAndDuplicateSuppression() {
        val key = Identity.load(first)
        val invite = Invitation(LocalEndpoint("192.168.34.2", 32001), key.pin, PeerProof.code())
        val matrix = qrMatrix(invite)
        val w = matrix.width * 8
        val pixels = IntArray(w * w) { if (matrix[(it % w) / 8, (it / w) / 8]) -16777216 else -1 }
        val result = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(w, w, pixels))))
        assertEquals(invite.qr(), Invitation.parse(result.text).qr())
        val sender = Exchange()
        val receiver = Exchange()
        val message = Snapshot("Intro", "One\ntwo 🎬", listOf(Chapter(4, "Two")), PromptStyle(wpm = 154, horizontal = true))
        sender.enqueue(message)
        val wire = sender.fields("idle", 100)
        assertTrue(sender.fields("idle", 3099)[2].isEmpty())
        assertEquals(wire, sender.fields("idle", 3100))
        assertNull(receiver.receive(wire, room = false) { fail() })
        assertTrue(receiver.fields("0").first().isEmpty())
        val pending = StudioState().offer(message).offer(message)
        assertEquals(1, pending.waiting.size)
        assertThrows(Exception::class.java) { receiver.receive(wire.toMutableList().apply { set(2, "[]") }) {} }
        val saved = checkNotNull(receiver.receive(wire) { fail() })
        assertEquals(message.title, saved.title)
        assertEquals(message.body, saved.body)
        assertEquals(message.style, saved.style)
        assertEquals(message.chapters, saved.chapters)
        assertNull(receiver.receive(wire) { fail() })
        var confirmations = 0
        repeat(2) { sender.receive(receiver.fields("15")) { confirmations++ } }
        assertEquals(1, confirmations)
        assertTrue(sender.fields("idle")[2].isEmpty())
        assertThrows(Exception::class.java) { Snapshot.decode(message.encode().replace("154", "900")) }
        assertThrows(Exception::class.java) { Snapshot.decode(message.encode() + "[]") }
    }

    @Test fun acceptedCopyIsProtectedAndKeepsDeviceControls() = runBlocking {
        val db = androidx.room.Room.inMemoryDatabaseBuilder(context, app.cuelens.data.CueDatabase::class.java).build()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val prefs = java.io.File(context.cacheDir, "$first.preferences_pb")
        try {
            val store = app.cuelens.data.PromptStore(
                androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(scope = scope) { prefs })
            val model = PromptModel({ db.scripts() }, store)
            val original = model.library.create("Local", "First script")
            val style = PromptStyle(brightness = 45, volume = true, wpm = 101)
            store.save(0, style)
            withContext(Dispatchers.Main) { model.open() }
            withTimeout(10_000) { while (!model.loaded || model.loading) delay(50) }
            val incoming = Snapshot("Received", "A second script", listOf(app.cuelens.data.Chapter(2, "Two")),
                PromptStyle(wpm = 181, horizontal = true))
            val done = CompletableDeferred<Unit>()
            withContext(Dispatchers.Main) { model.receive(incoming) { done.complete(Unit) } }
            withTimeout(10_000) { done.await(); while (store.load(0)?.wpm != 181) delay(50) }
            assertEquals(original, db.scripts().find(original.id))
            val copy = checkNotNull(model.library.current(store.selectedId()))
            assertNotEquals(original.id, copy.id)
            assertEquals(incoming.body, copy.content)
            assertEquals(incoming.chapters, copy.organization.chapters)
            assertEquals(style.copy(wpm = 181, horizontal = true), store.load(0))
        } finally {
            scope.coroutineContext.job.cancelAndJoin()
            db.close()
            if (prefs.exists()) check(prefs.delete())
        }
    }

    @Test fun pinnedTlsAndUnauthorizedReader() = runBlocking {
        val serverKey = Identity.load(first)
        val clientKey = Identity.load(second)
        assertEquals(serverKey.pin, Identity.load(first).pin)
        val server = serverKey.server()
        val host = InetAddress.getLoopbackAddress()
        suspend fun attempt(pin: String, allowed: Boolean) = coroutineScope {
            ServerSocket(0, 1, host).use { listener ->
                listener.soTimeout = 6000
                val request = async(Dispatchers.IO) {
                    listener.accept().use { remote ->
                        try {
                            val socket = server.socketFactory.createSocket(remote, host.hostAddress, remote.port, true) as SSLSocket
                            val handle = handshake(socket, false)
                            assertEquals("TLSv1.3", socket.session.protocol)
                            StudioProtocol.accept(handle.stream, serverKey.pin) { id, _ -> allowed && id == clientKey.pin }
                        } catch (e: Exception) {
                            if (allowed && pin == serverKey.pin) throw e
                            null
                        }
                    }
                }
                val invite = Invitation(LocalEndpoint("192.168.34.2", listener.localPort), pin, PeerProof.code())
                val failure = try {
                    (Identity.client(pin).socketFactory.createSocket(host, listener.localPort) as SSLSocket).use {
                        StudioProtocol.join(handshake(it, true).stream, clientKey.pair, invite)
                    }
                    null
                } catch (e: Exception) { e }
                val accepted = request.await()
                when {
                    pin != serverKey.pin -> assertTrue(failure is javax.net.ssl.SSLException)
                    !allowed -> assertTrue(failure is Refused)
                    else -> {
                        if (failure != null) throw failure
                        assertEquals(clientKey.pin, accepted)
                    }
                }
                if (!allowed || pin != serverKey.pin) assertNull(accepted)
            }
        }
        attempt(serverKey.pin, true)
        attempt(serverKey.pin, false)
        attempt(clientKey.pin, true)
    }

    // Explicit opt-in: this test advertises a temporary service on the current local network.
    @Test fun approvedLocalTransferRedialAndRevocation() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("studio") == "yes")
        val camera = StudioModel(context, Trust(context, first)) { Identity.load(first) }
        val reader = StudioModel(context, Trust(context, second)) { Identity.load(second) }
        suspend fun wait(label: String, test: () -> Boolean) {
            if (withTimeoutOrNull(20_000) { while (!test()) delay(100); true } != true) {
                fun safe(s: StudioState) = "${s.phase} ${s.problem} addresses=${s.addresses.size}"
                fail("$label camera=${safe(camera.state.value)} reader=${safe(reader.state.value)}")
            }
        }
        try {
            withContext(Dispatchers.Main) { camera.prepare(); reader.prepare() }
            wait("keys") { camera.state.value.pin.isNotEmpty() && reader.state.value.pin.isNotEmpty() }
            withContext(Dispatchers.Main) { camera.choose(StudioRole.Camera); reader.choose(StudioRole.Reader) }
            wait("offer") { camera.state.value.run { addresses.isNotEmpty() && code != null } }
            val offer = camera.state.value
            val invite = Invitation(LocalEndpoint(offer.addresses.first(), offer.port), offer.pin, offer.code!!)
            withContext(Dispatchers.Main) { reader.connect(invite) }
            wait("approval") { camera.state.value.candidate == reader.state.value.pin }
            assertNull(camera.state.value.peer)
            withContext(Dispatchers.Main) { camera.approve(reader.state.value.pin, true) }
            wait("heartbeat") { reader.state.value.delayMs != null && camera.state.value.delayMs != null }
            val previous = checkNotNull(reader.control.state.value.view).report.channel
            withContext(Dispatchers.Main) {
                assertFalse(reader.control.submit(Action.Start, "0"))
                reader.send(Snapshot("Test", "Local only", emptyList(), PromptStyle(wpm = 175)))
            }
            wait("delivery") { camera.state.value.incoming?.style?.wpm == 175 &&
                reader.state.value.delivery == Delivery.Delivered }
            withContext(Dispatchers.Main) { reader.background() }
            wait("loss") { camera.state.value.phase == Phase.Retrying }
            assertNull(reader.control.state.value.view)
            withContext(Dispatchers.Main) { reader.foreground() }
            wait("redial") { camera.state.value.phase == Phase.Online &&
                reader.control.state.value.view?.report?.let { !it.authorized && it.channel != previous } == true }
            withContext(Dispatchers.Main) { camera.revoke() }
            wait("revoke") { camera.state.value.pin.isNotEmpty() && camera.state.value.knownReader == null }
            assertNull(Trust(context, first).peer(StudioRole.Camera))
        } finally {
            withContext(Dispatchers.Main) { camera.disconnect(); reader.disconnect() }
        }
    }
}
