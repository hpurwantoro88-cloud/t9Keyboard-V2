#pragma once
#include <cstdint>
#include <memory>
#include <atomic>
#include <vector>
#include <mutex>
#include <oboe/Oboe.h>

enum class SoundStyle : uint32_t {
    MECHANICAL_CLASSIC = 0,
    MODERN_SOFT = 1,
    MINIMALIST_CLICK = 2
};

class AudioEngine : public oboe::AudioStreamDataCallback {
public:
    AudioEngine();
    ~AudioEngine();

    bool start();
    void stop();
    bool stopIfIdle();

    void playClick(SoundStyle style, float volume);

    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream *oboeStream,
        void *audioData,
        int32_t numFrames) override;

private:
    static constexpr int64_t IDLE_TIMEOUT_FRAMES = 48000 * 8; // 8 seconds of silence before auto-idle

    std::mutex streamMutex;
    std::shared_ptr<oboe::AudioStream> stream;
    std::atomic<bool> streamHealthy{false};
    std::atomic<bool> startFailed{false};
    std::atomic<bool> isPlaying{false};
    std::atomic<int64_t> idleFrames{0};
    std::atomic<bool> idleStopRequested{false};
    std::atomic<size_t> playbackFrameIndex{0};
    std::atomic<SoundStyle> currentStyle{SoundStyle::MECHANICAL_CLASSIC};
    std::atomic<float> currentVolume{0.6f};

    // Pre-synthesized waveform buffers (at 48000 Hz, ~15-20ms short clicks)
    std::vector<float> mechanicalWaveform;
    std::vector<float> modernWaveform;
    std::vector<float> minimalistWaveform;

    void generateWaveforms();
};
