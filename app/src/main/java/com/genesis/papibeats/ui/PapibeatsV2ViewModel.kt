package com.genesis.papibeats.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.genesis.papibeats.audio.AutoEqProfile
import com.genesis.papibeats.audio.AutoEqRepository
import com.genesis.papibeats.audio.EngineTelemetry
import com.genesis.papibeats.audio.LocalAudioDecoder
import com.genesis.papibeats.audio.LocalAudioMetadata
import com.genesis.papibeats.audio.NativeAudioEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PapibeatsV2ViewModel(application: Application) : AndroidViewModel(application) {

    private val autoEqRepo = AutoEqRepository(application)
    private val decoder = LocalAudioDecoder(application)

    var engineRunning by mutableStateOf(false)
        private set

    var telemetry by mutableStateOf(EngineTelemetry())
        private set

    // Local audio playback state
    var currentTrack by mutableStateOf<LocalAudioMetadata?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var isTestSynthEnabled by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var statusMessage by mutableStateOf("Motor C++20 Oboe listo · Carga un WAV/MP3/FLAC o activa el Synth de prueba")
        private set

    // 3D Sphere ("Método Tyler") recalibrated safe state
    var sphereX by mutableFloatStateOf(0f) // -1..+1 -> Stereo Width
        private set
    var sphereY by mutableFloatStateOf(0f) // -1..+1 -> Low/High Shelf
        private set
    var maxBoostDb by mutableFloatStateOf(6f) // Safe 6 dB default, max 9 dB
        private set
    var autoGainEnabled by mutableStateOf(true)
        private set

    // AutoEq 50-headphone + Portable Speaker Sim catalog
    var profiles by mutableStateOf<List<AutoEqProfile>>(emptyList())
        private set
    var selectedProfile by mutableStateOf<AutoEqProfile?>(null)
        private set
    var speakerSimEnabled by mutableStateOf(false)
        private set
    var speakerHpfHz by mutableFloatStateOf(62f)
        private set
    var speakerHarmonicMix by mutableFloatStateOf(0.55f)
        private set

    init {
        loadCatalogAndStartEngine()
        startTelemetryPolling()
    }

    private fun loadCatalogAndStartEngine() {
        profiles = runCatching { autoEqRepo.loadProfiles() }.getOrDefault(emptyList())
        selectedProfile = profiles.firstOrNull()

        engineRunning = NativeAudioEngine.nativeStartEngine()
        if (engineRunning) {
            NativeAudioEngine.nativeSetSphereParams(sphereX, sphereY, maxBoostDb, autoGainEnabled)
            selectedProfile?.let { applyProfile(it) }
            statusMessage = "Motor C++20 Oboe activo · Selecciona audio local (WAV/MP3/FLAC) o usa el Synth"
        } else {
            statusMessage = "Error iniciando stream Oboe AAudio"
        }
    }

    private fun startTelemetryPolling() {
        viewModelScope.launch {
            while (isActive) {
                if (engineRunning) {
                    telemetry = NativeAudioEngine.readTelemetry()
                }
                delay(33) // ~30 fps smooth real-time DSP meters
            }
        }
    }

    fun loadLocalFile(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val meta = decoder.extractMetadata(uri)
            launch(Dispatchers.Main) {
                if (isTestSynthEnabled) {
                    isTestSynthEnabled = false
                    NativeAudioEngine.nativeSetTestSynthEnabled(false)
                }
                currentTrack = meta
                positionMs = 0L
                isPlaying = true
                if (!engineRunning) {
                    engineRunning = NativeAudioEngine.nativeStartEngine()
                }
                NativeAudioEngine.nativeSetPlaying(true)
                val targetSr = NativeAudioEngine.nativeGetSampleRate().coerceAtLeast(44100)
                statusMessage = "Reproduciendo ${meta.formatLabel} (${meta.sourceSampleRate / 1000f} kHz → ${targetSr / 1000f} kHz Oboe)"

                decoder.startStreaming(
                    scope = viewModelScope,
                    uri = uri,
                    targetSampleRate = targetSr,
                    onPositionMs = { ms -> positionMs = ms },
                    onPlaybackCompleted = {
                        viewModelScope.launch(Dispatchers.Main) {
                            isPlaying = false
                            NativeAudioEngine.nativeSetPlaying(false)
                            statusMessage = "Reproducción finalizada: ${meta.title}"
                        }
                    },
                    onError = { err ->
                        viewModelScope.launch(Dispatchers.Main) {
                            isPlaying = false
                            NativeAudioEngine.nativeSetPlaying(false)
                            statusMessage = err
                        }
                    }
                )
            }
        }
    }

    fun togglePlayPause() {
        if (currentTrack == null) {
            toggleTestSynth()
            return
        }
        isPlaying = !isPlaying
        decoder.setPaused(!isPlaying)
        NativeAudioEngine.nativeSetPlaying(isPlaying)
    }

    fun seekToMs(ms: Long) {
        positionMs = ms
        decoder.seekToMs(ms)
    }

    fun toggleTestSynth() {
        val next = !isTestSynthEnabled
        isTestSynthEnabled = next
        if (next) {
            decoder.setPaused(true)
            isPlaying = false
            NativeAudioEngine.nativeSetPlaying(false)
            if (!engineRunning) {
                engineRunning = NativeAudioEngine.nativeStartEngine()
            }
            NativeAudioEngine.nativeSetTestSynthEnabled(true)
            statusMessage = "Synth DSP 120 BPM activo (mueve la Esfera 3D o prueba JBL Missing Fundamental)"
        } else {
            NativeAudioEngine.nativeSetTestSynthEnabled(false)
            statusMessage = "Synth de prueba detenido"
        }
    }

    fun updateSphere(xNorm: Float, yNorm: Float) {
        sphereX = xNorm.coerceIn(-1f, 1f)
        sphereY = yNorm.coerceIn(-1f, 1f)
        NativeAudioEngine.nativeSetSphereParams(sphereX, sphereY, maxBoostDb, autoGainEnabled)
    }

    fun resetSphere() {
        updateSphere(0f, 0f)
    }

    fun setMaxBoostCeiling(db: Float) {
        maxBoostDb = db.coerceIn(3f, 9f)
        NativeAudioEngine.nativeSetSphereParams(sphereX, sphereY, maxBoostDb, autoGainEnabled)
    }

    fun toggleAutoGain() {
        autoGainEnabled = !autoGainEnabled
        NativeAudioEngine.nativeSetSphereParams(sphereX, sphereY, maxBoostDb, autoGainEnabled)
    }

    fun applyProfile(profile: AutoEqProfile) {
        selectedProfile = profile
        NativeAudioEngine.applyAutoEqProfile(profile)
        if (profile.speakerSim) {
            speakerSimEnabled = true
            speakerHpfHz = profile.hpfHz
            speakerHarmonicMix = profile.harmonicMix
            NativeAudioEngine.nativeSetSpeakerSimulation(true, speakerHpfHz, speakerHarmonicMix)
            statusMessage = "Perfil activo: ${profile.name} (HPF ${speakerHpfHz.toInt()} Hz + Missing Fundamental)"
        } else {
            speakerSimEnabled = false
            NativeAudioEngine.nativeSetSpeakerSimulation(false, speakerHpfHz, speakerHarmonicMix)
            statusMessage = "Perfil AutoEq Harman activo: ${profile.name} (${profile.bands.size} bandas float64)"
        }
    }

    fun toggleSpeakerSim(enabled: Boolean) {
        speakerSimEnabled = enabled
        NativeAudioEngine.nativeSetSpeakerSimulation(enabled, speakerHpfHz, speakerHarmonicMix)
        statusMessage = if (enabled) {
            "Simulación JBL Charge activa: HPF ${speakerHpfHz.toInt()} Hz + Armónicos ${(speakerHarmonicMix * 100).toInt()}%"
        } else {
            "Simulación de bocina portátil desactivada"
        }
    }

    fun updateSpeakerParams(hpfHz: Float, harmonicMix: Float) {
        speakerHpfHz = hpfHz.coerceIn(45f, 110f)
        speakerHarmonicMix = harmonicMix.coerceIn(0f, 1f)
        NativeAudioEngine.nativeSetSpeakerSimulation(speakerSimEnabled, speakerHpfHz, speakerHarmonicMix)
    }

    override fun onCleared() {
        super.onCleared()
        decoder.stop()
        NativeAudioEngine.nativeStopEngine()
    }
}
