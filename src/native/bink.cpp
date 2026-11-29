// binkw32.dll for the native host. Video is decoded by FFmpeg; file reads go through the game's
// BINKIO callback so movies stored inside RCF archives remain accessible.
#include <chrono>

#include "guest.h"
#include "startup_logo_policy.h"

#ifdef PROTORE_ENABLE_FFMPEG
extern "C" {
#include <libavcodec/avcodec.h>
#include <libavformat/avformat.h>
#include <libavutil/error.h>
#include <libavutil/imgutils.h>
#include <libavutil/pixdesc.h>
#include <libavutil/channel_layout.h>
#include <libswscale/swscale.h>
#include <libswresample/swresample.h>
}

#include <algorithm>
#include <cerrno>
#include <cstddef>
#include <cstring>
#include <initializer_list>
#include <memory>
#include <mutex>
#include <unordered_map>
#include <vector>
#endif

namespace native {

namespace {

auto g_start = std::chrono::steady_clock::now();

#define B(name) void b_##name(Ctx* c)

#ifndef PROTORE_ENABLE_FFMPEG
B(BinkSetMemory) { Return(c, 0, 2); }
B(BinkSetIO) { Return(c, 0, 1); }
B(BinkSetSoundSystem) { Return(c, 1, 2); }
B(BinkSetSoundTrack) { Return(c, 0, 2); }
B(BinkOpen) {
    Log("bink: BinkOpen(%s) -> FFmpeg support is not built in", Arg(c, 0) ? Str(Arg(c, 0)) : "");
    Return(c, 0, 2);
}
B(BinkClose) { Return(c, 0, 1); }
B(BinkWait) { Return(c, 0, 1); }
B(BinkDoFrame) { Return(c, 0, 1); }
B(BinkNextFrame) { Return(c, 0, 1); }
B(BinkPause) { Return(c, 0, 2); }
B(BinkSetSoundOnOff) { Return(c, 0, 2); }
B(BinkGetFrameBuffersInfo) { Return(c, 0, 2); }
B(BinkRegisterFrameBuffers) { Return(c, 0, 2); }
B(BinkSetVolume) { Return(c, 0, 3); }
B(BinkSetMixBins) { Return(c, 0, 4); }
B(BinkOpenTrack) { Return(c, 0, 2); }
B(BinkCloseTrack) { Return(c, 0, 1); }
#else

// Bink 1.9 frame-buffer ABI used by the game's D3D9 movie renderer.
struct BinkPlane {
    int32_t allocate;
    uint32_t buffer;
    uint32_t pitch;
};

struct BinkFramePlaneSet {
    BinkPlane y;
    BinkPlane cr;
    BinkPlane cb;
    BinkPlane alpha;
};

struct BinkFrameBuffers {
    int32_t totalFrames;
    uint32_t yaWidth;
    uint32_t yaHeight;
    uint32_t chromaWidth;
    uint32_t chromaHeight;
    uint32_t frameNum;
    BinkFramePlaneSet frames[2];
};

static_assert(sizeof(BinkFrameBuffers) == 0x78, "unexpected Bink frame-buffer ABI");
static_assert(offsetof(BinkFrameBuffers, frames) == 0x18, "unexpected Bink frame-buffer layout");

constexpr uint32_t kBinkHandleSize = 0x400;
constexpr uint32_t kBinkWidth = 0x00;
constexpr uint32_t kBinkHeight = 0x04;
constexpr uint32_t kBinkFrames = 0x08;
constexpr uint32_t kBinkFrameNum = 0x0c;
constexpr uint32_t kBinkLastFrameNum = 0x10;
constexpr uint32_t kBinkFrameRate = 0x14;
constexpr uint32_t kBinkFrameRateDiv = 0x18;
constexpr uint32_t kBinkOpenFlags = 0x20;
constexpr uint32_t kBinkSize = 0x28;
constexpr uint32_t kBinkNumTracks = 0xe0;
constexpr uint32_t kBinkPaused = 0xec;
constexpr uint32_t kBinkSoundOn = 0xf8;
constexpr uint32_t kBinkVideoOn = 0xfc;
constexpr uint32_t kBinkActiveTracks = 0x114;
constexpr uint32_t kBinkSoundTracks = 0x118;
constexpr uint32_t kBinkTrackMap = 0x11c;
constexpr uint32_t kBinkSoundTrackSize = 0x180;
constexpr uint32_t kBinkSoundReady = 0x158;
constexpr uint32_t kBinkSoundLock = 0x15c;
constexpr uint32_t kBinkSoundUnlock = 0x160;
constexpr uint32_t kBinkSoundVolume = 0x164;
constexpr uint32_t kBinkSoundPause = 0x16c;
constexpr uint32_t kBinkSoundOnOff = 0x170;
constexpr uint32_t kBinkSoundClose = 0x174;
constexpr uint32_t kBinkSoundMixBins = 0x178;
constexpr uint32_t kBinkFrameBuffersPtr = 0xbc;
constexpr uint32_t kBinkIoSize = 0x144;
constexpr uint32_t kBinkIoReadHeader = 0x00;
constexpr uint32_t kBinkIoClose = 0x14;
constexpr uint32_t kBinkIoHandle = 0x1c;
constexpr int kIoBufferSize = 32 * 1024;
constexpr int kAvioBufferSize = 32 * 1024;

struct BinkState {
    uint32_t handle = 0;
    uint32_t io = 0;
    uint32_t ioBuffer = 0;
    uint32_t frameBuffers = 0;
    uint32_t videoStream = 0;
    uint32_t soundBlocks = 0;
    uint32_t soundTrackMap = 0;
    uint32_t totalFrames = 0;
    uint32_t headerFrames = 0;
    uint32_t openFlags = 0;
    uint32_t lastDecodedFrame = 0;
    int64_t fileSize = -1;
    int64_t ioPosition = 0;
    int width = 0;
    int height = 0;
    bool hasAlpha = false;
    bool paused = false;
    bool draining = false;
    bool flushSent = false;
    bool packetPending = false;
    bool audioDrained = false;
    bool soundClosed = false;
    std::chrono::steady_clock::time_point playbackStart = std::chrono::steady_clock::now();
    std::chrono::steady_clock::time_point pauseStart{};
    std::mutex mutex;
    std::mutex ioMutex;
    AVFormatContext* format = nullptr;
    AVIOContext* avio = nullptr;
    AVCodecContext* codec = nullptr;
    AVFrame* frame = nullptr;
    AVFrame* converted = nullptr;
    AVPacket* packet = nullptr;
    SwsContext* sws = nullptr;

