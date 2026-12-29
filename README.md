# Papibeats v2-Core (Android Studio · Kotlin + C++20 NDK + Google Oboe)

## Estructura de Ramas
- **`v1-experimental`** (tag `v1-experimental-freeze`): Prototipo original congelado intacto (Kotlin, `SpotifyAppRemoteController`, `SpotifyMediaController`, `SovereignDSPService`, scripts Python).
- **`v2-core`** (rama activa): Motor de audio profesional nativo en **C++20 + Google Oboe (AAudio Exclusive)** libre de pausas de Garbage Collector, listo para Android Studio.

## Qué incluye `v2-core`
1. **Motor Nativo C++20 + Google Oboe (`app/src/main/cpp/`)**:
   - `OboeAudioEngine.cpp`: Stream de salida estéreo `float32` con `AAudio` + `PerformanceMode::LowLatency` + `SharingMode::Exclusive` (fallback automático a `Shared`), telemetría en vivo (latencia real en ms, sample rate, burst, XRuns, picos L/R, Gain Reduction).
   - `LockFreeRingBuffer.h`: Buffer circular **SPSC lock-free** (`131,072` muestras, `std::atomic` acquire/release, cache-line aligned) entre el decodificador local (`WAV`/`MP3`/`FLAC`) y el callback de audio real-time.
   - `BiquadFilter.h`: Filtros IIR biquad Direct Form II Transposed con **acumuladores y coeficientes `float64` (`double`)** y protección contra denormales.
   - `DspPipeline.cpp`:
     - Banco paramétrico **AutoEq** double-buffered sin locks (hasta 10 bandas estéreo + preamp).
     - **Esfera 3D ("Método Tyler") recalibrada**: LowShelf (85 Hz) + HighShelf (8.5 kHz) con **tope seguro `±6 dB` (máx `±9 dB`)**, ancho estéreo Mid/Side seguro en fase (`<120 Hz` en mono) y **Auto-Gain compensatorio** suavizado por muestra.
     - **Simulación de Bocina Portátil (`JBL Charge Essential 2`)**: HPF protector de excursión (`62 Hz`) + **Síntesis de Fundamentales Ausentes (*Missing Fundamental*)** (extractor sub 35–85 Hz → armónicos 2.º/3.º → BPF 105–240 Hz) + voicing acústico.
     - **Limitador True-Peak Soft-Knee (`-1.0 dBTP`)**.
2. **Decodificador Local sin permisos peligrosos (`LocalAudioDecoder.kt`)**:
   - Usa Storage Access Framework (`OpenDocument`) + `MediaExtractor` + `MediaCodec` para reproducir **WAV, MP3, FLAC, M4A, OGG**, remuestreando a la frecuencia nativa de Oboe sin pasar por el mixer de Kotlin.
3. **Primer lote de 50 perfiles AutoEq + JBL Charge (`app/src/main/assets/autoeq_profiles_v2.json`)**:
   - Catálogo ligero JSON con 50 audífonos populares (Sony, Apple, Sennheiser, Audio-Technica, Beyerdynamic, Bose, JBL, Beats, Samsung, Moondrop, KZ, Truthear, 1HORA AUT211, etc.), perfil neutro `Flat` y preset `JBL Charge Essential 2`.
4. **UI Jetpack Compose (`MainActivity.kt`, `SpatialSpherePad.kt`)**:
   - Esfera 3D interactiva (X/Y) conectada directamente vía JNI (`NativeAudioEngine.kt`), selector buscable de 50 perfiles AutoEq, control en vivo de Missing Fundamental y Synth de prueba 120 BPM integrado.
