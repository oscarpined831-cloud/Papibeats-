package com.genesis.papibeats.audio

data class EngineTelemetry(
    val sampleRate: Int = 48000,
    val framesPerBurst: Int = 192,
    val latencyMs: Float = 0f,
    val isExclusive: Boolean = false,
    val isAAudio: Boolean = false,
    val xrunCount: Int = 0,
    val ringFillRatio: Float = 0f,
    val peakL: Float = 0f,
    val peakR: Float = 0f,
    val gainReductionDb: Float = 0f,
    val autoGainDb: Float = 0f,
    val sphereLowDb: Float = 0f,
    val sphereHighDb: Float = 0f,
    val stereoWidth: Float = 1f
)

/**
 * Direct JNI gateway into the C++20 Google Oboe (AAudio Exclusive) + DSP core.
 * No audio processing or heap allocations happen on the JVM during playback.
 */
object NativeAudioEngine {

    init {
        System.loadLibrary("papibeats_core")
    }

    external fun nativeStartEngine(): Boolean
    external fun nativeStopEngine()
    external fun nativeSetPlaying(playing: Boolean)
    external fun nativeSetTestSynthEnabled(enabled: Boolean)
    external fun nativeClearBuffer()
    external fun nativePushPcmFloat(pcmArray: FloatArray, sampleCount: Int): Int
    external fun nativeGetBufferFillRatio(): Float
    external fun nativeGetSampleRate(): Int

    external fun nativeSetSphereParams(
        xNorm: Float,
        yNorm: Float,
        maxBoostDb: Float,
        autoGainEnabled: Boolean
    )

    external fun nativeSetAutoEqProfile(
        preampDb: Float,
        types: IntArray,
        freqs: FloatArray,
        gains: FloatArray,
        qs: FloatArray
    )

    external fun nativeSetSpeakerSimulation(
        enabled: Boolean,
        hpfHz: Float,
        harmonicMix: Float
    )

    private external fun nativeGetTelemetry(): FloatArray

    fun applyAutoEqProfile(profile: AutoEqProfile) {
        val count = profile.bands.size
        val types = IntArray(count) { profile.bands[it].type.nativeId }
        val freqs = FloatArray(count) { profile.bands[it].freqHz }
        val gains = FloatArray(count) { profile.bands[it].gainDb }
        val qs = FloatArray(count) { profile.bands[it].q }
        nativeSetAutoEqProfile(profile.preampDb, types, freqs, gains, qs)
    }

    fun readTelemetry(): EngineTelemetry {
        val arr = nativeGetTelemetry()
        if (arr.size < 14) return EngineTelemetry()
        return EngineTelemetry(
            sampleRate = arr[0].toInt(),
            framesPerBurst = arr[1].toInt(),
            latencyMs = arr[2],
            isExclusive = arr[3] > 0.5f,
            isAAudio = arr[4] > 0.5f,
            xrunCount = arr[5].toInt(),
            ringFillRatio = arr[6],
            peakL = arr[7],
            peakR = arr[8],
            gainReductionDb = arr[9],
            autoGainDb = arr[10],
            sphereLowDb = arr[11],
            sphereHighDb = arr[12],
            stereoWidth = arr[13]
        )
    }
}
