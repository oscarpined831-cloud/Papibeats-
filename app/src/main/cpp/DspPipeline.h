#pragma once

#include "BiquadFilter.h"
#include <array>
#include <atomic>
#include <cstdint>

namespace papibeats {

constexpr int32_t kMaxAutoEqBands = 10;

struct AutoEqBandSpec {
    FilterType type = FilterType::Bypass;
    float freqHz = 1000.0f;
    float gainDb = 0.0f;
    float q = 1.0f;
};

struct AutoEqProfileBank {
    float preampDb = 0.0f;
    int32_t numBands = 0;
    std::array<AutoEqBandSpec, kMaxAutoEqBands> bands{};
};

struct DspTelemetry {
    float peakL = 0.0f;
    float peakR = 0.0f;
    float gainReductionDb = 0.0f;
    float autoGainDb = 0.0f;
    float sphereLowDb = 0.0f;
    float sphereHighDb = 0.0f;
    float stereoWidth = 1.0f;
};

/**
 * Real-time lock-free DSP pipeline for Papibeats v2-core:
 *
 * 1. AutoEq Harman Parametric EQ Bank (up to 10 float64-accumulator stereo biquads + preamp)
 * 2. Recalibrated 3D Sphere ("Método Tyler") IIR Low/High Shelf (±6 to ±9 dB hard ceiling)
 *    + Phase-safe Mid/Side Stereo Width (keeps <120 Hz centered) + Loudness-weighted Auto-Gain
 * 3. Portable Speaker Simulation (JBL Charge Essential 2):
 *    - 62 Hz protective HPF (excursion protection)
 *    - Missing Fundamental Synthesizer (35-85 Hz -> 2nd/3rd harmonics -> 100-240 Hz BPF)
 *    - Portable speaker crossover voicing
 * 4. Soft-Knee True-Peak Ceiling Limiter (-1.0 dBTP)
 */
class DspPipeline {
public:
    DspPipeline() = default;

    void prepare(double sampleRate) noexcept;
    void resetStates() noexcept;

    // UI/JNI thread setters (lock-free atomic publication)
    void setSphereParams(float xNorm, float yNorm, float maxBoostDb, bool autoGainEnabled) noexcept;
    void setAutoEqProfile(const AutoEqProfileBank& profile) noexcept;
    void setSpeakerSimulation(bool enabled, float hpfHz, float harmonicMix) noexcept;

    // Real-time Oboe audio callback thread ONLY
    void processInterleavedStereo(float* interleavedBuffer, int32_t numFrames) noexcept;

    // UI thread telemetry reader
    DspTelemetry getTelemetry() const noexcept;

private:
    void applyPendingAutoEqIfNeeded() noexcept;
    void updateSphereFilters(double lowDb, double highDb) noexcept;
    void updateSpeakerFilters(double hpfHz) noexcept;

    double sampleRate_ = 48000.0;

    // Double-buffered lock-free AutoEq bank swap
    std::array<AutoEqProfileBank, 2> autoEqBanks_{};
    std::atomic<int32_t> activeAutoEqSlot_{0};
    std::atomic<uint32_t> autoEqVersion_{0};
    uint32_t appliedAutoEqVersion_ = 0;

    // Active AutoEq DSP filters (audio thread owned)
    double autoEqPreampLinear_ = 1.0;
    int32_t activeAutoEqBands_ = 0;
    std::array<StereoBiquad64, kMaxAutoEqBands> autoEqFilters_{};

    // Atomic Sphere parameters published from Compose UI via JNI
    std::atomic<float> targetSphereX_{0.0f};        // -1 (narrow) .. +1 (wide)
    std::atomic<float> targetSphereY_{0.0f};        // -1 (bass)   .. +1 (treble/air)
    std::atomic<float> targetMaxBoostDb_{6.0f};     // clamped to [3.0, 9.0] dB
    std::atomic<bool> targetAutoGainEnabled_{true};

    // Smoothed Sphere DSP state (audio thread owned)
    double currentLowDb_ = 0.0;
    double currentHighDb_ = 0.0;
    double currentWidth_ = 1.0;
    double currentAutoGainLinear_ = 1.0;
    double lastFilterLowDb_ = 999.0;
    double lastFilterHighDb_ = 999.0;

    StereoBiquad64 sphereLowShelf_{};
    StereoBiquad64 sphereHighShelf_{};
    StereoBiquad64 bassMonoSplitLpf_{}; // Extracts <120 Hz to keep bass centered during M/S width

    // Atomic Portable Speaker Sim (JBL Charge + Missing Fundamental)
    std::atomic<bool> targetSpeakerSimEnabled_{false};
    std::atomic<float> targetSpeakerHpfHz_{62.0f};
    std::atomic<float> targetHarmonicMix_{0.45f};

    double currentSpeakerBlend_ = 0.0;
    double lastSpeakerHpfHz_ = -1.0;
    StereoBiquad64 speakerHpf_{};
    BiquadFilter64 subExtractLpf_{};
    BiquadFilter64 subExtractHpf_{};
    BiquadFilter64 harmonicCleanBpf_{};
    StereoBiquad64 speakerVoicingLow_{};
    StereoBiquad64 speakerVoicingMid_{};
    StereoBiquad64 speakerVoicingHigh_{};

    // Soft-knee True-Peak Limiter (-1.0 dBTP = 0.89125 linear)
    double limiterEnvelope_ = 1.0;
    double limiterAttackCoeff_ = 0.0;
    double limiterReleaseCoeff_ = 0.0;

    // Telemetry (atomics updated per audio block)
    std::atomic<float> telemetryPeakL_{0.0f};
    std::atomic<float> telemetryPeakR_{0.0f};
    std::atomic<float> telemetryGrDb_{0.0f};
    std::atomic<float> telemetryAutoGainDb_{0.0f};
    std::atomic<float> telemetryLowDb_{0.0f};
    std::atomic<float> telemetryHighDb_{0.0f};
    std::atomic<float> telemetryWidth_{1.0f};
};

} // namespace papibeats
