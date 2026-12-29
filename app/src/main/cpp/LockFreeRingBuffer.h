#pragma once

#include <algorithm>
#include <array>
#include <atomic>
#include <cstddef>
#include <cstdint>
#include <cstring>

namespace papibeats {

/**
 * Lock-free Single-Producer Single-Consumer (SPSC) ring buffer for interleaved
 * stereo float32 PCM samples.
 *
 * - Producer: Kotlin MediaCodec decoder thread (via JNI nativePushPcmFloat).
 * - Consumer: Google Oboe real-time audio callback thread (onAudioReady).
 * - Zero heap allocations, zero locks, zero GC interaction on the audio thread.
 */
template <size_t CapacitySamples = 131072> // 65,536 stereo frames (~1.36 s @ 48 kHz)
class LockFreeRingBuffer {
    static_assert((CapacitySamples & (CapacitySamples - 1)) == 0,
                  "CapacitySamples must be a power of two.");

public:
    LockFreeRingBuffer() = default;

    // Non-copyable / non-movable
    LockFreeRingBuffer(const LockFreeRingBuffer&) = delete;
    LockFreeRingBuffer& operator=(const LockFreeRingBuffer&) = delete;

    /**
     * Producer thread only: writes up to `count` interleaved float samples.
     * Returns the actual number of samples written.
     */
    size_t write(const float* src, size_t count) noexcept {
        if (src == nullptr || count == 0) return 0;

        const size_t w = writeIndex_.load(std::memory_order_relaxed);
        const size_t r = readIndex_.load(std::memory_order_acquire);
        const size_t used = w - r;
        const size_t freeSpace = CapacitySamples - used;
        const size_t toWrite = std::min(count, freeSpace);

        if (toWrite == 0) return 0;

        const size_t start = w & kMask;
        const size_t firstPart = std::min(toWrite, CapacitySamples - start);
        std::memcpy(&buffer_[start], src, firstPart * sizeof(float));

        const size_t secondPart = toWrite - firstPart;
        if (secondPart > 0) {
            std::memcpy(&buffer_[0], src + firstPart, secondPart * sizeof(float));
        }

        writeIndex_.store(w + toWrite, std::memory_order_release);
        return toWrite;
    }

    /**
     * Consumer (Oboe audio thread) only: reads up to `count` interleaved float samples.
     * Returns the actual number of samples read.
     */
    size_t read(float* dst, size_t count) noexcept {
        if (clearRequested_.exchange(false, std::memory_order_acq_rel)) {
            const size_t latestWrite = writeIndex_.load(std::memory_order_acquire);
            readIndex_.store(latestWrite, std::memory_order_release);
            return 0;
        }

        if (dst == nullptr || count == 0) return 0;

        const size_t r = readIndex_.load(std::memory_order_relaxed);
        const size_t w = writeIndex_.load(std::memory_order_acquire);
        const size_t available = w - r;
        const size_t toRead = std::min(count, available);

        if (toRead == 0) return 0;

        const size_t start = r & kMask;
        const size_t firstPart = std::min(toRead, CapacitySamples - start);
        std::memcpy(dst, &buffer_[start], firstPart * sizeof(float));

        const size_t secondPart = toRead - firstPart;
        if (secondPart > 0) {
            std::memcpy(dst + firstPart, &buffer_[0], secondPart * sizeof(float));
        }

        readIndex_.store(r + toRead, std::memory_order_release);
        return toRead;
    }

    /**
     * Thread-safe request to discard buffered audio (e.g., on track switch / seek).
     * Consumer applies the drain atomically on the next callback.
     */
    void requestClear() noexcept {
        clearRequested_.store(true, std::memory_order_release);
    }

    /**
     * Only safe when audio stream is stopped.
     */
    void resetImmediate() noexcept {
        clearRequested_.store(false, std::memory_order_relaxed);
        readIndex_.store(0, std::memory_order_relaxed);
        writeIndex_.store(0, std::memory_order_relaxed);
    }

    size_t availableRead() const noexcept {
        const size_t w = writeIndex_.load(std::memory_order_acquire);
        const size_t r = readIndex_.load(std::memory_order_acquire);
        return w - r;
    }

    size_t availableWrite() const noexcept {
        return CapacitySamples - availableRead();
    }

    float fillRatio() const noexcept {
        return static_cast<float>(availableRead()) / static_cast<float>(CapacitySamples);
    }

    static constexpr size_t capacity() noexcept { return CapacitySamples; }

private:
    static constexpr size_t kMask = CapacitySamples - 1;

    alignas(64) std::atomic<size_t> writeIndex_{0};
    alignas(64) std::atomic<size_t> readIndex_{0};
    alignas(64) std::atomic<bool> clearRequested_{false};
    alignas(64) std::array<float, CapacitySamples> buffer_{};
};

} // namespace papibeats