    struct AudioTrack {
        int streamIndex = -1;
        uint32_t sound = 0;
        uint32_t lockAddress = 0;
        uint32_t lockSize = 0;
        uint64_t decodedBytes = 0;
        uint64_t submittedBytes = 0;
        uint32_t lockCalls = 0;
        int sampleRate = 0;
        int channels = 0;
        bool flushSent = false;
        bool loggedError = false;
        size_t pcmOffset = 0;
        std::vector<uint8_t> pcm;
        AVCodecContext* codec = nullptr;
        AVFrame* frame = nullptr;
        SwrContext* resampler = nullptr;

        ~AudioTrack() {
            if (resampler) swr_free(&resampler);
            if (frame) av_frame_free(&frame);
            if (codec) avcodec_free_context(&codec);
            if (lockAddress) HeapFree(lockAddress);
            if (lockSize) HeapFree(lockSize);
        }
    };
    std::vector<std::unique_ptr<AudioTrack>> audioTracks;

    ~BinkState() {
        if (sws) sws_freeContext(sws);
        if (converted) av_frame_free(&converted);
        if (frame) av_frame_free(&frame);
        if (packet) av_packet_free(&packet);
        if (codec) avcodec_free_context(&codec);
        if (format) avformat_close_input(&format);
        if (avio) avio_context_free(&avio);
        if (soundBlocks) HeapFree(soundBlocks);
        if (soundTrackMap) HeapFree(soundTrackMap);
        if (ioBuffer) HeapFree(ioBuffer);
        if (io) HeapFree(io);
        if (handle) HeapFree(handle);
    }

    void closeGuestIo() {
        if (!io) return;
        const uint32_t closeFn = R32(io + kBinkIoClose);
        if (closeFn) {
            try {
                GuestCall(closeFn, {io});
            } catch (...) {
                Log("bink: exception while closing the game's movie file");
            }
        }
        HeapFree(io);
        io = 0;
    }

