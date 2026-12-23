#include "trigram_engine.hpp"
#include "dawg_engine.hpp"
#include <algorithm>
#include <cctype>
#include <cstring>

namespace {

bool equalsIgnoreCase(const char* a, const char* b) {
    if (!a || !b) return false;
    size_t i = 0;
    while (true) {
        char ca = static_cast<char>(std::tolower(static_cast<unsigned char>(a[i])));
        char cb = static_cast<char>(std::tolower(static_cast<unsigned char>(b[i])));
        if (ca != cb) return false;
        if (ca == '\0') return true;
        i++;
    }
}

} // namespace

void TrigramEngine::clear() {
    header = nullptr;
    ctxKeys = nullptr;
    buckets = nullptr;
    edges = nullptr;
    totalCtxEntries = 0;
    totalTrigrams = 0;
}

bool TrigramEngine::setTrigramData(const uint8_t* data, size_t size) {
    if (!data || size < sizeof(TrigramHeaderV1)) {
        clear();
        return false;
    }

    const TrigramHeaderV1* hdr = reinterpret_cast<const TrigramHeaderV1*>(data);
    if (std::memcmp(hdr->magic, "OPENT9T1", 8) != 0 || hdr->version != TRIGRAM_FORMAT_VERSION) {
        clear();
        return false;
    }

    size_t keyBytes = static_cast<size_t>(hdr->ctx_entry_count) * sizeof(TrigramCtxKeyV1);
    size_t bucketBytes = static_cast<size_t>(hdr->ctx_entry_count) * sizeof(TrigramBucketV1);
    size_t edgeBytes = static_cast<size_t>(hdr->trigram_count) * sizeof(TrigramEdgeV1);
    size_t expectedSize = sizeof(TrigramHeaderV1) + keyBytes + bucketBytes + edgeBytes;

    if (size < expectedSize) {
        clear();
        return false;
    }

    size_t offset = sizeof(TrigramHeaderV1);
    ctxKeys = reinterpret_cast<const TrigramCtxKeyV1*>(data + offset);
    offset += keyBytes;
    buckets = reinterpret_cast<const TrigramBucketV1*>(data + offset);
    offset += bucketBytes;
    edges = reinterpret_cast<const TrigramEdgeV1*>(data + offset);

    header = hdr;
    totalCtxEntries = hdr->ctx_entry_count;
    totalTrigrams = hdr->trigram_count;
    return true;
}

uint32_t TrigramEngine::resolveContextBucket(
    const char* prev2Word,
    const char* prev1Word,
    const LexiconWordV2* lexWords,
    size_t lexWordCount,
    const char* lexStrings,
    size_t lexStringBytes
) const {
    if (!header || !prev2Word || prev2Word[0] == '\0' || !prev1Word || prev1Word[0] == '\0' ||
        totalCtxEntries == 0 || !lexWords || !lexStrings) {
        return INVALID_BUCKET;
    }

    uint64_t targetHash = fnv1aHash64PairLower(prev2Word, prev1Word);
    const TrigramCtxKeyV1* begin = ctxKeys;
    const TrigramCtxKeyV1* end = ctxKeys + totalCtxEntries;

    const TrigramCtxKeyV1* it = std::lower_bound(begin, end, targetHash,
        [](const TrigramCtxKeyV1& entry, uint64_t h) {
            return entry.hash < h;
        });

    while (it < end && it->hash == targetHash) {
        uint32_t w2 = it->prev2_word_id;
        uint32_t w1 = it->prev1_word_id;
        if (w2 < lexWordCount && w1 < lexWordCount &&
            lexWords[w2].str_offset < lexStringBytes &&
            lexWords[w1].str_offset < lexStringBytes) {
            const char* cand2 = lexStrings + lexWords[w2].str_offset;
            const char* cand1 = lexStrings + lexWords[w1].str_offset;
            if (equalsIgnoreCase(cand2, prev2Word) && equalsIgnoreCase(cand1, prev1Word)) {
                return (it->bucket_idx < totalCtxEntries) ? it->bucket_idx : INVALID_BUCKET;
            }
        }
        it++;
    }
    return INVALID_BUCKET;
}

float TrigramEngine::getTrigramBoost(uint32_t bucketIdx, uint32_t nextWordId) const {
    if (!header || bucketIdx >= totalCtxEntries) {
        return 0.0f;
    }

    const TrigramBucketV1& bucket = buckets[bucketIdx];
    if (bucket.sorted_count == 0 || bucket.sorted_offset + bucket.sorted_count > totalTrigrams) {
        return 0.0f;
    }

    const TrigramEdgeV1* begin = edges + bucket.sorted_offset;
    const TrigramEdgeV1* end = begin + bucket.sorted_count;
    const TrigramEdgeV1* it = std::lower_bound(begin, end, nextWordId,
        [](const TrigramEdgeV1& e, uint32_t targetId) {
            return e.next_word_id < targetId;
        });

    if (it < end && it->next_word_id == nextWordId) {
        return static_cast<float>(it->quantized_log_prob) / TRIGRAM_PROB_SCALE;
    }
    return 0.0f;
}

int TrigramEngine::getTopNextWordIds(
    uint32_t bucketIdx,
    uint32_t* outWordIds,
    float* outBoosts,
    int maxCount
) const {
    if (!header || bucketIdx >= totalCtxEntries || !outWordIds || !outBoosts || maxCount <= 0) {
        return 0;
    }

    const TrigramBucketV1& bucket = buckets[bucketIdx];
    if (bucket.top_count == 0 || bucket.top_offset + bucket.top_count > totalTrigrams) {
        return 0;
    }

    int count = std::min<int>(bucket.top_count, maxCount);
    for (int i = 0; i < count; ++i) {
        const TrigramEdgeV1& e = edges[bucket.top_offset + i];
        outWordIds[i] = e.next_word_id;
        outBoosts[i] = static_cast<float>(e.quantized_log_prob) / TRIGRAM_PROB_SCALE;
    }
    return count;
}
