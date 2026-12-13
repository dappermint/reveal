package io.github.dappermint.reveal.sample

import android.media.audiofx.Visualizer
import android.os.Handler
import android.os.Looper
import io.github.dappermint.reveal.sdk.Effect
import io.github.dappermint.reveal.sdk.Frame
import kotlin.math.hypot
import kotlin.math.ln

/** Samples Android's output mix on screen only. The capture buffer never leaves this object. */
internal class AudioLights(private val hi: Hi) {
    private val main = Handler(Looper.getMainLooper())
    private var source: Visualizer? = null
    private var fft = ByteArray(0)
    private val update = object : Runnable {
        override fun run() {
            val active = source ?: return
            if (runCatching { active.getFft(fft) }.getOrNull() != Visualizer.SUCCESS) {
                unavailable()
                return
            }
            val ring = spectrum(fft)
            if (ring != Frame.BLACK) hi.offer(Cue("music", "Music", 10, Effect.hold(ring, 320)))
            main.postDelayed(this, 165)
        }
    }

    fun start() {
        stop()
        runCatching {
            val capture = Visualizer(0)
            source = capture
            val size = Visualizer.getCaptureSizeRange().last()
            check(capture.setCaptureSize(size) == Visualizer.SUCCESS)
            fft = ByteArray(size)
            check(capture.setEnabled(true) == Visualizer.SUCCESS)
            hi.music = true
            main.post(update)
        }.onFailure { unavailable() }
    }

    private fun unavailable() {
        stop()
        hi.message = "Android could not provide the audio mix. Check permission and media playback."
    }

    fun stop() {
        main.removeCallbacks(update)
        source?.release()
        source = null
        fft = ByteArray(0)
        hi.music = false
        hi.stop("music")
    }
}

internal fun spectrum(fft: ByteArray): Frame {
    var result = Frame.BLACK
    for (band in 0..7) {
        var peak = 0.0
        for (bin in (1 shl band) until minOf(1 shl (band + 1), fft.size / 2)) {
            peak = maxOf(peak, hypot(fft[bin * 2].toDouble(), fft[bin * 2 + 1].toDouble()))
        }
        val amplitude = (ln(1 + peak) / ln(65.0)).coerceIn(0.0, 1.0)
        result = result.with(band, Frame.fill(colors[band]).dim(amplitude).color(0))
    }
    return result
}
