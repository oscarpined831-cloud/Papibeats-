#include "DspPipeline.h"

#include <algorithm>
#include <cmath>

namespace papibeats {

namespace {
inline double dbToLinear(double db) noexcept {
    return std::pow(10.0, db / 20.0);
}

inline double linearToDb(double lin) noexcept {
    return 20.0 * std::log10(std::max(lin, 1e-6));
}
} // namespace

void DspPipeline::prepare(double sampleRate) noexcept {
    sampleRate_ = (sampleRate > 8000.0) ? sampleRate : 48000.0;

    // 120 Hz low-pass for mono-safe bass splitting in Mid/Side stereo widening
    bassMonoSplitLpf_.setCoefficients(
        BiquadFilter64::computeCoefficients(FilterType::LowPass, sampleRate_, 120.0, 0.0, 0.707)
    );

    // Missing Fundamental sub-extractor (35-85 Hz) and harmonic bandpass (105-240 Hz)
    subExtractHpf_.setCoefficients(
        BiquadFilter64::computeCoefficients(FilterType::HighPass, sampleRate_, 35.0, 0.0, 0.707)
    );
    subExtractLpf_.setCoefficients(
        BiquadFilter64::computeCoefficients(FilterType::LowPass, sampleRate_, 85.0, 0.0, 0.707)
    );
    harmonicCleanBpf_.setCoefficients(
        BiquadFilter64::computeCoefficients(FilterType::BandPass, sampleRate_, 155.0, 0.0, 1.15)
    );

    // Portable speaker (JBL Charge Essential 2) voicing curves
    speakerVoicingLow_.setCoefficients(
        BiquadFilter64::computeCoefficients(FilterType::Peaking, sampleRate_, 105.0, 2.5, 1.2)
    );
    speakerVoicingMid_.setCoefficients(
        BiquadFilter64::computeCoefficients(FilterType::Peaking, sampleRate_, 450.0, -1.5, 1.0)
    );
    speakerVoicingHigh_.setCoefficients(
        BiquadFilter64::computeCoefficients(FilterType::HighShelf, sampleRate_, 8500.0, 2.0, 0.707)
    );

    updateSpeakerFilters(static_cast<double>(targetSpeakerHpfHz_.load(std::memory_order_relaxed)));
    lastFilterLowDb_ = 999.0;
    lastFilterHighDb_ = 999.0;
    updateSphereFilters(0.0, 0.0);

    // Limiter time constants (0.5 ms attack, 85 ms musical release)
    limiterAttackCoeff_ = std::exp(-1.0 / (0.0005 * sampleRate_));
    limiterReleaseCoeff_ = std::exp(-1.0 / (0.085 * sampleRate_));

    resetStates();
    appliedAutoEqVersion_ = 0; // Force reload of active AutoEq bank
}

void DspPipeline::resetStates() noexcept {
    for (auto& f : autoEqFilters_) {
        f.reset();
    }
    sphereLowShelf_.reset();
    sphereHighShelf_.reset();
    bassMonoSplitLpf_.reset();
    speakerHpf_.reset();
    subExtractLpf_.reset();
    subExtractHpf_.reset();
    harmonicCleanBpf_.reset();
    speakerVoicingLow_.reset();
    speakerVoicingMid_.reset();
    speakerVoicingHigh_.reset();
    limiterEnvelope_ = 1.0;
}

void DspPipeline::setSphereParams(float xNorm, float yNorm, float maxBoostDb, bool autoGainEnabled) noexcept {
    // Hard safety cap: ±9.0 dB maximum to prevent mechanical driver destruction and severe acoustic THD
    const float safeMax = std::clamp(maxBoostDb, 3.0f, 9.0f);
    targetSphereX_.store(std::clamp(xNorm, -1.0f, 1.0f), std::memory_order_relaxed);
    targetSphereY_.store(std::clamp(yNorm, -1.0f, 1.0f), std::memory_order_relaxed);
    targetMaxBoostDb_.store(safeMax, std::memory_order_relaxed);
    targetAutoGainEnabled_.store(autoGainEnabled, std::memory_order_relaxed);
}

void DspPipeline::setAutoEqProfile(const AutoEqProfileBank& profile) noexcept {
    const int32_t currentSlot = activeAutoEqSlot_.load(std::memory_order_relaxed);
    const int32_t nextSlot = 1 - currentSlot;

    autoEqBanks_[nextSlot] = profile;
    autoEqBanks_[nextSlot].numBands = std::clamp(profile.numBands, 0, kMaxAutoEqBands);
    autoEqBanks_[nextSlot].preampDb = std::clamp(profile.preampDb, -18.0f, 6.0f);

    activeAutoEqSlot_.store(nextSlot, std::memory_order_release);
    autoEqVersion_.fetch_add(1, std::memory_order_release);
}

void DspPipeline::setSpeakerSimulation(bool enabled, float hpfHz, float harmonicMix) noexcept {
    targetSpeakerSimEnabled_.store(enabled, std::memory_order_relaxed);
    targetSpeakerHpfHz_.store(std::clamp(hpfHz, 45.0f, 110.0f), std::memory_order_relaxed);
    targetHarmonicMix_.store(std::clamp(harmonicMix, 0.0f, 1.0f), std::memory_order_relaxed);
}

void DspPipeline::applyPendingAutoEqIfNeeded() noexcept {
    const uint32_t version = autoEqVersion_.load(std::memory_order_acquire);
    if (version == appliedAutoEqVersion_) return;

    const int32_t slot = activeAutoEqSlot_.load(std::memory_order_acquire);
    const AutoEqProfileBank& bank = autoEqBanks_[slot];

    autoEqPreampLinear_ = dbToLinear(static_cast<double>(bank.preampDb));
    activeAutoEqBands_ = bank.numBands;

    for (int32_t i = 0; i < activeAutoEqBands_; ++i) {
        const auto& spec = bank.bands[i];
        const double clampedGain = std::clamp(static_cast<double>(spec.gainDb), -12.0, 12.0);
        autoEqFilters_[i].setCoefficients(
            BiquadFilter64::computeCoefficients(
                spec.type,
                sampleRate_,
                static_cast<double>(spec.freqHz),
                clampedGain,
                static_cast<double>(spec.q)
            )
        );
        autoEqFilters_[i].reset();
    }

    appliedAutoEqVersion_ = version;
}

void DspPipeline::updateSphereFilters(double lowDb, double highDb) noexcept {
    if (std::abs(lowDb - lastFilterLowDb_) > 0.02) {
        sphereLowShelf_.setCoefficients(
            BiquadFilter64::computeCoefficients(FilterType::LowShelf, sampleRate_, 85.0, lowDb, 0.72)
        );
        lastFilterLowDb_ = lowDb;
    }
    if (std::abs(highDb - lastFilterHighDb_) > 0.02) {
        sphereHighShelf_.setCoefficients(
            BiquadFilter64::computeCoefficients(FilterType::HighShelf, sampleRate_, 8500.0, highDb, 0.72)
        );
        lastFilterHighDb_ = highDb;
    }
}

void DspPipeline::updateSpeakerFilters(double hpfHz) noexcept {
    if (std::abs(hpfHz - lastSpeakerHpfHz_) > 0.5) {
        speakerHpf_.setCoefficients(
            BiquadFilter64::computeCoefficients(FilterType::HighPass, sampleRate_, hpfHz, 0.0, 0.707)
        );
        lastSpeakerHpfHz_ = hpfHz;
    }
}

void DspPipeline::processInterleavedStereo(float* interleavedBuffer, int32_t numFrames) noexcept {
    if (interleavedBuffer == nullptr || numFrames <= 0) return;

    applyPendingAutoEqIfNeeded();

    const double maxBoost = static_cast<double>(targetMaxBoostDb_.load(std::memory_order_relaxed));
    const double sx = static_cast<double>(targetSphereX_.load(std::memory_order_relaxed));
    const double sy = static_cast<double>(targetSphereY_.load(std::memory_order_relaxed));
    const bool autoGainOn = targetAutoGainEnabled_.load(std::memory_order_relaxed);

    // Map 3D Sphere Y (-1 bottom = warm bass, +1 top = crisp air/treble) with smooth complementary tilt
    const double desiredLowDb = std::clamp((-sy) * maxBoost, -maxBoost * 0.5, maxBoost);
    const double desiredHighDb = std::clamp((sy) * maxBoost, -maxBoost * 0.5, maxBoost);
    // Map X (-1 intimate/focused -> 0.65x width, +1 wide soundstage -> 1.45x width)
    const double desiredWidth = 1.0 + sx * 0.42;

    // Loudness-weighted compensatory Auto-Gain (prevents digital overload & balances perceived level)
    double desiredAutoGainDb = 0.0;
    if (autoGainOn) {
        const double lowComp = std::max(0.0, desiredLowDb) * 0.58;
        const double highComp = std::max(0.0, desiredHighDb) * 0.36;
        const double widthComp = std::max(0.0, desiredWidth - 1.0) * 2.2;
        desiredAutoGainDb = -(lowComp + highComp + widthComp);
    }
    const double desiredAutoGainLin = dbToLinear(desiredAutoGainDb);

    // Speaker sim targets
    const bool speakerEnabled = targetSpeakerSimEnabled_.load(std::memory_order_relaxed);
    const double desiredSpeakerBlend = speakerEnabled ? 1.0 : 0.0;
    const double speakerHpfHz = static_cast<double>(targetSpeakerHpfHz_.load(std::memory_order_relaxed));
    const double harmonicMix = static_cast<double>(targetHarmonicMix_.load(std::memory_order_relaxed));
    updateSpeakerFilters(speakerHpfHz);

    // Smooth per-block filter coefficient targets (anti-zipper)
    constexpr double kBlockAlpha = 0.18;
    currentLowDb_ += (desiredLowDb - currentLowDb_) * kBlockAlpha;
    currentHighDb_ += (desiredHighDb - currentHighDb_) * kBlockAlpha;
    updateSphereFilters(currentLowDb_, currentHighDb_);

    // Per-sample smoothing factor (~15 ms time constant)
    const double sampleSmooth = 1.0 - std::exp(-1.0 / (0.015 * sampleRate_));
    constexpr double kLimiterCeiling = 0.89125093813; // -1.0 dBTP

    double blockPeakL = 0.0;
    double blockPeakR = 0.0;
    double minGainReduction = 1.0;

    for (int32_t i = 0; i < numFrames; ++i) {
        double l = static_cast<double>(interleavedBuffer[i * 2]);
        double r = static_cast<double>(interleavedBuffer[i * 2 + 1]);

        // --- Stage 1: AutoEq Parametric Headphone Calibration (float64 accumulators) ---
        if (activeAutoEqBands_ > 0) {
            l *= autoEqPreampLinear_;
            r *= autoEqPreampLinear_;
            for (int32_t b = 0; b < activeAutoEqBands_; ++b) {
                autoEqFilters_[b].processStereo(l, r);
            }
        }

        // --- Stage 2: Esfera 3D ("Método Tyler") Recalibrated + Mono-Safe M/S Width ---
        sphereLowShelf_.processStereo(l, r);
        sphereHighShelf_.processStereo(l, r);

        currentWidth_ += (desiredWidth - currentWidth_) * sampleSmooth;
        if (std::abs(currentWidth_ - 1.0) > 1e-4) {
            double lowL = l;
            double lowR = r;
            bassMonoSplitLpf_.processStereo(lowL, lowR);
            const double lowMono = 0.5 * (lowL + lowR);

            const double hiL = l - lowL;
            const double hiR = r - lowR;
            const double mid = 0.5 * (hiL + hiR);
            const double side = 0.5 * (hiL - hiR) * currentWidth_;

            l = lowMono + (mid + side);
            r = lowMono + (mid - side);
        }

        // Smooth compensatory Auto-Gain
        currentAutoGainLinear_ += (desiredAutoGainLin - currentAutoGainLinear_) * sampleSmooth;
        l *= currentAutoGainLinear_;
        r *= currentAutoGainLinear_;

        // --- Stage 3: Portable Speaker Sim (JBL Charge) + Missing Fundamental ---
        currentSpeakerBlend_ += (desiredSpeakerBlend - currentSpeakerBlend_) * sampleSmooth;
        if (currentSpeakerBlend_ > 1e-4) {
            const double dryL = l;
            const double dryR = r;

            // Extract mono sub-bass (35-85 Hz) BEFORE protective HPF
            const double monoIn = 0.5 * (l + r);
            const double sub = subExtractLpf_.processSample(subExtractHpf_.processSample(monoIn));

            // Generate 2nd + 3rd upper harmonics (psychoacoustic Missing Fundamental)
            // Full-wave rectification creates strong even harmonics (2f); soft tanh adds odd (3f)
            const double rect = std::abs(sub) - 0.35 * sub * sub;
            const double shaped = std::tanh((rect * 2.2 + sub * 1.4) * 1.8) * 0.45;
            const double harmonics = harmonicCleanBpf_.processSample(shaped) * harmonicMix * 0.85;

            // Protective HPF removes sub-62 Hz excursion that small cones cannot reproduce
            double spkL = l;
            double spkR = r;
            speakerHpf_.processStereo(spkL, spkR);
            spkL += harmonics;
            spkR += harmonics;

            // Portable speaker acoustic voicing
            speakerVoicingLow_.processStereo(spkL, spkR);
            speakerVoicingMid_.processStereo(spkL, spkR);
            speakerVoicingHigh_.processStereo(spkL, spkR);

            l = dryL + (spkL - dryL) * currentSpeakerBlend_;
            r = dryR + (spkR - dryR) * currentSpeakerBlend_;
        }

        // --- Stage 4: Soft-Knee True-Peak Limiter (-1.0 dBTP ceiling) ---
        const double absPeak = std::max(std::abs(l), std::abs(r));
        double targetGain = 1.0;
        if (absPeak > kLimiterCeiling) {
            targetGain = kLimiterCeiling / absPeak;
        }

        if (targetGain < limiterEnvelope_) {
            limiterEnvelope_ = targetGain + (limiterEnvelope_ - targetGain) * limiterAttackCoeff_;
        } else {
            limiterEnvelope_ = targetGain + (limiterEnvelope_ - targetGain) * limiterReleaseCoeff_;
        }

        l *= limiterEnvelope_;
        r *= limiterEnvelope_;

        // Hard safety saturation guard at -0.3 dBFS to guarantee zero digital wrap/clip
        l = std::clamp(l, -0.966, 0.966);
        r = std::clamp(r, -0.966, 0.966);

        blockPeakL = std::max(blockPeakL, std::abs(l));
        blockPeakR = std::max(blockPeakR, std::abs(r));
        minGainReduction = std::min(minGainReduction, limiterEnvelope_);

        interleavedBuffer[i * 2] = static_cast<float>(l);
        interleavedBuffer[i * 2 + 1] = static_cast<float>(r);
    }

    telemetryPeakL_.store(static_cast<float>(blockPeakL), std::memory_order_relaxed);
    telemetryPeakR_.store(static_cast<float>(blockPeakR), std::memory_order_relaxed);
    telemetryGrDb_.store(static_cast<float>(linearToDb(minGainReduction)), std::memory_order_relaxed);
    telemetryAutoGainDb_.store(static_cast<float>(linearToDb(currentAutoGainLinear_)), std::memory_order_relaxed);
    telemetryLowDb_.store(static_cast<float>(currentLowDb_), std::memory_order_relaxed);
    telemetryHighDb_.store(static_cast<float>(currentHighDb_), std::memory_order_relaxed);
    telemetryWidth_.store(static_cast<float>(currentWidth_), std::memory_order_relaxed);
}

DspTelemetry DspPipeline::getTelemetry() const noexcept {
    DspTelemetry t;
    t.peakL = telemetryPeakL_.load(std::memory_order_relaxed);
    t.peakR = telemetryPeakR_.load(std::memory_order_relaxed);
    t.gainReductionDb = telemetryGrDb_.load(std::memory_order_relaxed);
    t.autoGainDb = telemetryAutoGainDb_.load(std::memory_order_relaxed);
    t.sphereLowDb = telemetryLowDb_.load(std::memory_order_relaxed);
    t.sphereHighDb = telemetryHighDb_.load(std::memory_order_relaxed);
    t.stereoWidth = telemetryWidth_.load(std::memory_order_relaxed);
    return t;
}

} // namespace papibeats
