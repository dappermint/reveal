package io.github.dappermint.reveal.sample

import io.github.dappermint.reveal.sdk.Effect
import io.github.dappermint.reveal.sdk.Frame
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream

internal val colors = listOf(0xCAFF64, 0x65F4BF, 0x68C5FF, 0x968AFF, 0xFF87BC, 0xFF694B, 0xFFC655, 0xFFFFFF)

internal enum class Look(val title: String) {
    ORBIT("Orbit"), DOUBLE("Double"), BREATHE("Breathe"), SPLIT("Split"), PULSE("Pulse"),
    RAINBOW("Rainbow"), STEADY("Steady"), COMPOSED("My beat");

    fun effect(rgb: Int, score: Score): Effect {
        val ring = Frame.fill(rgb)
        return when (this) {
            ORBIT -> Effect.rotate(Frame.BLACK.with(0, rgb).with(7, ring.dim(.32).color(0)), 125, false, 3)
            DOUBLE -> Effect.Builder().hold(ring, 180).hold(Frame.BLACK, 180)
                .hold(ring, 180).hold(Frame.BLACK, 800).repeat(2).build()
            BREATHE -> Effect.breathe(ring, 1600, 100, 2)
            SPLIT -> Effect.rotate(Frame.BLACK.arc(0, 2, rgb).arc(4, 2, rgb), 150, true, 3)
            PULSE -> Effect.blink(ring, 360, 540, 3)
            RAINBOW -> Effect.rotate(Frame.of(*colors.toIntArray()), 135, false, 3)
            STEADY -> Effect.hold(ring, 2800)
            COMPOSED -> score.effect()
        }
    }
}

internal data class Score(
    val steps: List<Frame> = List(8) { Frame.BLACK.with(it, colors[it]).with((it + 4) % 8, colors[it]) },
    val ms: Int = 200,
    val smooth: Boolean = false,
) {
    init {
        require(steps.size == 8 && ms in 100..600)
    }

    fun paint(step: Int, led: Int, rgb: Int): Score {
        val old = steps[step]
        val next = old.with(led, if (old.color(led) == rgb) 0 else rgb)
        return copy(steps = steps.toMutableList().also { it[step] = next })
    }

    fun effect(): Effect = Effect.Builder().apply {
        steps.forEachIndexed { i, frame ->
            if (smooth) fade(frame, steps[(i + 1) % steps.size], ms) else hold(frame, ms)
        }
    }.repeat(2).build()

    fun json() = JSONObject().put("ms", ms).put("smooth", smooth)
        .put("steps", JSONArray().apply { steps.forEach { put(JSONArray(it.colors())) } })

    fun export() = json().put("format", FORMAT).toString().toByteArray()

    companion object {
        private const val FORMAT = "reveal-hi/1"

        fun importBeat(input: InputStream): Score {
            // A full 8×8 RGB score is under 1 KiB. Bound both reads and JSON nesting.
            val bytes = ByteArray(4097)
            var size = 0
            while (size < bytes.size) {
                val n = input.read(bytes, size, bytes.size - size)
                if (n < 0) break
                require(n > 0)
                size += n
            }
            require(size < bytes.size)
            val text = String(bytes, 0, size, Charsets.UTF_8)
            require(text.count { it == '{' || it == '[' } == 10)
            val data = JSONObject(text)
            require(data.getString("format") == FORMAT)
            return read(data)
        }

        fun read(obj: JSONObject): Score {
            val array = obj.getJSONArray("steps")
            require(array.length() == 8)
            val steps = List(8) { i ->
                val row = array.getJSONArray(i)
                require(row.length() == 8)
                Frame.of(*IntArray(8) { (row.get(it) as Int).also { rgb -> require(rgb in 0..0xffffff) } })
            }
            return Score(steps, obj.get("ms") as Int, obj.get("smooth") as Boolean)
        }
    }
}

