package io.github.kouseki224.petitdiary.recognition

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// 碰钩声检测 DSP（48kHz 5ms hop / 10ms Hann / 512 点 FFT）：
// 仅在用户主动开启音频辅助后由 AudioRecord 喂入单声道 PCM，检测到碰钩声只做采集提速/类别软提示。
class BiteAudioDetector(private val sampleRate: Int = 48000) {
    companion object {
        const val REQUIRED_SAMPLE_RATE = 48000
        private const val HOP_S = 0.005
        private const val WINDOW_S = 0.010
        private const val LOOKAHEAD_S = 0.080
        private const val PRE_CONTEXT_S = 0.030
        private const val RING_S = 0.30
        private const val BAND_LOW = 2500.0
        private const val BAND_HIGH = 6000.0
        private const val HI2_LOW = 6000.0
        private const val HI2_HIGH = 12000.0
        private const val HIGH_FRACTION_MIN = 0.30
        private const val BASELINE_FRAMES = 200
        private const val BASELINE_MIN_FRAMES = 12
        private const val Z_MIN = 8.0
        private const val REFRACTORY_S = 0.28
        private const val MIN_DURATION_MS = 8.0
        private const val MAX_DURATION_MS = 26.0
        private const val ABS_PEAK_MIN = 0.010
        private const val BOUNCE_MIN = 0.40
        private const val VALLEY_MAX = 0.55
        private const val SPECTRAL_CREST_MIN = 6.5
        private const val HI2_OVER_KNOCK_MAX = 0.50
    }

    private val hopSamples = max(1, (HOP_S * sampleRate).roundToInt())
    private val winSamples = max(2, (WINDOW_S * sampleRate).roundToInt())
    private val fftHopN = nextPow2(winSamples)
    private val lookaheadSamples = (LOOKAHEAD_S * sampleRate).roundToInt()
    private val preSamples = (PRE_CONTEXT_S * sampleRate).roundToInt()
    private val ringCap = max(
        preSamples + lookaheadSamples + winSamples + 1024,
        (RING_S * sampleRate).roundToInt(),
    )
    private val hann = FloatArray(winSamples) {
        (0.5 - 0.5 * cos(2.0 * PI * it / (winSamples - 1).coerceAtLeast(1))).toFloat()
    }
    private val ring = FloatArray(ringCap)
    private var ringWrite = 0
    private var totalSamples = 0L
    private var nextHopEnd = winSamples.toLong()
    private val baseline = ArrayDeque<Double>(BASELINE_FRAMES)
    private val baselineScratch = DoubleArray(BASELINE_FRAMES)
    private val deviationScratch = DoubleArray(BASELINE_FRAMES)
    private data class Pending(val centreSample: Long, val readySample: Long)
    private val pending = ArrayDeque<Pending>()
    private var lastKnockStreamS = -1e9
    private val reHop = FloatArray(fftHopN)
    private val imHop = FloatArray(fftHopN)
    private val clip = FloatArray(preSamples + lookaheadSamples)
    private val env = DoubleArray((preSamples + lookaheadSamples) / max(1, sampleRate / 1000) + 1)

    private val knockBinLo: Int
    private val knockBinHi: Int
    private val hi2BinLo: Int
    private val hi2BinHi: Int

    init {
        val df = sampleRate.toDouble() / fftHopN
        var kl = fftHopN / 2 + 1
        var kh = 0
        var hl = fftHopN / 2 + 1
        var hh = 0
        for (k in 0..fftHopN / 2) {
            val f = k * df
            if (f >= BAND_LOW && f < BAND_HIGH) {
                kl = min(kl, k); kh = max(kh, k)
            }
            if (f >= HI2_LOW && f <= HI2_HIGH) {
                hl = min(hl, k); hh = max(hh, k)
            }
        }
        knockBinLo = kl; knockBinHi = kh; hi2BinLo = hl; hi2BinHi = hh
    }

    @Synchronized
    fun reset() {
        java.util.Arrays.fill(ring, 0f)
        ringWrite = 0
        totalSamples = 0
        nextHopEnd = winSamples.toLong()
        baseline.clear()
        pending.clear()
        lastKnockStreamS = -1e9
    }

