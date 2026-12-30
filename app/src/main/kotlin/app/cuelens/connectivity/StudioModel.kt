package app.cuelens.connectivity

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cuelens.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.Closeable
import java.io.IOException
import java.net.*
import javax.net.ssl.*

internal enum class Phase { Off, Looking, Hosting, Connecting, Approval, Online, Retrying, Paused, Failed }
internal enum class Problem { Network, Identity, Refused, Protocol, Storage, Expired, Ended }

internal data class StudioState(
    val role: StudioRole? = null,
    val phase: Phase = Phase.Off,
    val pin: String = "",
    val knownCamera: String? = null,
    val knownReader: String? = null,
    val peer: String? = null,
    val candidate: String? = null,
    val addresses: List<String> = emptyList(),
    val port: Int = 0,
    val code: String? = null,
    val seconds: Int = 0,
    val nearby: List<Nearby> = emptyList(),
    val problem: Problem? = null,
    val discoveryWarning: Boolean = false,
    val delayMs: Long? = null,
    val recording: Boolean = false,
    val delivery: Delivery = Delivery.None,
    val incoming: Snapshot? = null,
    val waiting: List<Snapshot> = emptyList()
) {
    fun offer(item: Snapshot?): StudioState = when {
        item == null -> this
        incoming == null -> copy(incoming = item)
        else -> copy(waiting = waiting + item)
    }
    override fun toString() = "StudioState(role=$role, phase=$phase, problem=$problem)"
}

