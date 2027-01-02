package com.ytmusic.rust.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.ytmusic.rust.data.AppSettingsStore
import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * Ultra-conservative start-of-stream digital silence trimmer for fallback AAC streams
 * whose MP4 DASH container lacks complete gapless priming metadata.
 *
 * Strictly trims ONLY pure digital encoder padding (|sample| <= 8 out of 32767, < -72 dBFS)
 * capped at 55 ms at the very beginning of each track. Native Opus (itag 251) streams are
 * already trimmed sample-accurately by ExoPlayer's built-in TrimmingAudioProcessor.
 */
@OptIn(UnstableApi::class)
class GaplessSilenceTrimAudioProcessor : BaseAudioProcessor() {

    private var bytesPerFrame = 0
    private var maxTrimFrames = 0
    private var trimmedFrames = 0
    private var trimmingLeading = true

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat
    ): AudioProcessor.AudioFormat {
        return if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT &&
            inputAudioFormat.sampleRate > 0 &&
            inputAudioFormat.channelCount > 0
        ) {
            bytesPerFrame = inputAudioFormat.bytesPerFrame
            maxTrimFrames = (inputAudioFormat.sampleRate * MAX_LEADING_TRIM_MS) / 1000
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        if (!AppSettingsStore.current.gaplessPlaybackEnabled || !trimmingLeading || bytesPerFrame <= 0) {
            val size = inputBuffer.remaining()
            val out = replaceOutputBuffer(size)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val startPos = inputBuffer.position()
        val limit = inputBuffer.limit()
        var scanPos = startPos

        while (trimmedFrames < maxTrimFrames && scanPos + bytesPerFrame <= limit) {
            var isSilentFrame = true
            var ch = 0
            while (ch < inputAudioFormat.channelCount) {
                val sample = inputBuffer.getShort(scanPos + ch * 2).toInt()
                if (abs(sample) > SILENCE_THRESHOLD_PCM16) {
                    isSilentFrame = false
                    break
                }
                ch++
            }
            if (!isSilentFrame) {
                trimmingLeading = false
                break
            }
            scanPos += bytesPerFrame
            trimmedFrames++
        }

        if (trimmedFrames >= maxTrimFrames) {
            trimmingLeading = false
        }

        val remainingBytes = limit - scanPos
        if (remainingBytes > 0) {
            inputBuffer.position(scanPos)
            val out = replaceOutputBuffer(remainingBytes)
            out.put(inputBuffer)
            out.flip()
        } else {
            inputBuffer.position(limit)
        }
    }

    override fun onFlush() {
        trimmedFrames = 0
        trimmingLeading = true
    }

    override fun onReset() {
        bytesPerFrame = 0
        maxTrimFrames = 0
        trimmedFrames = 0
        trimmingLeading = true
    }

    companion object {
        private const val MAX_LEADING_TRIM_MS = 55
        private const val SILENCE_THRESHOLD_PCM16 = 8 // ~ -72 dBFS (strict digital silence)
    }
}
