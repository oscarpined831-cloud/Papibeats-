#pragma once

#include "DspPipeline.h"
#include "LockFreeRingBuffer.h"

#include <atomic>
#include <cstdint>
#include <memory>
#include <oboe/Oboe.h>

namespace papibeats {

struct EngineTelemetry {
    int32_t sampleRate = 48000;
    int32_t framesPerBurst = 192;
    float latencyMs = 0.0f;
    bool isExclusive = false;
    bool isAAudio = false;
    int32_t xrunCount = 0;
    float ringFillRatio = 0.0f;
    DspTelemetry dsp{};
};

/**
 * Google Oboe real-time audio output engine targeting AAudio Exclusive mode
 * with lock-free SPSC RingBuffer consumption and zero-allocation DSP.
 */
class OboeAudioEngine : public oboe::AudioStreamDataCallback,
                        public oboe::AudioStreamErrorCallback {
public:
    OboeAudioEngine() = default;
    ~OboeAudioEngine() override;

    bool start() noexcept;
    void stop() noexcept;

    void setPlaying(bool playing) noexcept;
    void setTestSynthEnabled(bool enabled) noexcept;
    void clearBuffer() noexcept;

    int32_t pushPcmFloat(const float* samples, int32_t sampleCount) noexcept;
    float getBufferFillRatio() const noexcept;
    int32_t getSampleRate() const noexcept;

    DspPipeline& dsp() noexcept { return dsp_; }
    EngineTelemetry getTelemetry() const noexcept;

    // oboe::AudioStreamDataCallback
    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream* audioStream,
        void* audioData,
        int32_t numFrames
    ) override;

    // oboe::AudioStreamErrorCallback
    void onErrorAfterClose(oboe::AudioStream* audioStream, oboe::Result error) override;

private:
    bool openStream() noexcept;
    void renderTestSynth(float* outInterleaved, int32_t numFrames) noexcept;

    std::shared_ptr<oboe::AudioStream> stream_;
    LockFreeRingBuffer<131072> ringBuffer_{};
    DspPipeline dsp_{};

    std::atomic<bool> isPlaying_{false};
    std::atomic<bool> testSynthEnabled_{false};
    std::atomic<int32_t> sampleRate_{48000};
    std::atomic<int32_t> framesPerBurst_{192};
    std::atomic<float> latencyMs_{0.0f};
    std::atomic<bool> isExclusive_{false};
    std::atomic<bool> isAAudio_{false};
    std::atomic<int32_t> xrunCount_{0};

    // Built-in stereo musical audition synth state (for instant DSP testing without files)
    double synthPhaseSub_ = 0.0;
    double synthPhasePadL_ = 0.0;
    double synthPhasePadR_ = 0.0;
    double synthPhaseAir_ = 0.0;
    uint64_t synthSampleCounter_ = 0;
};

} // namespace papibeats
