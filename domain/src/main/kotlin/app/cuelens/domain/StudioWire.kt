package app.cuelens.domain

// Additional bounded fields in the authenticated Control/Report frames. No user text in telemetry.
object StudioWire {
    private val uuid = Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}")
    private fun channel(value: String) = value.also { require(it.matches(uuid)) }
    private fun String.number() = toLong().also { require(it in 0..Long.MAX_VALUE / 4) }
    private fun String.parts(size: Int, limit: Int): List<String> {
        require(length <= limit)
        return split('|', limit = size + 1).also { require(it.size == size) }
    }

    fun request(instance: String, order: Order?) =
        if (order == null) instance else listOf(instance, order.channel, order.serial, order.revision,
            order.observed, order.action, order.argument).joinToString("|")

    fun request(text: String): Pair<String, Order?> {
        if (text.length == 36) return channel(text) to null
        val f = text.parts(7, 2048)
        return channel(f[0]) to Order(channel(f[1]), f[2].number().also { require(it > 0) },
            f[3].number(), f[4].number(), Action.valueOf(f[5]), f[6])
    }

    fun receipt(ack: Ack?) = if (ack == null) "" else "${ack.id}|${ack.answer}"
    fun receipt(text: String, pending: Order?): Ack? {
        if (text.isEmpty() && pending == null) return null
        val fields = text.parts(2, 96)
        require(pending != null && fields[0] == pending.id)
        return Ack(fields[0], Answer.valueOf(fields[1]))
    }

    fun encode(r: Report) = with(r.camera) {
        listOf(r.channel, r.revision, r.authorized, r.received, r.sent, stage, standby, take, deadline,
            elapsed, battery, free, thermal, pauseEnabled, pauseFailed, sound, outcome, quality,
            modes.joinToString(";"), combined, word, speed, scrolling, script, front).joinToString("|")
    }

    fun decode(text: String): Report {
        val f = text.parts(25, 16384)
        val modes = if (f[18].isEmpty()) emptyList() else f[18].split(';', limit = 129)
        require(modes.size <= 128 && modes.all { it.length in 1..100 && it.all { c -> c in ' '..'~' } })
        val sent = f[4].number()
        require(f[3].number() <= sent)
        val state = CameraReport(Stage.valueOf(f[5]), Standby.valueOf(f[6]), f[7].number(), f[8].number(),
            f[9].number(), f[10].toInt(), f[11].toLong(), f[12].toInt(), f[13].toBooleanStrict(),
            f[14].toBooleanStrict(), f[15].toBooleanStrict(), Outcome.valueOf(f[16]), f[17].toInt(),
            modes, f[19].toBooleanStrict(), f[20].toDouble(), f[21].toInt(), f[22].toBooleanStrict(),
            f[23], f[24].toBooleanStrict())
        with(state) {
            require(battery in -1..100 && free >= -1 && thermal in -1..6 && quality in -1 until modes.size)
            require(word in 0.0..100000.0 && (speed == 0 || speed in 30..360))
            require(script.isEmpty() || script.matches(Regex("[a-f0-9]{64}")))
        }
        return Report(channel(f[0]), f[1].number(), f[2].toBooleanStrict(), f[3].number(), sent, state)
    }
}