internal class StudioModel(context: Context, private val trust: Trust,
    private val loadIdentity: () -> Identity = { Identity.load() }) : ViewModel() {
    private val application = context.applicationContext as android.app.Application
    private val mutable = MutableStateFlow(StudioState())
    val state = mutable.asStateFlow()
    val control = StudioControl()
    @Volatile private var identity: Identity? = null
    @Volatile private var active: Run? = null
    private var job: Job? = null
    private var deadline = 0L
    private var exchange: Exchange? = null
    private var target: Invitation? = null
    private var suspended = false
    @Volatile var localRecording = false
    private val trustLock = Any()

    fun prepare() {
        if (identity != null) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val key = loadIdentity()
                synchronized(trustLock) {
                    identity = key
                    mutable.update { it.copy(pin = key.pin, knownCamera = trust.peer(StudioRole.Reader),
                        knownReader = trust.peer(StudioRole.Camera), problem = null) }
                }
            } catch (_: Exception) {
                identity = null
                mutable.update { it.copy(problem = Problem.Storage) }
            }
        }
    }

    fun choose(role: StudioRole) {
        if (identity == null) return
        disconnect()
        exchange = Exchange()
        deadline = now() + 2 * 60 * 60 * 1000
        mutable.update { it.copy(role = role) }
        launchRun()
    }

    fun connect(invite: Invitation) {
        if (state.value.role != StudioRole.Reader || state.value.peer != null) return
        require(invite.code.isNotEmpty() || invite.pin == state.value.knownCamera)
        target = invite
        launchRun()
    }

    private fun launchRun() {
        stopRun()
        val role = state.value.role ?: return
        val key = identity ?: return
        if (now() >= deadline) return disconnect(Problem.Expired)
        val run = Run(role, key, target, checkNotNull(exchange), SessionWindow(deadline))
        active = run
        mutable.update { it.copy(phase = if (role == StudioRole.Camera) Phase.Hosting
            else if (target != null) Phase.Connecting else Phase.Looking,
            addresses = emptyList(), nearby = emptyList(), code = null, seconds = 0,
            problem = null, discoveryWarning = false, candidate = null, delayMs = null, recording = false) }
        job = viewModelScope.launch(Dispatchers.IO) {
            try {
                run.work()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                run.publish { it.copy(phase = Phase.Failed, problem = Problem.Network, candidate = null, code = null) }
            } finally {
                run.close()
            }
        }
    }

    fun approve(peer: String, allow: Boolean) {
        if (peer == state.value.candidate) active?.answer?.complete(allow)
    }

    fun send(snapshot: Snapshot) {
        val run = active ?: return
        if (state.value.phase != Phase.Online || state.value.delivery == Delivery.Sending) return
        mutable.update { it.copy(delivery = Delivery.Sending) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                run.messages.enqueue(snapshot)
            } catch (_: Exception) {
                run.publish { it.copy(delivery = Delivery.None, problem = Problem.Protocol) }
            }
        }
    }

    fun dismiss(snapshot: Snapshot) {
        mutable.update { if (it.incoming === snapshot) it.copy(incoming = it.waiting.firstOrNull(),
            waiting = it.waiting.drop(1)) else it }
    }

    fun background() {
        if (state.value.role == null || state.value.phase == Phase.Failed) return
        suspended = true
        stopRun()
        mutable.update { it.copy(phase = Phase.Paused, code = null, candidate = null) }
    }

    fun foreground() {
        if (!suspended) return
        suspended = false
        // A pending invitation belongs only to the foreground pairing attempt.
        if (state.value.peer == null) disconnect() else launchRun()
    }

    private fun stopRun() {
        val old = active
        active = null
        control.lost()
        job?.cancel()
        old?.close()
    }

    fun disconnect(problem: Problem? = null) {
        suspended = false
        stopRun()
        control.reset()
        target = null
        exchange = null
        mutable.update { StudioState(pin = it.pin, knownReader = it.knownReader,
            knownCamera = it.knownCamera, problem = problem) }
    }

    fun revoke() {
        disconnect()
        mutable.update { it.copy(pin = "", knownCamera = null, knownReader = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                synchronized(trustLock) { trust.clear() }
                mutable.update { it.copy(pin = identity?.pin.orEmpty()) }
            } catch (_: Exception) {
                identity = null
                mutable.update { it.copy(problem = Problem.Storage) }
            }
        }
    }

    override fun onCleared() { stopRun() }

    private inner class Run(
        val role: StudioRole, val key: Identity, val invite: Invitation?,
        val messages: Exchange, val window: SessionWindow
    ) {
        @Volatile var answer: CompletableDeferred<Boolean>? = null
        @Volatile private var raw: Socket? = null
        @Volatile private var server: ServerSocket? = null
        @Volatile private var trafficDeadline = Long.MAX_VALUE
        @Volatile private var lan = newLan()
        @Volatile private var paired = state.value.peer
        private val expires = now() + 120_000
        private val token = PeerProof.code()
        private val gate = InvitationGate(token, expires)
        private var attempts = 0

        fun publish(change: (StudioState) -> StudioState) {
            mutable.update { if (active === this) change(it) else it }
        }

        private fun newLan() = LocalLan(application) { publish { it.copy(discoveryWarning = true) } }

        fun close() {
            answer?.cancel()
            closeResource(raw)
            closeResource(server)
        }

        private fun closeResource(resource: Closeable?) {
            try { resource?.close() } catch (_: IOException) {
                publish { it.copy(problem = Problem.Network) }
            }
        }

        suspend fun work() = coroutineScope {
            try {
                if (role == StudioRole.Camera) {
                    val port = state.value.port
                    server = ServerSocket().apply {
                        reuseAddress = true
                        bind(InetSocketAddress(port), 4)
                        soTimeout = 1000
                    }
                    publish { it.copy(port = server!!.localPort) }
                }
                ensureActive()
                lan.start(server?.localPort, key.pin)
                val watcher = launch {
                    var previous: List<String>? = null
                    var refresh = now()
                    while (isActive) {
                        if (!window.live(now())) {
                            withContext(Dispatchers.Main) { if (active === this@Run) disconnect(Problem.Expired) }
                            return@launch
                        }
                        if (now() > trafficDeadline) closeResource(raw)
                        val ips = try { lan.addresses() } catch (_: Exception) {
                            publish { it.copy(problem = Problem.Network) }
                            emptyList()
                        }
                        val changed = previous != null && previous != ips
                        if (changed || (now() - refresh >= 15_000 && state.value.phase == Phase.Retrying)) {
                            if (changed) closeResource(raw)
                            lan.close()
                            lan = newLan()
                            lan.start(server?.localPort, key.pin)
                            refresh = now()
                        }
                        previous = ips
                        val remaining = ((expires - now() + 999) / 1000).toInt().coerceAtLeast(0)
                        val code = token.takeIf { server != null && paired == null && gate.active(now()) }
                        publish { it.copy(addresses = ips, code = code, seconds = if (code == null) 0 else remaining,
                            nearby = lan.found()) }
                        delay(1000)
                    }
                }
                try {
                    if (role == StudioRole.Camera) host() else if (invite == null) awaitCancellation() else dial(invite)
                } finally {
                    watcher.cancelAndJoin()
                }
            } finally {
                lan.close()
            }
        }

        private suspend fun trusted(pin: String) {
            currentCoroutineContext().ensureActive()
            synchronized(trustLock) {
                if (active !== this || !window.live(now())) throw CancellationException()
                if (trust.peer(role) != pin) {
                    try { trust.remember(role, pin) }
                    catch (failure: Exception) { throw TrustFailure(failure) }
                }
                paired = pin
                publish { it.copy(peer = pin, candidate = null, code = null,
                    knownReader = if (role == StudioRole.Camera) pin else it.knownReader,
                    knownCamera = if (role == StudioRole.Reader) pin else it.knownCamera) }
            }
        }

        private suspend fun authorize(pin: String, code: String): Boolean {
            if (paired != null) return paired == pin && trust.peer(role) == pin
            if (pin == trust.peer(role)) return true
            if (!gate.redeem(code, now())) return false
            val decision = CompletableDeferred<Boolean>()
            answer = decision
            trafficDeadline = minOf(expires, now() + 45_000)
            publish { it.copy(phase = Phase.Approval, candidate = pin, code = null) }
            return try {
                withTimeoutOrNull((trafficDeadline - now()).coerceAtLeast(1)) { decision.await() } == true &&
                    now() < trafficDeadline
            } finally {
                answer = null
                publish { it.copy(candidate = null) }
            }
        }

        private suspend fun host() {
            val tls = key.server()
            val listener = checkNotNull(server)
            while (currentCoroutineContext().isActive) {
                val incoming = try { listener.accept() } catch (_: SocketTimeoutException) { continue }
                raw = incoming
                try {
                    currentCoroutineContext().ensureActive()
                    require(incoming.inetAddress.isSiteLocalAddress &&
                        incoming.localAddress.hostAddress.orEmpty() in lan.addresses())
                    trafficDeadline = now() + 8_000
                    val socket = tls.socketFactory.createSocket(incoming, incoming.inetAddress.hostAddress,
                        incoming.port, true) as SSLSocket
                    val link = handshake(socket, false)
                    StudioProtocol.accept(link.stream, key.pin) { pin, code ->
                        if (!authorize(pin, code)) false else {
                            trusted(pin)
                            true
                        }
                    }
                    exchange(link)
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    if (error is TrustFailure) {
                        publish { it.copy(phase = Phase.Failed, problem = Problem.Storage) }
                        return
                    }
                    publish { it.copy(phase = if (paired == null) Phase.Hosting else Phase.Retrying,
                        problem = classify(error), delayMs = null, recording = false) }
                } finally {
                    closeResource(incoming)
                    raw = null
                    trafficDeadline = Long.MAX_VALUE
                }
            }
        }

        private suspend fun dial(invitation: Invitation) {
            while (currentCoroutineContext().isActive) {
                try {
                    val route = lan.found().firstOrNull { it.name.startsWith("CueLens-" + invitation.pin.take(12)) }
                    val endpoint = if (route != null && attempts % 2 == 1) route.endpoint else invitation.endpoint
                    val outgoing = lan.socket(endpoint)
                    raw = outgoing
                    currentCoroutineContext().ensureActive()
                    trafficDeadline = now() + 10_000
                    outgoing.connect(InetSocketAddress(endpoint.ip, endpoint.port), 3500)
                    val socket = Identity.client(invitation.pin).socketFactory.createSocket(
                        outgoing, endpoint.ip, endpoint.port, true) as SSLSocket
                    val link = handshake(socket, true)
                    socket.soTimeout = 50_000
                    trafficDeadline = now() + 50_000
                    publish { it.copy(phase = Phase.Approval) }
                    StudioProtocol.join(link.stream, key.pair, if (paired == null) invitation
                        else Invitation(endpoint, invitation.pin, ""))
                    trusted(invitation.pin)
                    withContext(Dispatchers.Main) {
                        if (active === this@Run) target = Invitation(endpoint, invitation.pin, "")
                    }
                    exchange(link)
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    val reason = classify(error)
                    val terminal = error is Refused || error is TrustFailure ||
                        (paired == null && (reason == Problem.Identity || now() >= expires))
                    publish { it.copy(phase = if (terminal) Phase.Failed else Phase.Retrying,
                        problem = reason, delayMs = null, recording = false) }
                    if (terminal) return
                } finally {
                    closeResource(raw)
                    raw = null
                    trafficDeadline = Long.MAX_VALUE
                }
                delay(window.retryMillis(attempts++))
            }
        }

        private suspend fun exchange(link: PairStreamHandle) {
            val reader = role == StudioRole.Reader
            val stream = link.stream
            link.socket.soTimeout = 8000
            trafficDeadline = now() + 10_000
            attempts = 0
            var latency = 0L
            publish { it.copy(phase = Phase.Online, problem = null, candidate = null, code = null) }
            if (link.controls) {
                try {
                    exchangeControls(link, reader)
                } finally {
                    withContext(NonCancellable + Dispatchers.Main) {
                        if (active === this@Run) control.lost()
                    }
                }
                return
            }
            while (currentCoroutineContext().isActive && window.live(now())) {
                val start = now()
                if (reader) stream.write(Operation.Poll, messages.fields(latency.toString()))
                val packet = stream.read()
                require(packet.op == if (reader) Operation.Reply else Operation.Poll)
                val status = packet.fields.last()
                if (reader) require(status == "idle" || status == "recording")
                else require(status.toLong() in 0..60_000)
                val received = messages.receive(packet.fields, state.value.waiting.size < 3) {
                    publish { it.copy(delivery = Delivery.Delivered) }
                }
                latency = if (reader) (now() - start).coerceAtLeast(1) else status.toLong()
                trafficDeadline = now() + 10_000
                publish { it.copy(delayMs = latency.takeIf { n -> n > 0 },
                    recording = reader && status == "recording").offer(received) }
                if (reader) delay(1500)
                else stream.write(Operation.Reply, messages.fields(if (localRecording) "recording" else "idle"))
            }
        }

        private suspend fun exchangeControls(link: PairStreamHandle, reader: Boolean) {
            val stream = link.stream
            val clock = StudioClock()
            val director = Director()
            var latency = 0L
            val instance = control.instance
            var remoteInstance: String? = null
            var channel: String? = null
            link.socket.soTimeout = 4000
            while (currentCoroutineContext().isActive && window.live(now())) {
                val start = now()
                val outgoing = if (reader) control.state.value.pending else null
                if (reader) stream.write(Operation.Control, messages.fields(latency.toString()) +
                    listOf(StudioWire.request(instance, outgoing), start.toString()))
                val packet = stream.read()
                val received = now()
                require(packet.op == if (reader) Operation.Report else Operation.Control)
                val fields = packet.fields
                val incoming = messages.receive(fields, state.value.waiting.size < 3) {
                    publish { it.copy(delivery = Delivery.Delivered) }
                }
                trafficDeadline = received + 4500
                val recording: Boolean
                var end = false
                if (reader) {
                    val report = StudioWire.decode(fields[4])
                    require(fields[3] == start.toString() && (channel == null || channel == report.channel))
                    channel = report.channel
                    val ack = StudioWire.receipt(fields[5], outgoing)
                    val offset = clock.sample(start, report.received, report.sent, received)
                    latency = (received - start).coerceAtLeast(1)
                    recording = report.camera.stage == Stage.Recording
                    withContext(Dispatchers.Main) {
                        if (active === this@Run) control.update(RemoteView(report, offset, received), outgoing, ack)
                    }
                    end = outgoing?.action == Action.End && ack?.answer == Answer.Accepted
                } else {
                    latency = fields[3].toLong().also { require(it in 0..60_000) }
                    require(fields[5].length <= 19 && fields[5].toLong() >= 0)
                    val (client, command) = StudioWire.request(fields[4])
                    require(remoteInstance == null || client == remoteInstance)
                    remoteInstance = client
                    val (report, ack) = withContext(Dispatchers.Main) {
                        if (active !== this@Run || !window.live(now())) throw CancellationException()
                        control.answer(director, client, command, received) {
                            active === this@Run && window.live(now()) && state.value.phase == Phase.Online
                        }
                    }
                    end = command?.action == Action.End && ack?.answer == Answer.Accepted
                    recording = false
                    try {
                        stream.write(Operation.Report, messages.fields(fields[5]) +
                            listOf(StudioWire.encode(report), StudioWire.receipt(ack)))
                    } finally {
                        if (end) endSession()
                    }
                }
                if (end) {
                    if (reader) endSession()
                    return
                }
                publish { it.copy(delayMs = latency.takeIf { n -> n > 0 }, recording = recording).offer(incoming) }
                if (reader) delay(100)
            }
        }

        private suspend fun endSession() = withContext(NonCancellable + Dispatchers.Main) {
            if (active === this@Run) disconnect(Problem.Ended)
        }

        private fun classify(error: Exception) = when (error) {
            is Refused -> Problem.Refused
            is TrustFailure -> Problem.Storage
            is SSLHandshakeException -> Problem.Identity
            is IOException, is SecurityException -> Problem.Network
            else -> Problem.Protocol
        }
    }

    private class TrustFailure(cause: Exception) : Exception(cause)
    private fun now() = SystemClock.elapsedRealtime()
}
