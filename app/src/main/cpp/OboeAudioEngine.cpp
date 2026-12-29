#include "OboeAudioEngine.h"

#include <android/log.h>
#include <cmath>
#include <cstring>

namespace papibeats {

namespace {
constexpr const char* kLogTag = "PapibeatsV2Core";
constexpr double kTwoPi = 6.28318530717958647692;
} // namespace

OboeAudioEngine::~OboeAudioEngine() {
    stop();
}

bool OboeAudioEngine::openStream() noexcept {
    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
        ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
        ->setSharingMode(oboe::SharingMode::Exclusive)
        ->setAudioApi(oboe::AudioApi::AAudio)
        ->setFormat(oboe::AudioFormat::Float)
        ->setChannelCount(oboe::ChannelCount::Stereo)
        ->setUsage(oboe::Usage::Media)
        ->setContentType(oboe::ContentType::Music)
        ->setDataCallback(this)
        ->setErrorCallback(this);

    oboe::Result result = builder.openStream(stream_);
    if (result != oboe::Result::OK) {
        __android_log_print(ANDROID_LOG_WARN, kLogTag,
                            "AAudio Exclusive open failed (%s). Falling back to Unspecified/Shared.",
                            oboe::convertToText(result));
        builder.setAudioApi(oboe::AudioApi::Unspecified)
            ->setSharingMode(oboe::SharingMode::Shared);
        result = builder.openStream(stream_);
        if (result != oboe::Result::OK || !stream_) {
            __android_log_print(ANDROID_LOG_ERROR, kLogTag,
                                "Oboe stream open failed: %s", oboe::convertToText(result));
            return false;
        }
    }

    const int32_t sr = stream_->getSampleRate();
    const int32_t burst = stream_->getFramesPerBurst();
    // Double-buffered burst is the sweet spot for low-latency stability without xruns
    stream_->setBufferSizeInFrames(burst * 2);

    sampleRate_.store(sr, std::memory_order_relaxed);
    framesPerBurst_.store(burst, std::memory_order_relaxed);
    isExclusive_.store(stream_->getSharingMode() == oboe::SharingMode::Exclusive,
                       std::memory_order_relaxed);
    isAAudio_.store(stream_->getAudioApi() == oboe::AudioApi::AAudio,
                    std::memory_order_relaxed);

    auto latencyResult = stream_->calculateLatencyMillis();
    if (latencyResult) {
        latencyMs_.store(static_cast<float>(latencyResult.value()), std::memory_order_relaxed);
    } else {
        const float estMs = (sr > 0) ? (1000.0f * static_cast<float>(burst * 2) / static_cast<float>(sr)) : 0.0f;
        latencyMs_.store(estMs, std::memory_order_relaxed);
    }

    dsp_.prepare(static_cast<double>(sr));

    __android_log_print(ANDROID_LOG_INFO, kLogTag,
                        "Oboe opened: api=%s sharing=%s sr=%d burst=%d latency=%.2fms",
                        isAAudio_.load() ? "AAudio" : "OpenSLES",
                        isExclusive_.load() ? "Exclusive" : "Shared",
                        sr, burst, latencyMs_.load());
    return true;
}

bool OboeAudioEngine::start() noexcept {
    if (stream_) {
        const auto state = stream_->getState();
        if (state == oboe::StreamState::Started || state == oboe::StreamState::Starting) {
            return true;
        }
    }

    if (!openStream()) {
        return false;
    }

    const oboe::Result res = stream_->requestStart();
    if (res != oboe::Result::OK) {
        __android_log_print(ANDROID_LOG_ERROR, kLogTag,
                            "Oboe requestStart failed: %s", oboe::convertToText(res));
        stop();
        return false;
    }
    return true;
}

void OboeAudioEngine::stop() noexcept {
    if (stream_) {
        stream_->requestStop();
        stream_->close();
        stream_.reset();
    }
    ringBuffer_.resetImmediate();
}

void OboeAudioEngine::setPlaying(bool playing) noexcept {
    isPlaying_.store(playing, std::memory_order_release);
}

void OboeAudioEngine::setTestSynthEnabled(bool enabled) noexcept {
    testSynthEnabled_.store(enabled, std::memory_order_release);
}

void OboeAudioEngine::clearBuffer() noexcept {
    ringBuffer_.requestClear();
}

int32_t OboeAudioEngine::pushPcmFloat(const float* samples, int32_t sampleCount) noexcept {
    if (samples == nullptr || sampleCount <= 0) return 0;
    return static_cast<int32_t>(ringBuffer_.write(samples, static_cast<size_t>(sampleCount)));
}

float OboeAudioEngine::getBufferFillRatio() const noexcept {
    return ringBuffer_.fillRatio();
}

int32_t OboeAudioEngine::getSampleRate() const noexcept {
    return sampleRate_.load(std::memory_order_relaxed);
}

void OboeAudioEngine::renderTestSynth(float* outInterleaved, int32_t numFrames) noexcept {
    // Rich stereo audition loop (120 BPM sub-bass kick + warm chord + airy top)
    // Lets the user immediately hear the 3D Sphere, AutoEq, and JBL Missing Fundamental
    const double sr = static_cast<double>(sampleRate_.load(std::memory_order_relaxed));
    const double samplesPerBeat = sr * 0.5; // 120 BPM
    constexpr double kChordL[4] = {220.0, 261.63, 293.66, 196.0};
    constexpr double kChordR[4] = {329.63, 392.0, 440.0, 293.66};

    for (int32_t i = 0; i < numFrames; ++i) {
        const uint64_t n = synthSampleCounter_++;
        const double beatPos = std::fmod(static_cast<double>(n), samplesPerBeat) / samplesPerBeat;
        const int barStep = static_cast<int>((static_cast<double>(n) / (samplesPerBeat * 4.0))) & 3;

        // 55 Hz sub-bass kick with exponential punch envelope
        const double kickFreq = 52.0 + 75.0 * std::exp(-beatPos * 28.0);
        const double kickEnv = std::exp(-beatPos * 7.5);
        synthPhaseSub_ += kTwoPi * kickFreq / sr;
        if (synthPhaseSub_ > kTwoPi) synthPhaseSub_ -= kTwoPi;
        const double sub = std::sin(synthPhaseSub_) * kickEnv * 0.42;

        // Stereo warm synth pad (distinct L/R harmonic voices so M/S width is clearly audible)
        synthPhasePadL_ += kTwoPi * kChordL[barStep] / sr;
        synthPhasePadR_ += kTwoPi * kChordR[barStep] / sr;
        if (synthPhasePadL_ > kTwoPi) synthPhasePadL_ -= kTwoPi;
        if (synthPhasePadR_ > kTwoPi) synthPhasePadR_ -= kTwoPi;

        const double padL = (std::sin(synthPhasePadL_) + 0.35 * std::sin(synthPhasePadL_ * 2.0)) * 0.16;
        const double padR = (std::sin(synthPhasePadR_) + 0.35 * std::sin(synthPhasePadR_ * 2.0)) * 0.16;

        // Crisp 9.5 kHz hi-hat shimmer on off-beats so HighShelf / Treble Air is audible
        const double hatPos = std::fmod(static_cast<double>(n) + samplesPerBeat * 0.5, samplesPerBeat) / samplesPerBeat;
        const double hatEnv = std::exp(-hatPos * 35.0);
        synthPhaseAir_ += kTwoPi * 9200.0 / sr;
        if (synthPhaseAir_ > kTwoPi) synthPhaseAir_ -= kTwoPi;
        const double air = std::sin(synthPhaseAir_) * std::sin(synthPhaseAir_ * 1.37) * hatEnv * 0.14;

        outInterleaved[i * 2] = static_cast<float>(sub + padL + air * 0.85);
        outInterleaved[i * 2 + 1] = static_cast<float>(sub + padR + air * 1.15);
    }
}

oboe::DataCallbackResult OboeAudioEngine::onAudioReady(
    oboe::AudioStream* audioStream,
    void* audioData,
    int32_t numFrames
) {
    auto* out = static_cast<float*>(audioData);
    const size_t totalSamples = static_cast<size_t>(numFrames) * 2;

    if (audioStream != nullptr) {
        auto xruns = audioStream->getXRunCount();
        if (xruns) {
            xrunCount_.store(xruns.value(), std::memory_order_relaxed);
        }
        auto lat = audioStream->calculateLatencyMillis();
        if (lat) {
            latencyMs_.store(static_cast<float>(lat.value()), std::memory_order_relaxed);
        }
    }

    if (testSynthEnabled_.load(std::memory_order_acquire)) {
        renderTestSynth(out, numFrames);
        dsp_.processInterleavedStereo(out, numFrames);
        return oboe::DataCallbackResult::Continue;
    }

    if (!isPlaying_.load(std::memory_order_acquire)) {
        std::memset(out, 0, totalSamples * sizeof(float));
        return oboe::DataCallbackResult::Continue;
    }

    const size_t readSamples = ringBuffer_.read(out, totalSamples);
    if (readSamples < totalSamples) {
        std::memset(out + readSamples, 0, (totalSamples - readSamples) * sizeof(float));
    }

    dsp_.processInterleavedStereo(out, numFrames);
    return oboe::DataCallbackResult::Continue;
}

void OboeAudioEngine::onErrorAfterClose(oboe::AudioStream* /*audioStream*/, oboe::Result error) {
    __android_log_print(ANDROID_LOG_WARN, kLogTag,
                        "Audio stream disconnected (%s), attempting automatic restart...",
                        oboe::convertToText(error));
    if (error == oboe::Result::ErrorDisconnected) {
        // Re-open on device route change (e.g., plugging in USB-C DAC or BT headphones)
        start();
    }
}

EngineTelemetry OboeAudioEngine::getTelemetry() const noexcept {
    EngineTelemetry t;
    t.sampleRate = sampleRate_.load(std::memory_order_relaxed);
    t.framesPerBurst = framesPerBurst_.load(std::memory_order_relaxed);
    t.latencyMs = latencyMs_.load(std::memory_order_relaxed);
    t.isExclusive = isExclusive_.load(std::memory_order_relaxed);
    t.isAAudio = isAAudio_.load(std::memory_order_relaxed);
    t.xrunCount = xrunCount_.load(std::memory_order_relaxed);
    t.ringFillRatio = ringBuffer_.fillRatio();
    t.dsp = dsp_.getTelemetry();
    return t;
}

} // namespace papibeats
