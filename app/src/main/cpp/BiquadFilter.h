#pragma once

#include <algorithm>
#include <cmath>
#include <cstdint>

namespace papibeats {

enum class FilterType : int32_t {
    Bypass = 0,
    Peaking = 1,   // PK (AutoEq parametric bell)
    LowShelf = 2,  // LSC
    HighShelf = 3, // HSC
    HighPass = 4,  // HPF (protective sub-bass roll-off)
    LowPass = 5,   // LPF
    BandPass = 6   // BPF (Missing Fundamental sidechain extraction)
};

struct BiquadCoeffs {
    double b0 = 1.0;
    double b1 = 0.0;
    double b2 = 0.0;
    double a1 = 0.0;
    double a2 = 0.0;
};

/**
 * Direct Form II Transposed IIR Biquad filter using float64 (double) state
 * accumulators and float64 coefficients, operating on float32 PCM I/O.
 *
 * Using float64 accumulators eliminates low-frequency quantization noise and
 * limit-cycle instability (20-120 Hz) while keeping SIMD-friendly float32 I/O.
 */
class BiquadFilter64 {
public:
    BiquadFilter64() = default;

    void reset() noexcept {
        z1_ = 0.0;
        z2_ = 0.0;
    }

    void setCoefficients(const BiquadCoeffs& c) noexcept {
        c_ = c;
    }

    static BiquadCoeffs computeCoefficients(
        FilterType type,
        double sampleRate,
        double freqHz,
        double gainDb,
        double q
    ) noexcept {
        BiquadCoeffs out;
        if (type == FilterType::Bypass || sampleRate <= 0.0) {
            return out;
        }

        const double nyquist = sampleRate * 0.49;
        const double fc = std::clamp(freqHz, 12.0, nyquist);
        const double safeQ = std::clamp(q, 0.1, 18.0);
        const double w0 = 2.0 * kPi * fc / sampleRate;
        const double cosW0 = std::cos(w0);
        const double sinW0 = std::sin(w0);
        const double alpha = sinW0 / (2.0 * safeQ);
        const double A = std::pow(10.0, gainDb / 40.0);

        double b0 = 1.0, b1 = 0.0, b2 = 0.0;
        double a0 = 1.0, a1 = 0.0, a2 = 0.0;

        switch (type) {
            case FilterType::Peaking:
                b0 = 1.0 + alpha * A;
                b1 = -2.0 * cosW0;
                b2 = 1.0 - alpha * A;
                a0 = 1.0 + alpha / A;
                a1 = -2.0 * cosW0;
                a2 = 1.0 - alpha / A;
                break;

            case FilterType::LowShelf: {
                const double sqrtA = std::sqrt(A);
                const double twoSqrtAAlpha = 2.0 * sqrtA * alpha;
                b0 = A * ((A + 1.0) - (A - 1.0) * cosW0 + twoSqrtAAlpha);
                b1 = 2.0 * A * ((A - 1.0) - (A + 1.0) * cosW0);
                b2 = A * ((A + 1.0) - (A - 1.0) * cosW0 - twoSqrtAAlpha);
                a0 = (A + 1.0) + (A - 1.0) * cosW0 + twoSqrtAAlpha;
                a1 = -2.0 * ((A - 1.0) + (A + 1.0) * cosW0);
                a2 = (A + 1.0) + (A - 1.0) * cosW0 - twoSqrtAAlpha;
                break;
            }

            case FilterType::HighShelf: {
                const double sqrtA = std::sqrt(A);
                const double twoSqrtAAlpha = 2.0 * sqrtA * alpha;
                b0 = A * ((A + 1.0) + (A - 1.0) * cosW0 + twoSqrtAAlpha);
                b1 = -2.0 * A * ((A - 1.0) + (A + 1.0) * cosW0);
                b2 = A * ((A + 1.0) + (A - 1.0) * cosW0 - twoSqrtAAlpha);
                a0 = (A + 1.0) - (A - 1.0) * cosW0 + twoSqrtAAlpha;
                a1 = 2.0 * ((A - 1.0) - (A + 1.0) * cosW0);
                a2 = (A + 1.0) - (A - 1.0) * cosW0 - twoSqrtAAlpha;
                break;
            }

            case FilterType::HighPass:
                b0 = (1.0 + cosW0) * 0.5;
                b1 = -(1.0 + cosW0);
                b2 = (1.0 + cosW0) * 0.5;
                a0 = 1.0 + alpha;
                a1 = -2.0 * cosW0;
                a2 = 1.0 - alpha;
                break;

            case FilterType::LowPass:
                b0 = (1.0 - cosW0) * 0.5;
                b1 = 1.0 - cosW0;
                b2 = (1.0 - cosW0) * 0.5;
                a0 = 1.0 + alpha;
                a1 = -2.0 * cosW0;
                a2 = 1.0 - alpha;
                break;

            case FilterType::BandPass:
                b0 = alpha;
                b1 = 0.0;
                b2 = -alpha;
                a0 = 1.0 + alpha;
                a1 = -2.0 * cosW0;
                a2 = 1.0 - alpha;
                break;

            case FilterType::Bypass:
            default:
                return out;
        }

        if (std::abs(a0) < 1e-12) return out;
        const double invA0 = 1.0 / a0;
        out.b0 = b0 * invA0;
        out.b1 = b1 * invA0;
        out.b2 = b2 * invA0;
        out.a1 = a1 * invA0;
        out.a2 = a2 * invA0;
        return out;
    }

    inline double processSample(double x) noexcept {
        const double y = c_.b0 * x + z1_;
        z1_ = c_.b1 * x - c_.a1 * y + z2_;
        z2_ = c_.b2 * x - c_.a2 * y;

        // Flush tiny denormals to zero to avoid CPU stalls
        if (std::abs(z1_) < 1e-18) z1_ = 0.0;
        if (std::abs(z2_) < 1e-18) z2_ = 0.0;
        return y;
    }

private:
    static constexpr double kPi = 3.14159265358979323846;

    BiquadCoeffs c_{};
    double z1_ = 0.0;
    double z2_ = 0.0;
};

class StereoBiquad64 {
public:
    void reset() noexcept {
        left_.reset();
        right_.reset();
    }

    void setCoefficients(const BiquadCoeffs& c) noexcept {
        left_.setCoefficients(c);
        right_.setCoefficients(c);
    }

    inline void processStereo(double& l, double& r) noexcept {
        l = left_.processSample(l);
        r = right_.processSample(r);
    }

private:
    BiquadFilter64 left_{};
    BiquadFilter64 right_{};
};

} // namespace papibeats