    // 喂入一批 [-1,1] 单声道采样；本批确认碰钩声时返回 true
    @Synchronized
    fun feed(samples: FloatArray, count: Int): Boolean {
        var detected = false
        for (i in 0 until count) {
            ring[ringWrite] = samples[i]
            ringWrite = (ringWrite + 1) % ringCap
            totalSamples++
            while (totalSamples >= nextHopEnd) {
                if (processHop(nextHopEnd)) detected = true
                nextHopEnd += hopSamples
            }
            while (pending.isNotEmpty() && totalSamples >= pending.first().readySample) {
                val cand = pending.removeFirst()
                val t = cand.centreSample.toDouble() / sampleRate
                if (t - lastKnockStreamS < REFRACTORY_S) continue
                if (checkShape(cand.centreSample)) {
                    lastKnockStreamS = t
                    detected = true
                }
            }
        }
        return detected
    }

    private fun processHop(hopEnd: Long): Boolean {
        val start = hopEnd - winSamples
        val oldest = totalSamples - ringCap
        java.util.Arrays.fill(reHop, 0f)
        java.util.Arrays.fill(imHop, 0f)
        for (i in 0 until winSamples) {
            val sIdx = start + i
            val sample = if (sIdx >= 0 && sIdx >= oldest && sIdx < totalSamples) {
                ring[(sIdx % ringCap).toInt()]
            } else 0f
            reHop[i] = sample * hann[i]
        }
        fft(reHop, imHop, inverse = false)
        val half = fftHopN / 2
        var totalPower = 0.0
        var bandPower = 0.0
        for (k in 0..half) {
            val p = reHop[k].toDouble() * reHop[k] + imHop[k].toDouble() * imHop[k]
            totalPower += p
            if (k in knockBinLo..knockBinHi) bandPower += p
        }
        val highFraction = if (totalPower > 1e-18) bandPower / totalPower else 0.0
        val energy = sqrt(bandPower)
        var triggered = false
        if (baseline.size >= BASELINE_MIN_FRAMES && highFraction >= HIGH_FRACTION_MIN) {
            var n = 0
            for (v in baseline) {
                if (n < baselineScratch.size) baselineScratch[n++] = v
            }
            java.util.Arrays.sort(baselineScratch, 0, n)
            val med = median(baselineScratch, n)
            for (i in 0 until n) deviationScratch[i] = abs(baselineScratch[i] - med)
            java.util.Arrays.sort(deviationScratch, 0, n)
            val mad = median(deviationScratch, n)
            val sigma = 1.4826 * mad
            triggered = if (sigma > 1e-12) {
                (energy - med) / sigma >= Z_MIN
            } else {
                energy > med + 1e-5
            }
        }
        if (triggered) {
            val centre = start + winSamples / 2
            val ready = centre + lookaheadSamples
            val minSep = (0.015 * sampleRate).roundToInt()
            if (pending.isEmpty() || centre - pending.last().centreSample >= minSep) {
                pending.add(Pending(centre, ready))
            }
        } else {
            if (baseline.size >= BASELINE_FRAMES) baseline.removeFirst()
            baseline.addLast(energy)
        }
        return false
    }

    private fun median(sorted: DoubleArray, n: Int): Double {
        if (n <= 0) return 0.0
        return if (n % 2 == 1) sorted[n / 2] else (sorted[n / 2 - 1] + sorted[n / 2]) * 0.5
    }

