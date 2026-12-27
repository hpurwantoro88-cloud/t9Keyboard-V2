#pragma once
#include <cstddef>
#include <cstdint>

struct DigitNodeV2;
struct DigitEdgeV2;
struct LexiconWordV2;
class DynamicStore;

struct MorphCandidate {
    char word[48];
    uint8_t length;
    float score;
    uint32_t frequency;
    uint8_t is_slang;
};

/**
 * Generates morphologically valid Indonesian affixed words matching the exact
 * T9 digit sequence by verifying root words directly inside the OPENT9D2 trie
 * (supports K/T/S/P nasal assimilation, confixes, clitic stacks, and optional
 * colloquial ng-/nge-/n-/ny-/m- and -in affixes).
 */
int generateIndonesianMorphCandidates(
    const int* digits,
    int strokeLen,
    bool slangEnabled,
    const DigitNodeV2* nodes,
    size_t totalNodes,
    const DigitEdgeV2* edges,
    size_t totalEdges,
    const LexiconWordV2* words,
    size_t totalWords,
    const uint32_t* bucketWords,
    size_t totalBucketWords,
    const char* stringPool,
    size_t totalStringBytes,
    uint32_t rootNodeIndex,
    const DynamicStore* dynamicStore,
    MorphCandidate* outCands,
    int maxCands
);
