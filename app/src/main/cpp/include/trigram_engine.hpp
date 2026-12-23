#pragma once
#include <cctype>
#include <cstddef>
#include <cstdint>

struct TrigramHeaderV1 {
    char magic[8];              // "OPENT9T1"
    uint32_t version;           // TRIGRAM_FORMAT_VERSION (1)
    uint32_t ctx_entry_count;   // Number of indexed (prev2, prev1) context entries
    uint32_t trigram_count;     // Total TrigramEdgeV1 entries
    uint32_t flags;             // Reserved (0)
    uint32_t reserved[2];       // Pad to 32 bytes
};

struct TrigramCtxKeyV1 {
    uint64_t hash;              // FNV-1a 64-bit hash of lowercase "prev2\x1fprev1"
    uint32_t prev2_word_id;     // word_id in paired OPENT9D2 lexicon
    uint32_t prev1_word_id;     // word_id in paired OPENT9D2 lexicon
    uint32_t bucket_idx;        // Index into TrigramBucketV1[]
    uint32_t reserved;          // Pad to 24 bytes
};

struct TrigramBucketV1 {
    uint32_t top_offset;        // Offset in TrigramEdgeV1[] (top-K sorted by prob DESC)
    uint32_t sorted_offset;     // Offset in TrigramEdgeV1[] (all sorted by next_word_id ASC)
    uint16_t top_count;         // Up to 16 entries for O(1) idle NWP
    uint16_t sorted_count;      // Total trigrams for this (prev2, prev1) context
    uint32_t reserved;          // Pad to 16 bytes
};

struct TrigramEdgeV1 {
    uint32_t next_word_id;      // word_id in paired OPENT9D2 lexicon
    uint8_t quantized_log_prob; // Scaled [0..255] -> [0.0 .. 1.992] log10 boost
    uint8_t flags;
    uint16_t reserved;
};

static_assert(sizeof(TrigramHeaderV1) == 32, "TrigramHeaderV1 must be 32 bytes");
static_assert(sizeof(TrigramCtxKeyV1) == 24, "TrigramCtxKeyV1 must be 24 bytes");
static_assert(sizeof(TrigramBucketV1) == 16, "TrigramBucketV1 must be 16 bytes");
static_assert(sizeof(TrigramEdgeV1) == 8, "TrigramEdgeV1 must be 8 bytes");

constexpr uint32_t TRIGRAM_FORMAT_VERSION = 1;
constexpr float TRIGRAM_PROB_SCALE = 128.0f;

inline uint64_t fnv1aHash64PairLower(const char* prev2, const char* prev1) {
    if (!prev2 || !prev1) return 0;
    uint64_t hash = 14695981039346656037ULL;
    for (size_t i = 0; prev2[i] != '\0'; ++i) {
        unsigned char c = static_cast<unsigned char>(std::tolower(static_cast<unsigned char>(prev2[i])));
        hash ^= static_cast<uint64_t>(c);
        hash *= 1099511628211ULL;
    }
    hash ^= static_cast<uint64_t>(0x1FU);
    hash *= 1099511628211ULL;
    for (size_t i = 0; prev1[i] != '\0'; ++i) {
        unsigned char c = static_cast<unsigned char>(std::tolower(static_cast<unsigned char>(prev1[i])));
        hash ^= static_cast<uint64_t>(c);
        hash *= 1099511628211ULL;
    }
    return hash;
}

struct LexiconWordV2;

class TrigramEngine {
public:
    static constexpr uint32_t INVALID_BUCKET = UINT32_MAX;

    TrigramEngine() = default;

    bool setTrigramData(const uint8_t* data, size_t size);
    void clear();
    bool isLoaded() const { return header != nullptr; }

    uint32_t resolveContextBucket(
        const char* prev2Word,
        const char* prev1Word,
        const LexiconWordV2* lexWords,
        size_t lexWordCount,
        const char* lexStrings,
        size_t lexStringBytes
    ) const;

    float getTrigramBoost(uint32_t bucketIdx, uint32_t nextWordId) const;

    int getTopNextWordIds(
        uint32_t bucketIdx,
        uint32_t* outWordIds,
        float* outBoosts,
        int maxCount
    ) const;

private:
    const TrigramHeaderV1* header = nullptr;
    const TrigramCtxKeyV1* ctxKeys = nullptr;
    const TrigramBucketV1* buckets = nullptr;
    const TrigramEdgeV1* edges = nullptr;

    size_t totalCtxEntries = 0;
    size_t totalTrigrams = 0;
};
