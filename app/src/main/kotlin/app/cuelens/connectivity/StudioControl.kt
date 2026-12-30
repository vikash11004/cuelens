package app.cuelens.connectivity

import android.os.SystemClock
import app.cuelens.domain.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

internal interface CameraPort {
    fun observe(authorized: Boolean, now: Long): CameraReport
    fun execute(order: Order, authorized: () -> Boolean): Boolean
    fun cancelCountdown()
}

internal data class ControlState(
    val available: Boolean = false,
    val armed: Boolean = false,
    val view: RemoteView? = null,
    val pending: Order? = null,
    val ack: Ack? = null
) {
    override fun toString() = "ControlState(available=$available, armed=$armed)"
}

// All operations on this object run on Main. Socket coroutines never own a camera or an Activity.
internal class StudioControl {
    private val mutable = MutableStateFlow(ControlState())
    val state = mutable.asStateFlow()
    private var ui: ControlState
        get() = mutable.value
        set(value) { mutable.value = value }
    private var port: CameraPort? = null
    private val attached = MutableStateFlow(false)
    val mounted = attached.asStateFlow()
    private var remoteInstance: String? = null
    private var epoch = 0L
    private var heartbeat = 0L
    private var serial = 0L
    var instance = UUID.randomUUID().toString()
        private set

    fun attach(camera: CameraPort) {
        disarm()
        port = camera
        attached.value = true
    }

    fun detach(camera: CameraPort) {
        if (port === camera) {
            disarm()
            port = null
            attached.value = false
        }
    }

    fun arm() {
        if (port == null || remoteInstance == null || !ui.available || !fresh()) return
        epoch++
        ui = ui.copy(armed = true)
    }

    fun disarm() {
        epoch++
        ui = ui.copy(armed = false)
        port?.cancelCountdown()
    }

    private fun fresh() = SystemClock.elapsedRealtime() - heartbeat in 0..1500

    // Redial retains an existing grant only for the same reader instance. Never resend commands.
    fun lost() {
        epoch++
        heartbeat = 0
        port?.cancelCountdown()
        ui = ControlState(armed = ui.armed, ack = ui.pending?.let { Ack(it.id, Answer.Unknown) } ?: ui.ack)
    }

    fun reset() {
        lost()
        disarm()
        instance = UUID.randomUUID().toString()
        remoteInstance = null
        ui = ControlState()
    }

    fun submit(action: Action, argument: String = ""): Boolean {
        val current = ui.view ?: return false
        if (ui.pending != null || !current.report.authorized ||
            SystemClock.elapsedRealtime() - current.arrived !in 0..1500 ||
            !current.camera.permits(action, argument)) return false
        ui = ui.copy(pending = current.report.order(++serial, action, argument), ack = null)
        return true
    }

    fun update(view: RemoteView, sent: Order?, ack: Ack?) {
        // A click can arrive while an empty poll is in flight. Its timestamp must match
        // the next poll, but its original revision and lifetime must remain intact.
        var pending = ui.pending
        var result = ui.ack?.takeUnless { it.answer == Answer.Unknown && ui.view == null }
        if (sent != null) {
            check(pending == sent && ack?.id == sent.id)
            pending = null
            result = ack
        } else if (pending != null) {
            if (view.report.channel != pending.channel || view.report.revision != pending.revision ||
                view.report.sent - pending.observed !in 0..1500) {
                result = Ack(pending.id, Answer.Stale)
                pending = null
            } else pending = pending.copy(observed = view.report.sent)
        }
        ui = ControlState(available = true, view = view, pending = pending, ack = result)
    }

    fun answer(director: Director, reader: String, order: Order?, received: Long,
        live: () -> Boolean): Pair<Report, Ack?> {
        if (remoteInstance != reader) {
            disarm()
            remoteInstance = reader
        }
        heartbeat = received
        if (!ui.available) ui = ui.copy(available = true)
        val camera = port
        fun status() = camera?.observe(ui.armed, SystemClock.elapsedRealtime()) ?: CameraReport()
        fun authority() = if (ui.armed && live()) epoch else 0L
        val approval = authority()
        val ack = order?.let {
            director.handle(it, status(), approval, SystemClock.elapsedRealtime()) { command ->
                val allowed = { epoch == approval && ui.armed && fresh() && port === camera && live() }
                allowed() && (command.action == Action.End || camera?.execute(command, allowed) == true)
            }
        }
        return director.report(status(), authority(), received, SystemClock.elapsedRealtime()) to ack
    }
}