    void closeAudioTracks() {
        if (soundClosed) return;
        soundClosed = true;
        for (auto& track : audioTracks) {
            if (!track->sound) continue;
            Log("bink: audio stream %d submitted %llu/%llu PCM bytes in %u buffers",
                track->streamIndex, static_cast<unsigned long long>(track->submittedBytes),
                static_cast<unsigned long long>(track->decodedBytes), track->lockCalls);
            const uint32_t closeFn = R32(track->sound + kBinkSoundClose);
            if (closeFn) {
                try {
                    GuestCall(closeFn, {track->sound});
                } catch (...) {
                    Log("bink: exception while closing the game's movie audio track");
                }
            }
            track->sound = 0;
        }
    }
};

std::mutex g_binkMutex;
std::unordered_map<uint32_t, std::shared_ptr<BinkState>> g_binks;
std::unordered_map<uint32_t, uint32_t> g_openTracks;
uint32_t g_ioOpen = 0;
uint32_t g_soundOpen = 0;
std::vector<uint32_t> g_selectedTracks;

std::shared_ptr<BinkState> FindBink(uint32_t handle) {
    std::lock_guard<std::mutex> lock(g_binkMutex);
    auto it = g_binks.find(handle);
    return it == g_binks.end() ? nullptr : it->second;
}

std::shared_ptr<BinkState> RemoveBink(uint32_t handle) {
    std::lock_guard<std::mutex> lock(g_binkMutex);
    auto it = g_binks.find(handle);
    if (it == g_binks.end()) return nullptr;
    auto state = std::move(it->second);
    g_binks.erase(it);
    return state;
}

std::string FfmpegError(int error) {
    char message[AV_ERROR_MAX_STRING_SIZE] = {};
    av_strerror(error, message, sizeof(message));
    return message;
}

bool OpenAudioTrack(BinkState* state, int streamIndex, uint32_t sound, const char* name,
                    uint32_t soundOpenFn, BinkState::AudioTrack* track) {
    AVStream* stream = state->format->streams[streamIndex];
    const AVCodec* decoder = avcodec_find_decoder(stream->codecpar->codec_id);
    if (!decoder) {
        Log("bink: no decoder for audio %s in %s", avcodec_get_name(stream->codecpar->codec_id), name);
        return false;
    }

    track->streamIndex = streamIndex;
    track->sound = sound;
    track->codec = avcodec_alloc_context3(decoder);
    if (!track->codec) return false;
    int ret = avcodec_parameters_to_context(track->codec, stream->codecpar);
    if (ret < 0 || (ret = avcodec_open2(track->codec, decoder, nullptr)) < 0) {
        Log("bink: cannot initialize audio %s for %s: %s", decoder->name, name, FfmpegError(ret).c_str());
        return false;
    }

    track->sampleRate = track->codec->sample_rate;
    int inputChannels = track->codec->ch_layout.nb_channels;
    if (track->sampleRate <= 0 || inputChannels <= 0) {
        Log("bink: invalid audio format in %s (%d Hz, %d channels)", name, track->sampleRate, inputChannels);
        return false;
    }
    track->channels = std::min(inputChannels, 2);
    AVChannelLayout outputLayout{};
    av_channel_layout_default(&outputLayout, track->channels);
    ret = swr_alloc_set_opts2(&track->resampler, &outputLayout, AV_SAMPLE_FMT_S16, track->sampleRate,
                              &track->codec->ch_layout, track->codec->sample_fmt, track->sampleRate,
                              0, nullptr);
    av_channel_layout_uninit(&outputLayout);
    if (ret < 0 || !track->resampler || (ret = swr_init(track->resampler)) < 0) {
        Log("bink: cannot initialize the audio converter for %s: %s", name, FfmpegError(ret).c_str());
        return false;
    }
    track->frame = av_frame_alloc();
    track->lockAddress = HeapAlloc(4);
    track->lockSize = HeapAlloc(4);
    if (!track->frame || !track->lockAddress || !track->lockSize) return false;
    W32(track->lockAddress, 0);
    W32(track->lockSize, 0);

    uint32_t opened = 0;
    try {
        opened = GuestCall(soundOpenFn, {sound, uint32_t(track->sampleRate), 16,
                                         uint32_t(track->channels), state->openFlags, state->handle});
    } catch (...) {
        Log("bink: exception while opening the game's movie audio track");
    }
    if (!opened) {
        const uint32_t closeFn = R32(sound + kBinkSoundClose);
        if (closeFn) {
            try { GuestCall(closeFn, {sound}); } catch (...) {}
        }
        track->sound = 0;
        return false;
    }
    const uint32_t onOffFn = R32(sound + kBinkSoundOnOff);
    if (onOffFn) {
        try { GuestCall(onOffFn, {sound, 1}); } catch (...) {}
    }
    return true;
}

void OpenAudioTracks(BinkState* state, const char* name) {
    std::vector<int> audioStreams;
    for (unsigned i = 0; i < state->format->nb_streams; ++i) {
        if (state->format->streams[i]->codecpar->codec_type == AVMEDIA_TYPE_AUDIO)
            audioStreams.push_back(int(i));
    }
    W32(state->handle + kBinkNumTracks, uint32_t(audioStreams.size()));
    if (audioStreams.empty()) return;

    uint32_t soundOpenFn;
    std::vector<uint32_t> requested;
    {
        std::lock_guard<std::mutex> lock(g_binkMutex);
        soundOpenFn = g_soundOpen;
        requested = g_selectedTracks;
    }
    if (requested.empty()) requested.push_back(0);
    if (requested.size() > 32) requested.resize(32);
    if (!soundOpenFn) {
        Log("bink: %zu audio stream(s) found, but the game did not register a sound callback", audioStreams.size());
        return;
    }

    state->soundBlocks = HeapAlloc(uint32_t(requested.size()) * kBinkSoundTrackSize);
    state->soundTrackMap = HeapAlloc(uint32_t(requested.size()) * 4);
    if (!state->soundBlocks || !state->soundTrackMap) {
        Log("bink: unable to allocate movie audio track state");
        if (state->soundBlocks) { HeapFree(state->soundBlocks); state->soundBlocks = 0; }
        if (state->soundTrackMap) { HeapFree(state->soundTrackMap); state->soundTrackMap = 0; }
        return;
    }
    std::memset(Ptr<void>(state->soundBlocks), 0, requested.size() * kBinkSoundTrackSize);
    std::memset(Ptr<void>(state->soundTrackMap), 0, requested.size() * 4);
    W32(state->handle + kBinkSoundTracks, state->soundBlocks);
    W32(state->handle + kBinkTrackMap, state->soundTrackMap);

    for (uint32_t trackId : requested) {
        if (trackId >= audioStreams.size()) {
            Log("bink: selected audio track %u is absent from %s", trackId, name);
            continue;
        }
        const uint32_t sound = state->soundBlocks + uint32_t(state->audioTracks.size()) * kBinkSoundTrackSize;
        auto track = std::make_unique<BinkState::AudioTrack>();
        if (!OpenAudioTrack(state, audioStreams[trackId], sound, name, soundOpenFn, track.get())) {
            Log("bink: could not open audio track %u in %s", trackId, name);
            continue;
        }
        W32(state->soundTrackMap + uint32_t(state->audioTracks.size()) * 4, trackId);
        state->audioTracks.push_back(std::move(track));
    }
    W32(state->handle + kBinkActiveTracks, uint32_t(state->audioTracks.size()));
    W32(state->handle + kBinkSoundOn, state->audioTracks.empty() ? 0 : 1);
    if (state->audioTracks.empty()) {
        HeapFree(state->soundBlocks);
        HeapFree(state->soundTrackMap);
        state->soundBlocks = state->soundTrackMap = 0;
        W32(state->handle + kBinkSoundTracks, 0);
        W32(state->handle + kBinkTrackMap, 0);
        return;
    }
    Log("bink: opened %zu audio track(s) for %s", state->audioTracks.size(), name);
}

void SubmitAudio(BinkState::AudioTrack* track) {
    if (!track || !track->sound || track->pcmOffset >= track->pcm.size()) return;
    const uint32_t readyFn = R32(track->sound + kBinkSoundReady);
    const uint32_t lockFn = R32(track->sound + kBinkSoundLock);
    const uint32_t unlockFn = R32(track->sound + kBinkSoundUnlock);
    if (!readyFn || !lockFn || !unlockFn) return;

    const uint32_t bytesPerFrame = uint32_t(track->channels * int(sizeof(int16_t)));
    while (track->pcmOffset < track->pcm.size()) {
        uint32_t ready = 0;
        try {
            ready = GuestCall(readyFn, {track->sound});
        } catch (...) {
            Log("bink: exception while checking movie audio buffer readiness");
            return;
        }
        if (!ready) return;

        W32(track->lockAddress, 0);
        W32(track->lockSize, 0);
        uint32_t locked = 0;
        try {
            locked = GuestCall(lockFn, {track->sound, track->lockAddress, track->lockSize});
        } catch (...) {
            Log("bink: exception while locking the game's movie audio buffer");
            return;
        }
        if (!locked) return;

        const uint32_t destination = R32(track->lockAddress);
        const uint32_t capacity = R32(track->lockSize);
        if (!destination || !capacity) {
            try { GuestCall(unlockFn, {track->sound, 0}); } catch (...) {}
            return;
        }
        size_t bytes = std::min<size_t>(capacity, track->pcm.size() - track->pcmOffset);
        bytes -= bytes % bytesPerFrame;
        if (!bytes) {
            try { GuestCall(unlockFn, {track->sound, 0}); } catch (...) {}
            return;
        }
        std::memcpy(Ptr<void>(destination), track->pcm.data() + track->pcmOffset, bytes);
        ++track->lockCalls;
        try {
            GuestCall(unlockFn, {track->sound, uint32_t(bytes)});
        } catch (...) {
            Log("bink: exception while submitting decoded movie audio");
            return;
        }
        track->pcmOffset += bytes;
        track->submittedBytes += bytes;
    }
    track->pcm.clear();
    track->pcmOffset = 0;
}

bool DecodeAudioFrame(BinkState::AudioTrack* track) {
    const int inputRate = track->codec->sample_rate;
    const int64_t delay = swr_get_delay(track->resampler, inputRate);
    const int capacity = int(av_rescale_rnd(delay + track->frame->nb_samples, track->sampleRate, inputRate,
                                            AV_ROUND_UP));
    if (capacity <= 0) return true;
    std::vector<uint8_t> converted(size_t(capacity) * size_t(track->channels) * sizeof(int16_t));
    uint8_t* output[] = {converted.data()};
    const uint8_t** input = const_cast<const uint8_t**>(track->frame->extended_data);
    const int samples = swr_convert(track->resampler, output, capacity, input, track->frame->nb_samples);
    if (samples < 0) {
        Log("bink: audio conversion failed: %s", FfmpegError(samples).c_str());
        return false;
    }
    const size_t bytes = size_t(samples) * size_t(track->channels) * sizeof(int16_t);
    if (bytes) {
        track->decodedBytes += bytes;
        if (track->pcmOffset && track->pcmOffset == track->pcm.size()) {
            track->pcm.clear();
            track->pcmOffset = 0;
        }
        if (track->pcmOffset > 65536 && track->pcmOffset * 2 > track->pcm.size()) {
            track->pcm.erase(track->pcm.begin(), track->pcm.begin() + ptrdiff_t(track->pcmOffset));
            track->pcmOffset = 0;
        }
        if (track->pcm.size() - track->pcmOffset + bytes > 8 * 1024 * 1024) {
            if (!track->loggedError) {
                Log("bink: audio queue limit reached; dropping excess decoded audio");
                track->loggedError = true;
            }
            track->pcm.clear();
            track->pcmOffset = 0;
        }
        track->pcm.insert(track->pcm.end(), converted.begin(), converted.begin() + ptrdiff_t(bytes));
    }
    av_frame_unref(track->frame);
    SubmitAudio(track);
    return true;
}

bool DrainAudio(BinkState::AudioTrack* track) {
    for (;;) {
        int ret = avcodec_receive_frame(track->codec, track->frame);
        if (ret == AVERROR(EAGAIN) || ret == AVERROR_EOF) return true;
        if (ret < 0) {
            Log("bink: audio decode failed: %s", FfmpegError(ret).c_str());
            return false;
        }
        if (!DecodeAudioFrame(track)) return false;
    }
}

void SubmitPendingAudio(BinkState* state) {
    for (auto& track : state->audioTracks) SubmitAudio(track.get());
}

bool ProcessAudioPacket(BinkState::AudioTrack* track, const AVPacket* packet) {
    if (!track || !packet) return true;
    int ret = avcodec_send_packet(track->codec, packet);
    if (ret == AVERROR(EAGAIN)) {
        if (!DrainAudio(track)) return false;
        ret = avcodec_send_packet(track->codec, packet);
    }
    if (ret < 0) {
        Log("bink: audio decoder rejected a packet: %s", FfmpegError(ret).c_str());
        return false;
    }
    return DrainAudio(track);
}

void FlushAudio(BinkState* state) {
    for (auto& track : state->audioTracks) {
        if (track->flushSent) continue;
        int ret = avcodec_send_packet(track->codec, nullptr);
        if (ret < 0 && ret != AVERROR_EOF) {
            Log("bink: could not flush audio decoder: %s", FfmpegError(ret).c_str());
        } else {
            DrainAudio(track.get());
        }
        track->flushSent = true;
    }
    SubmitPendingAudio(state);
}

int ReadAt(BinkState* state, int64_t offset, uint8_t* destination, int size) {
    if (!state || !state->io || !state->ioBuffer || offset < 0 || offset > INT32_MAX || size <= 0)
        return AVERROR(EINVAL);

    const uint32_t readFn = R32(state->io + kBinkIoReadHeader);
    if (!readFn) return AVERROR(EIO);
    const uint32_t request = std::min<uint32_t>(uint32_t(size), kIoBufferSize);
    uint32_t bytes = 0;
    {
        std::lock_guard<std::mutex> lock(state->ioMutex);
        bytes = GuestCall(readFn, {state->io, uint32_t(int32_t(offset)), state->ioBuffer, request});
    }
    if (bytes > request) return AVERROR(EIO);
    if (!bytes) return AVERROR_EOF;
    std::memcpy(destination, Ptr<const uint8_t>(state->ioBuffer), bytes);
    return int(bytes);
}

int ReadPacket(void* opaque, uint8_t* buffer, int bufferSize) {
    auto* state = static_cast<BinkState*>(opaque);
    if (!state || bufferSize <= 0) return AVERROR(EINVAL);
    int64_t offset;
    {
        std::lock_guard<std::mutex> lock(state->ioMutex);
        offset = state->ioPosition;
    }
    int bytes = ReadAt(state, offset, buffer, bufferSize);
    if (bytes > 0) {
        std::lock_guard<std::mutex> lock(state->ioMutex);
        state->ioPosition = offset + bytes;
    }
    return bytes;
}

int64_t Seek(void* opaque, int64_t offset, int whence) {
    auto* state = static_cast<BinkState*>(opaque);
    if (!state) return AVERROR(EINVAL);
    if (whence & AVSEEK_SIZE) return state->fileSize >= 0 ? state->fileSize : AVERROR(ENOSYS);

    whence &= ~AVSEEK_FORCE;
    std::lock_guard<std::mutex> lock(state->ioMutex);
    int64_t position = -1;
    switch (whence) {
        case SEEK_SET: position = offset; break;
        case SEEK_CUR: position = state->ioPosition + offset; break;
        case SEEK_END:
            if (state->fileSize >= 0) position = state->fileSize + offset;
            break;
        default: return AVERROR(EINVAL);
    }
    if (position < 0 || (state->fileSize >= 0 && position > state->fileSize))
        return AVERROR(EINVAL);
    state->ioPosition = position;
    return position;
}

bool OpenFfmpeg(BinkState* state, const char* name) {
    uint8_t header[12] = {};
    if (ReadAt(state, 0, header, sizeof(header)) >= int(sizeof(header))) {
        const uint32_t declaredSize = R32(state->ioBuffer + 4);
        if (declaredSize) state->fileSize = int64_t(declaredSize) + 8;
        state->headerFrames = R32(state->ioBuffer + 8);
    }

    uint8_t* ioBuffer = static_cast<uint8_t*>(av_malloc(kAvioBufferSize));
    if (!ioBuffer) {
        Log("bink: FFmpeg could not allocate an input buffer");
        return false;
    }
    state->avio = avio_alloc_context(ioBuffer, kAvioBufferSize, 0, state, ReadPacket, nullptr, Seek);
    if (!state->avio) {
        av_free(ioBuffer);
        Log("bink: FFmpeg could not create custom input");
        return false;
    }

    state->format = avformat_alloc_context();
    if (!state->format) {
        Log("bink: FFmpeg could not allocate a demuxer");
        return false;
    }
    state->format->pb = state->avio;
    state->format->flags |= AVFMT_FLAG_CUSTOM_IO;

    const AVInputFormat* bink = av_find_input_format("bink");
    if (!bink) {
        Log("bink: this FFmpeg build has no Bink demuxer");
        return false;
    }
    int ret = avformat_open_input(&state->format, nullptr, bink, nullptr);
    if (ret < 0) {
        Log("bink: cannot open %s: %s", name, FfmpegError(ret).c_str());
        return false;
    }
    ret = avformat_find_stream_info(state->format, nullptr);
    if (ret < 0) {
        Log("bink: cannot read stream info for %s: %s", name, FfmpegError(ret).c_str());
        return false;
    }

    int videoIndex = av_find_best_stream(state->format, AVMEDIA_TYPE_VIDEO, -1, -1, nullptr, 0);
    if (videoIndex < 0) {
        Log("bink: no video stream in %s", name);
        return false;
    }
    AVStream* stream = state->format->streams[videoIndex];
    const AVCodec* decoder = avcodec_find_decoder(stream->codecpar->codec_id);
    if (!decoder) {
        Log("bink: no decoder for %s in %s", avcodec_get_name(stream->codecpar->codec_id), name);
        return false;
    }

    state->codec = avcodec_alloc_context3(decoder);
    if (!state->codec) {
        Log("bink: FFmpeg could not allocate a video decoder");
        return false;
    }
    ret = avcodec_parameters_to_context(state->codec, stream->codecpar);
    if (ret < 0 || (ret = avcodec_open2(state->codec, decoder, nullptr)) < 0) {
        Log("bink: cannot initialize %s for %s: %s", decoder->name, name, FfmpegError(ret).c_str());
        return false;
    }

    state->videoStream = uint32_t(videoIndex);
    state->width = state->codec->width;
    state->height = state->codec->height;
    const int64_t reportedFrames = stream->nb_frames > 0 ? stream->nb_frames : state->headerFrames;
    state->totalFrames = uint32_t(std::max<int64_t>(reportedFrames, 1));
    const AVPixFmtDescriptor* pixel = av_pix_fmt_desc_get(state->codec->pix_fmt);
    state->hasAlpha = pixel && (pixel->flags & AV_PIX_FMT_FLAG_ALPHA);
    state->frame = av_frame_alloc();
    state->packet = av_packet_alloc();
    if (!state->frame || !state->packet || state->width <= 0 || state->height <= 0) {
        Log("bink: invalid video dimensions or FFmpeg allocation failure for %s", name);
        return false;
    }

    AVRational rate = stream->avg_frame_rate.num ? stream->avg_frame_rate : stream->r_frame_rate;
    const uint32_t frameRate = rate.num > 0 ? uint32_t(rate.num) : 30;
    const uint32_t frameRateDiv = rate.den > 0 ? uint32_t(rate.den) : 1;
    W32(state->handle + kBinkWidth, uint32_t(state->width));
    W32(state->handle + kBinkHeight, uint32_t(state->height));
    W32(state->handle + kBinkFrames, state->totalFrames);
    W32(state->handle + kBinkFrameNum, 1);
    W32(state->handle + kBinkLastFrameNum, 0);
    W32(state->handle + kBinkFrameRate, frameRate);
    W32(state->handle + kBinkFrameRateDiv, frameRateDiv);
    W32(state->handle + kBinkOpenFlags, state->openFlags);
    W32(state->handle + kBinkSize, state->fileSize > 0 ? uint32_t(state->fileSize) : 0);
    W32(state->handle + kBinkNumTracks, 0);
    W32(state->handle + kBinkPaused, 0);
    W32(state->handle + kBinkSoundOn, 0);
    W32(state->handle + kBinkVideoOn, 1);
    if (state->io) W32(state->io + kBinkIoHandle, state->handle);

    OpenAudioTracks(state, name);
    Log("bink: opened %s (%dx%d, %u frames, %s, %zu audio tracks)",
        name, state->width, state->height, state->totalFrames, decoder->name, state->audioTracks.size());
    return true;
}

bool DecodeNext(BinkState* state) {
    for (;;) {
        int ret = avcodec_receive_frame(state->codec, state->frame);
        if (ret == 0) return true;
        if (ret == AVERROR_EOF) return false;
        if (ret != AVERROR(EAGAIN)) {
            Log("bink: video decode failed: %s", FfmpegError(ret).c_str());
            return false;
        }

        if (state->packetPending) {
            ret = avcodec_send_packet(state->codec, state->packet);
            if (ret == AVERROR(EAGAIN)) {
                Log("bink: decoder returned EAGAIN for send and receive without consuming a packet");
                return false;
            }
            av_packet_unref(state->packet);
            state->packetPending = false;
            if (ret < 0) {
                Log("bink: decoder rejected a video packet: %s", FfmpegError(ret).c_str());
                return false;
            }
            continue;
        }

        if (state->draining) {
            if (state->flushSent) return false;
            ret = avcodec_send_packet(state->codec, nullptr);
            if (ret < 0 && ret != AVERROR_EOF) {
                Log("bink: could not flush the video decoder: %s", FfmpegError(ret).c_str());
                return false;
            }
            state->flushSent = true;
            continue;
        }

        ret = av_read_frame(state->format, state->packet);
        if (ret < 0) {
            if (ret == AVERROR_EOF) {
                if (!state->audioDrained) {
                    FlushAudio(state);
                    state->audioDrained = true;
                }
                state->draining = true;
                continue;
            }
            Log("bink: packet read failed: %s", FfmpegError(ret).c_str());
            return false;
        }
        if (state->packet->stream_index == int(state->videoStream)) {
            state->packetPending = true;
        } else {
            for (auto& track : state->audioTracks) {
                if (track->streamIndex == state->packet->stream_index) {
                    ProcessAudioPacket(track.get(), state->packet);
                    break;
                }
            }
            av_packet_unref(state->packet);
            SubmitPendingAudio(state);
        }
    }
}

bool CopyPlane(uint32_t guestBuffer, uint32_t guestPitch, const uint8_t* source, int sourcePitch,
               uint32_t width, uint32_t height) {
    if (!guestBuffer || !source || sourcePitch == 0 || !width || !height) return false;
    const uint32_t pitch = guestPitch ? guestPitch : width;
    if (pitch < width) return false;
    uint8_t* destination = Ptr<uint8_t>(guestBuffer);
    if (!destination) return false;
    for (uint32_t y = 0; y < height; ++y) {
        uint8_t* row = destination + size_t(y) * pitch;
        std::memset(row, 0, pitch);
        std::memcpy(row, source + ptrdiff_t(y) * sourcePitch, width);
    }
    return true;
}

bool CopyVideoFrame(BinkState* state, BinkFrameBuffers* buffers) {
    const AVPixFmtDescriptor* desc = av_pix_fmt_desc_get(AVPixelFormat(state->frame->format));
    if (!desc) return false;
    const bool alpha = (desc->flags & AV_PIX_FMT_FLAG_ALPHA) != 0;
    const AVPixelFormat targetFormat = alpha ? AV_PIX_FMT_YUVA420P : AV_PIX_FMT_YUV420P;
    AVFrame* frame = state->frame;
    if (frame->format != targetFormat) {
        if (!state->converted) state->converted = av_frame_alloc();
        if (!state->converted) return false;
        av_frame_unref(state->converted);
        state->converted->format = targetFormat;
        state->converted->width = frame->width;
        state->converted->height = frame->height;
        int ret = av_frame_get_buffer(state->converted, 32);
        if (ret < 0) return false;
        state->sws = sws_getCachedContext(state->sws, frame->width, frame->height,
            AVPixelFormat(frame->format), frame->width, frame->height, targetFormat,
            SWS_FAST_BILINEAR, nullptr, nullptr, nullptr);
        if (!state->sws) return false;
        ret = sws_scale(state->sws, frame->data, frame->linesize, 0, frame->height,
            state->converted->data, state->converted->linesize);
        if (ret != frame->height) return false;
        frame = state->converted;
    }

    if (!buffers || buffers->totalFrames <= 0 || buffers->totalFrames > 2) return false;
    const uint32_t slot = buffers->frameNum % uint32_t(buffers->totalFrames);
    BinkFramePlaneSet& out = buffers->frames[slot];
    const uint32_t width = uint32_t(frame->width);
    const uint32_t height = uint32_t(frame->height);
    const uint32_t chromaWidth = (width + 1) / 2;
    const uint32_t chromaHeight = (height + 1) / 2;

    if (!CopyPlane(out.y.buffer, out.y.pitch, frame->data[0], frame->linesize[0], width, height)
        || !CopyPlane(out.cb.buffer, out.cb.pitch, frame->data[1], frame->linesize[1], chromaWidth, chromaHeight)
        || !CopyPlane(out.cr.buffer, out.cr.pitch, frame->data[2], frame->linesize[2], chromaWidth, chromaHeight))
        return false;

    if (out.alpha.buffer) {
        if (frame->data[3]) {
            if (!CopyPlane(out.alpha.buffer, out.alpha.pitch, frame->data[3], frame->linesize[3], width, height))
                return false;
        } else {
            uint8_t* alphaPlane = Ptr<uint8_t>(out.alpha.buffer);
            const uint32_t pitch = out.alpha.pitch ? out.alpha.pitch : width;
            if (pitch < width) return false;
            for (uint32_t y = 0; y < height; ++y)
                std::memset(alphaPlane + size_t(y) * pitch, 0xff, width);
        }
    }
    return true;
}

B(BinkSetMemory) { Return(c, 0, 2); }
B(BinkSetIO) {
    std::lock_guard<std::mutex> lock(g_binkMutex);
    g_ioOpen = Arg(c, 0);
    Return(c, 0, 1);
}
B(BinkSetSoundSystem) {
    const uint32_t callback = Arg(c, 0);
    const uint32_t userData = Arg(c, 1);
    uint32_t soundOpen = 0;
    if (callback) {
        try {
            soundOpen = GuestCall(callback, {userData});
        } catch (...) {
            Log("bink: the game's sound-system callback failed");
        }
    }
    {
        std::lock_guard<std::mutex> lock(g_binkMutex);
        g_soundOpen = soundOpen;
    }
    Log("bink: game sound callback %s", soundOpen ? "registered" : "unavailable");
    Return(c, soundOpen ? 1 : 0, 2);
}
B(BinkSetSoundTrack) {
    const uint32_t count = std::min<uint32_t>(Arg(c, 0), 32);
    const uint32_t tracks = Arg(c, 1);
    std::vector<uint32_t> selected;
    if (tracks) {
        for (uint32_t i = 0; i < count; ++i) selected.push_back(R32(tracks + i * 4));
    }
    {
        std::lock_guard<std::mutex> lock(g_binkMutex);
        g_selectedTracks = std::move(selected);
    }
    Return(c, 0, 2);
}
B(BinkOpen) {
    const uint32_t filename = Arg(c, 0);
    const uint32_t flags = Arg(c, 1);
    const char* name = filename ? Str(filename) : "";
    if (startup_logo::ShouldSkip(name, SettingInt("skip_intro_logos", 0) == 1)) {
        Log("bink: startup logo skipped by launcher setting: %s", name);
        Return(c, 0, 2);
        return;
    }
    auto state = std::make_shared<BinkState>();
    state->openFlags = flags;
    state->handle = HeapAlloc(kBinkHandleSize);
    state->io = HeapAlloc(kBinkIoSize);
    state->ioBuffer = HeapAlloc(kIoBufferSize);
    if (!state->handle || !state->io || !state->ioBuffer) {
        Log("bink: unable to allocate a movie handle for %s", name);
        Return(c, 0, 2);
        return;
    }
    std::memset(Ptr<void>(state->handle), 0, kBinkHandleSize);
    std::memset(Ptr<void>(state->io), 0, kBinkIoSize);
    std::memset(Ptr<void>(state->ioBuffer), 0, kIoBufferSize);

    uint32_t openFn;
    {
        std::lock_guard<std::mutex> lock(g_binkMutex);
        openFn = g_ioOpen;
    }
    if (!openFn) {
        Log("bink: BinkOpen(%s) -> the game did not install its RCF file callback", name);
        Return(c, 0, 2);
        return;
    }

    uint32_t ioOpened = 0;
    try {
        ioOpened = GuestCall(openFn, {state->io, filename, flags});
    } catch (...) {
        Log("bink: the game's RCF file callback crashed for %s", name);
    }
    if (!ioOpened || !OpenFfmpeg(state.get(), name)) {
        state->closeAudioTracks();
        state->closeGuestIo();
        Log("bink: movie skipped: %s", name);
        Return(c, 0, 2);
        return;
    }
    state->playbackStart = std::chrono::steady_clock::now();

    const uint32_t handle = state->handle;
    {
        std::lock_guard<std::mutex> lock(g_binkMutex);
        g_binks.emplace(handle, state);
    }
    Return(c, handle, 2);
}
B(BinkClose) {
    const uint32_t handle = Arg(c, 0);
    auto state = RemoveBink(handle);
    if (state) {
        std::lock_guard<std::mutex> lock(state->mutex);
        state->closeAudioTracks();
        state->closeGuestIo();
    }
    Return(c, 0, 1);
}
B(BinkWait) {
    const uint32_t handle = Arg(c, 0);
    auto state = FindBink(handle);
    if (!state) {
        Return(c, 1, 1);
        return;
    }

    std::lock_guard<std::mutex> lock(state->mutex);
    const uint32_t frameNum = R32(handle + kBinkFrameNum);
    const uint32_t frameRate = R32(handle + kBinkFrameRate);
    const uint32_t frameRateDiv = R32(handle + kBinkFrameRateDiv);
    if (state->paused) {
        Return(c, 1, 1);
        return;
    }
    if (frameNum <= 1 || !frameRate || !frameRateDiv) {
        Return(c, 0, 1);
        return;
    }

    const int64_t frameOffsetNs = int64_t(frameNum - 1) * 1000000000ll * frameRateDiv / frameRate;
    const auto due = state->playbackStart + std::chrono::nanoseconds(frameOffsetNs);
    Return(c, std::chrono::steady_clock::now() < due ? 1 : 0, 1);
}
B(BinkDoFrame) {
    const uint32_t handle = Arg(c, 0);
    auto state = FindBink(handle);
    if (!state) {
        Return(c, 1, 1);
        return;
    }
    std::lock_guard<std::mutex> lock(state->mutex);
    SubmitPendingAudio(state.get());
    const uint32_t frameNum = R32(handle + kBinkFrameNum);
    if (!state->paused && frameNum != state->lastDecodedFrame) {
        if (!DecodeNext(state.get())) {
            W32(handle + kBinkLastFrameNum, frameNum);
            Return(c, 1, 1);
            return;
        }
        BinkFrameBuffers* buffers = state->frameBuffers ? Ptr<BinkFrameBuffers>(state->frameBuffers) : nullptr;
        if (!CopyVideoFrame(state.get(), buffers)) {
            Log("bink: could not copy decoded frame %u for handle %08x", frameNum, handle);
            Return(c, 1, 1);
            return;
        }
        state->lastDecodedFrame = frameNum;
        W32(handle + kBinkLastFrameNum, frameNum);
    }
    SubmitPendingAudio(state.get());
    Return(c, 0, 1);
}
B(BinkNextFrame) {
    const uint32_t handle = Arg(c, 0);
    auto state = FindBink(handle);
    if (state) {
        std::lock_guard<std::mutex> lock(state->mutex);
        uint32_t frameNum = R32(handle + kBinkFrameNum);
        if (frameNum < state->totalFrames) ++frameNum;
        W32(handle + kBinkFrameNum, frameNum);
        if (state->frameBuffers) {
            BinkFrameBuffers* buffers = Ptr<BinkFrameBuffers>(state->frameBuffers);
            if (buffers->totalFrames > 0 && buffers->totalFrames <= 2)
                buffers->frameNum = (buffers->frameNum + 1) % uint32_t(buffers->totalFrames);
        }
    }
    Return(c, 0, 1);
}
B(BinkPause) {
    const uint32_t handle = Arg(c, 0);
    auto state = FindBink(handle);
    if (state) {
        std::lock_guard<std::mutex> lock(state->mutex);
        const bool paused = Arg(c, 1) != 0;
        const auto now = std::chrono::steady_clock::now();
        if (paused && !state->paused) {
            state->pauseStart = now;
        } else if (!paused && state->paused) {
            state->playbackStart += now - state->pauseStart;
        }
        state->paused = paused;
        W32(handle + kBinkPaused, state->paused ? 1 : 0);
        for (auto& track : state->audioTracks) {
            const uint32_t pauseFn = R32(track->sound + kBinkSoundPause);
            if (pauseFn) {
                try { GuestCall(pauseFn, {track->sound, paused ? 1u : 0u}); }
                catch (...) { Log("bink: exception while changing movie audio pause state"); }
            }
        }
    }
    Return(c, 0, 2);
}
B(BinkGetFrameBuffersInfo) {
    const uint32_t handle = Arg(c, 0);
    const uint32_t destination = Arg(c, 1);
    auto state = FindBink(handle);
    if (state && destination) {
        std::lock_guard<std::mutex> lock(state->mutex);
        auto* info = Ptr<BinkFrameBuffers>(destination);
        std::memset(info, 0, sizeof(*info));
        info->totalFrames = 2;
        info->yaWidth = uint32_t(state->width);
        info->yaHeight = uint32_t(state->height);
        info->chromaWidth = (info->yaWidth + 1) / 2;
        info->chromaHeight = (info->yaHeight + 1) / 2;
        for (auto& frames : info->frames) {
            frames.y.allocate = 1;
            frames.cr.allocate = 1;
            frames.cb.allocate = 1;
            frames.alpha.allocate = state->hasAlpha ? 1 : 0;
        }
        W32(handle + kBinkFrameBuffersPtr, destination);
    }
    Return(c, 0, 2);
}
B(BinkRegisterFrameBuffers) {
    const uint32_t handle = Arg(c, 0);
    auto state = FindBink(handle);
    if (state) {
        std::lock_guard<std::mutex> lock(state->mutex);
        state->frameBuffers = Arg(c, 1);
        W32(handle + kBinkFrameBuffersPtr, state->frameBuffers);
    }
    Return(c, 0, 2);
}
B(BinkSetVolume) {
    const uint32_t handle = Arg(c, 0);
    const uint32_t trackId = Arg(c, 1);
    const uint32_t volume = Arg(c, 2);
    auto state = FindBink(handle);
    if (state) {
        std::lock_guard<std::mutex> lock(state->mutex);
        for (size_t i = 0; i < state->audioTracks.size(); ++i) {
            if (i != trackId && R32(state->soundTrackMap + uint32_t(i) * 4) != trackId) continue;
            const uint32_t volumeFn = R32(state->audioTracks[i]->sound + kBinkSoundVolume);
            if (volumeFn) {
                try { GuestCall(volumeFn, {state->audioTracks[i]->sound, volume}); }
                catch (...) { Log("bink: exception while setting movie audio volume"); }
            }
            break;
        }
    }
    Return(c, 0, 3);
}
B(BinkSetSoundOnOff) {
    const uint32_t handle = Arg(c, 0);
    const uint32_t enabled = Arg(c, 1) ? 1 : 0;
    auto state = FindBink(handle);
    if (state) {
        std::lock_guard<std::mutex> lock(state->mutex);
        W32(handle + kBinkSoundOn, enabled);
        for (auto& track : state->audioTracks) {
            const uint32_t onOffFn = R32(track->sound + kBinkSoundOnOff);
            if (onOffFn) {
                try { GuestCall(onOffFn, {track->sound, enabled}); }
                catch (...) { Log("bink: exception while toggling movie audio"); }
            }
        }
    }
    Return(c, 0, 2);
}
B(BinkSetMixBins) {
    const uint32_t handle = Arg(c, 0);
    const uint32_t trackId = Arg(c, 1);
    const uint32_t bins = Arg(c, 2);
    const uint32_t count = Arg(c, 3);
    auto state = FindBink(handle);
    if (state) {
        std::lock_guard<std::mutex> lock(state->mutex);
        for (size_t i = 0; i < state->audioTracks.size(); ++i) {
            if (i != trackId && R32(state->soundTrackMap + uint32_t(i) * 4) != trackId) continue;
            const uint32_t mixBinsFn = R32(state->audioTracks[i]->sound + kBinkSoundMixBins);
            if (mixBinsFn) {
                try { GuestCall(mixBinsFn, {state->audioTracks[i]->sound, bins, count}); }
                catch (...) { Log("bink: exception while setting movie audio mix bins"); }
            }
            break;
        }
    }
    Return(c, 0, 4);
}
B(BinkOpenTrack) {
    const uint32_t handle = Arg(c, 0);
    const uint32_t trackId = Arg(c, 1);
    auto state = FindBink(handle);
    if (!state) { Return(c, 0, 2); return; }
    std::lock_guard<std::mutex> lock(state->mutex);
    uint32_t streamIndex = 0;
    for (unsigned i = 0; i < state->format->nb_streams; ++i) {
        AVStream* stream = state->format->streams[i];
        if (stream->codecpar->codec_type != AVMEDIA_TYPE_AUDIO) continue;
        if (streamIndex++ != trackId) continue;
        const uint32_t token = HeapAlloc(0x1c);
        if (token) {
            std::memset(Ptr<void>(token), 0, 0x1c);
            W32(token, trackId);
            W32(token + 4, 16);
            W32(token + 8, std::min(stream->codecpar->ch_layout.nb_channels, 2));
            W32(token + 0xc, stream->codecpar->sample_rate);
            W32(token + 0x10, handle);
            std::lock_guard<std::mutex> globalLock(g_binkMutex);
            g_openTracks[token] = handle;
        }
        Return(c, token, 2);
        return;
    }
    Return(c, 0, 2);
}
B(BinkCloseTrack) {
    const uint32_t token = Arg(c, 0);
    bool owned = false;
    {
        std::lock_guard<std::mutex> lock(g_binkMutex);
        owned = g_openTracks.erase(token) != 0;
    }
    if (owned) HeapFree(token);
    Return(c, 0, 1);
}
#endif

B(RADTimerRead) {
    auto ms = std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now() - g_start);
    Return(c, uint32_t(ms.count()), 0);
}

#undef B

#define E(name, args) {"binkw32.dll", "_" #name "@" #args, b_##name}
const ImportDef kBink[] = {
    E(BinkSetMemory, 8), E(BinkSetIO, 4), E(BinkSetSoundSystem, 8), E(BinkSetSoundTrack, 8), E(BinkOpen, 8),
    E(BinkClose, 4), E(BinkWait, 4), E(BinkDoFrame, 4), E(BinkNextFrame, 4), E(BinkPause, 8),
    E(BinkGetFrameBuffersInfo, 8), E(BinkRegisterFrameBuffers, 8), E(BinkSetVolume, 12), E(BinkSetMixBins, 16),
    E(BinkOpenTrack, 8), E(BinkCloseTrack, 4), E(BinkSetSoundOnOff, 8), E(RADTimerRead, 0),
};
#undef E
ImportRegistrar g_bink(kBink);

}  // namespace

}  // namespace native