/** The weekday belongs to the evening on which a cross-midnight schedule starts. */
internal data class Bedtime(val days: Int = 0, val from: Int = 23 * 60, val to: Int = 7 * 60) {
    fun includes(day: Int, minute: Int): Boolean {
        val startDay = if (from >= to && minute < to) (day + 6) % 7 else day
        if (days and (1 shl startDay) == 0) return false
        return if (from < to) minute in from until to else minute >= from || minute < to
    }
}

internal data class Rule(
    val pkg: String,
    val scope: String = "",
    val label: String = "",
    val color: Int = colors.first(),
    val look: Look = Look.DOUBLE,
    val essential: Boolean = false,
    val muted: Boolean = false,
) {
    fun json() = JSONObject().put("pkg", pkg).put("scope", scope).put("label", label)
        .put("color", color).put("look", look.name).put("essential", essential).put("muted", muted)

    companion object {
        fun read(o: JSONObject) = Rule(o.getString("pkg"), o.getString("scope"), o.getString("label"),
            o.getInt("color"), Look.valueOf(o.getString("look")), o.getBoolean("essential"), o.getBoolean("muted"))
    }
}

internal data class Options(
    val notifications: Boolean = true, val calls: Boolean = true, val progress: Boolean = true,
    val charging: Boolean = true, val volume: Boolean = true, val flip: Boolean = false,
    val brightness: Int = 65, val color: Int = colors.first(),
    val alerts: Look = Look.DOUBLE, val ringing: Look = Look.ORBIT,
    val bedtime: Bedtime = Bedtime(), val score: Score = Score(), val rules: List<Rule> = emptyList(),
    val onlyEssential: Boolean = false, val followSystem: Boolean = false, val callColor: Int? = null,
) {
    fun previewFrame(): Frame {
        val frame = when (alerts) {
            Look.COMPOSED -> score.steps.firstOrNull { it != Frame.BLACK } ?: Frame.BLACK
            Look.BREATHE -> Frame.fill(color)
            else -> alerts.effect(color, score).sample(0)
        }
        return frame.dim(brightness / 100.0)
    }

    fun encode(): String = JSONObject()
        .put("notifications", notifications).put("calls", calls).put("progress", progress)
        .put("charging", charging).put("volume", volume).put("flip", flip)
        .put("brightness", brightness).put("color", color).put("alerts", alerts.name)
        .put("onlyEssential", onlyEssential).put("followSystem", followSystem).put("callColor", callColor)
        .put("ringing", ringing.name).put("days", bedtime.days).put("from", bedtime.from).put("to", bedtime.to)
        .put("score", score.json()).put("rules", JSONArray().also { a -> rules.forEach { a.put(it.json()) } })
        .toString()

    fun withRule(rule: Rule, remove: Boolean = false): Options {
        val rest = rules.filterNot { it.pkg == rule.pkg && it.scope == rule.scope }
        return copy(rules = if (remove) rest else rest + rule)
    }

    companion object {
        fun load(raw: String?): Options = runCatching {
            val o = JSONObject(raw ?: return Options())
            val rules = o.getJSONArray("rules")
            Options(o.getBoolean("notifications"), o.getBoolean("calls"), o.getBoolean("progress"),
                o.getBoolean("charging"), o.getBoolean("volume"), o.getBoolean("flip"),
                o.getInt("brightness").coerceIn(5, 100), o.getInt("color"),
                Look.valueOf(o.getString("alerts")), Look.valueOf(o.getString("ringing")),
                Bedtime(o.getInt("days"), o.getInt("from"), o.getInt("to")),
                Score.read(o.getJSONObject("score")), List(rules.length()) { Rule.read(rules.getJSONObject(it)) },
                onlyEssential = o.optBoolean("onlyEssential"), followSystem = o.optBoolean("followSystem"),
                callColor = o.optInt("callColor", -1).takeIf { it in 0..0xffffff })
        }.getOrDefault(Options())
    }
}