    private fun checkShape(centreSample: Long): Boolean {
        val totalLen = preSamples + lookaheadSamples
        if (totalLen < max(64, winSamples)) return false
        val start = centreSample - preSamples
        val oldest = totalSamples - ringCap
        for (i in 0 until totalLen) {
            val s = start + i
            clip[i] = if (s >= oldest && s < totalSamples) ring[(s % ringCap).toInt()] else 0f
        }
        val fftN = nextPow2(totalLen)
        val re = DoubleArray(fftN)
        val im = DoubleArray(fftN)
        for (i in 0 until totalLen) re[i] = clip[i].toDouble()
        fftDouble(re, im, inverse = false)
        val df = sampleRate.toDouble() / fftN
        val half = fftN / 2
        for (k in 0..half) {
            val freq = k * df
            if (!(freq >= BAND_LOW && freq < BAND_HIGH)) {
                re[k] = 0.0; im[k] = 0.0
                if (k > 0 && k < half) {
                    re[fftN - k] = 0.0; im[fftN - k] = 0.0
                }
            }
        }
        fftDouble(re, im, inverse = true)
        val msSamples = max(1, sampleRate / 1000)
        val numMs = totalLen / msSamples
        if (numMs < 30) return false
        var peak = 0.0
        var peakIdx = 0
        for (m in 0 until numMs) {
            var sq = 0.0
            val base = m * msSamples
            for (j in 0 until msSamples) {
                val v = re[base + j]
                sq += v * v
            }
            val rms = sqrt(sq / msSamples)
            env[m] = rms
            if (rms > peak) {
                peak = rms
                peakIdx = m
            }
        }
        if (peak < ABS_PEAK_MIN) return false
        val durThresh = 0.2 * peak
        var durMs = 0
        for (m in peakIdx until numMs) if (env[m] > durThresh) durMs++
        if (durMs < MIN_DURATION_MS || durMs > MAX_DURATION_MS) return false
        val bStart = peakIdx + 3
        val bEnd = min(numMs, peakIdx + 26)
        if (bStart >= bEnd) return false
        var bounceMax = 0.0
        var bounceIdx = bStart
        for (m in bStart until bEnd) {
            if (env[m] > bounceMax) {
                bounceMax = env[m]
                bounceIdx = m
            }
        }
        if (bounceMax / peak < BOUNCE_MIN) return false
        var valleyMin = peak
        for (m in peakIdx + 1 until bounceIdx) valleyMin = min(valleyMin, env[m])
        if (valleyMin / peak > VALLEY_MAX) return false

        // 峰值 10ms 窗窄带音色校验：高谱峰因子 + 高频嘶嘶声占比上限
        val peakCenter = peakIdx.toLong() * msSamples
        val winStart = peakCenter - winSamples / 2
        val clampedStart = winStart.coerceIn(0L, (totalLen - winSamples).coerceAtLeast(0).toLong()).toInt()
        java.util.Arrays.fill(reHop, 0f)
        java.util.Arrays.fill(imHop, 0f)
        for (i in 0 until winSamples) {
            if (clampedStart + i < clip.size) reHop[i] = clip[clampedStart + i] * hann[i]
        }
        fft(reHop, imHop, inverse = false)
        var kbSum = 0.0
        var kbMax = 0.0
        var kbCnt = 0
        var hi2Sum = 0.0
        for (k in 0..fftHopN / 2) {
            val p = reHop[k].toDouble() * reHop[k] + imHop[k].toDouble() * imHop[k]
            if (k in knockBinLo..knockBinHi) {
                kbSum += p; kbMax = max(kbMax, p); kbCnt++
            } else if (k in hi2BinLo..hi2BinHi) {
                hi2Sum += p
            }
        }
        if (kbCnt == 0 || kbSum <= 1e-18) return false
        val crest = kbMax / (kbSum / kbCnt)
        val hi2OverKnock = sqrt(hi2Sum / kbSum)
        return crest >= SPECTRAL_CREST_MIN && hi2OverKnock <= HI2_OVER_KNOCK_MAX
    }

    private fun fft(re: FloatArray, im: FloatArray, inverse: Boolean) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        val sign = if (inverse) 1.0 else -1.0
        while (len <= n) {
            val half = len shr 1
            val ang = sign * 2.0 * PI / len
            val wr = cos(ang).toFloat()
            val wi = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var cr = 1f
                var ci = 0f
                for (k in 0 until half) {
                    val i1 = i + k
                    val i2 = i1 + half
                    val vr = re[i2] * cr - im[i2] * ci
                    val vi = re[i2] * ci + im[i2] * cr
                    re[i2] = re[i1] - vr
                    im[i2] = im[i1] - vi
                    re[i1] += vr
                    im[i1] += vi
                    val ncr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = ncr
                }
                i += len
            }
            len = len shl 1
        }
        if (inverse) {
            for (i in 0 until n) {
                re[i] /= n
                im[i] /= n
            }
        }
    }

    private fun fftDouble(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        val sign = if (inverse) 1.0 else -1.0
        while (len <= n) {
            val half = len shr 1
            val ang = sign * 2.0 * PI / len
            val wr = cos(ang)
            val wi = sin(ang)
            var i = 0
            while (i < n) {
                var cr = 1.0
                var ci = 0.0
                for (k in 0 until half) {
                    val i1 = i + k
                    val i2 = i1 + half
                    val vr = re[i2] * cr - im[i2] * ci
                    val vi = re[i2] * ci + im[i2] * cr
                    re[i2] = re[i1] - vr
                    im[i2] = im[i1] - vi
                    re[i1] += vr
                    im[i1] += vi
                    val ncr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = ncr
                }
                i += len
            }
            len = len shl 1
        }
        if (inverse) {
            for (i in 0 until n) {
                re[i] /= n
                im[i] /= n
            }
        }
    }

    private fun nextPow2(v: Int): Int {
        var n = 1
        while (n < v) n = n shl 1
        return n
    }
}
