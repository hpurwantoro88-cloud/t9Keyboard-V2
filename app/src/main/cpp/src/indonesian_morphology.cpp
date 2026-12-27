#include "indonesian_morphology.hpp"
#include "dawg_engine.hpp"
#include "dynamic_store.hpp"
#include <algorithm>
#include <cctype>
#include <cmath>
#include <cstring>

namespace {

inline int charToT9(char c) {
    c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    if (c >= 'a' && c <= 'c') return 2;
    if (c >= 'd' && c <= 'f') return 3;
    if (c >= 'g' && c <= 'i') return 4;
    if (c >= 'j' && c <= 'l') return 5;
    if (c >= 'm' && c <= 'o') return 6;
    if (c >= 'p' && c <= 's') return 7;
    if (c >= 't' && c <= 'v') return 8;
    if (c >= 'w' && c <= 'z') return 9;
    return 0;
}

inline bool isVowel(char c) {
    c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    return c == 'a' || c == 'e' || c == 'i' || c == 'o' || c == 'u';
}

inline bool isParticleStemForPun(const char* root) {
    static const char* const kPunStems[] = {
        "walau", "meski", "mau", "atau", "ada", "bagaimana", "kalau",
        "kendati", "biar", "sungguh", "sekali", "apa", "siapa", "kapan",
        "mana", "dimana", "kemana", "darimana", "betapa", "seberapa", "berapa",
        "andai", "manakala"
    };
    for (const char* s : kPunStems) {
        if (std::strcmp(root, s) == 0) return true;
    }
    return false;
}

enum PrefixKind : uint8_t {
    PFX_NONE = 0,
    PFX_ME_FAMILY,
    PFX_PE_FAMILY,
    PFX_DI,
    PFX_KE,
    PFX_SE,
    PFX_BER,
    PFX_TER,
    PFX_PER,
    PFX_MEMPER,
    PFX_DIPER,
    PFX_COLLOQ
};

enum RootRule : uint8_t {
    RR_ANY = 0,
    RR_VOWEL_GHQX,
    RR_DROP_K,
    RR_DROP_T,
    RR_DROP_S,
    RR_DROP_P,
    RR_DROP_C,
    RR_CDJZ,
    RR_BFV,
    RR_LMNRWY,
    RR_SHORT_MONO,
    RR_VOWEL_GH,
    RR_TD_CJ
};

struct PrefixSpec {
    const char* text;
    uint8_t textLen;
    int digits[6];
    uint8_t digitLen;
    char prependChar; // '\0' if no consonant drop assimilation
    uint8_t prependDigit;
    PrefixKind kind;
    RootRule rule;
    bool isSlang;
    uint8_t minRootLen;
    uint8_t maxRootLen; // 0 = unlimited
};

constexpr PrefixSpec kPrefixes[] = {
    {"",       0, {},               0, '\0', 0, PFX_NONE,      RR_ANY,          false, 3, 0},
    {"di",     2, {3, 4},           2, '\0', 0, PFX_DI,        RR_ANY,          false, 3, 0},
    {"ke",     2, {5, 3},           2, '\0', 0, PFX_KE,        RR_ANY,          false, 3, 0},
    {"se",     2, {7, 3},           2, '\0', 0, PFX_SE,        RR_ANY,          false, 3, 0},
    {"ber",    3, {2, 3, 7},        3, '\0', 0, PFX_BER,       RR_ANY,          false, 3, 0},
    {"ter",    3, {8, 3, 7},        3, '\0', 0, PFX_TER,       RR_ANY,          false, 3, 0},
    {"per",    3, {7, 3, 7},        3, '\0', 0, PFX_PER,       RR_ANY,          false, 3, 0},
    {"memper", 6, {6, 3, 6, 7, 3, 7}, 6, '\0', 0, PFX_MEMPER,  RR_ANY,          false, 3, 0},
    {"diper",  5, {3, 4, 7, 3, 7},  5, '\0', 0, PFX_DIPER,     RR_ANY,          false, 3, 0},

    // meN- family (formal + K/T/S/P morphophonemic assimilation)
    {"meng",   4, {6, 3, 6, 4},     4, '\0', 0, PFX_ME_FAMILY, RR_VOWEL_GHQX,   false, 3, 0},
    {"meng",   4, {6, 3, 6, 4},     4, 'k',  5, PFX_ME_FAMILY, RR_DROP_K,       false, 3, 0},
    {"menge",  5, {6, 3, 6, 4, 3},  5, '\0', 0, PFX_ME_FAMILY, RR_SHORT_MONO,   false, 2, 4},
    {"men",    3, {6, 3, 6},        3, '\0', 0, PFX_ME_FAMILY, RR_CDJZ,         false, 3, 0},
    {"men",    3, {6, 3, 6},        3, 't',  8, PFX_ME_FAMILY, RR_DROP_T,       false, 3, 0},
    {"mem",    3, {6, 3, 6},        3, '\0', 0, PFX_ME_FAMILY, RR_BFV,          false, 3, 0},
    {"mem",    3, {6, 3, 6},        3, 'p',  7, PFX_ME_FAMILY, RR_DROP_P,       false, 3, 0},
    {"meny",   4, {6, 3, 6, 9},     4, 's',  7, PFX_ME_FAMILY, RR_DROP_S,       false, 3, 0},
    {"me",     2, {6, 3},           2, '\0', 0, PFX_ME_FAMILY, RR_LMNRWY,       false, 3, 0},

    // peN- family (formal + K/T/S/P assimilation)
    {"peng",   4, {7, 3, 6, 4},     4, '\0', 0, PFX_PE_FAMILY, RR_VOWEL_GHQX,   false, 3, 0},
    {"peng",   4, {7, 3, 6, 4},     4, 'k',  5, PFX_PE_FAMILY, RR_DROP_K,       false, 3, 0},
    {"penge",  5, {7, 3, 6, 4, 3},  5, '\0', 0, PFX_PE_FAMILY, RR_SHORT_MONO,   false, 2, 4},
    {"pen",    3, {7, 3, 6},        3, '\0', 0, PFX_PE_FAMILY, RR_CDJZ,         false, 3, 0},
    {"pen",    3, {7, 3, 6},        3, 't',  8, PFX_PE_FAMILY, RR_DROP_T,       false, 3, 0},
    {"pem",    3, {7, 3, 6},        3, '\0', 0, PFX_PE_FAMILY, RR_BFV,          false, 3, 0},
    {"pem",    3, {7, 3, 6},        3, 'p',  7, PFX_PE_FAMILY, RR_DROP_P,       false, 3, 0},
    {"peny",   4, {7, 3, 6, 9},     4, 's',  7, PFX_PE_FAMILY, RR_DROP_S,       false, 3, 0},
    {"pe",     2, {7, 3},           2, '\0', 0, PFX_PE_FAMILY, RR_LMNRWY,       false, 3, 0},

    // Colloquial Indonesian chat nasal prefixes (only active when slangEnabled == true)
    {"ng",     2, {6, 4},           2, '\0', 0, PFX_COLLOQ,    RR_VOWEL_GH,     true,  3, 0},
    {"ng",     2, {6, 4},           2, 'k',  5, PFX_COLLOQ,    RR_DROP_K,       true,  3, 0},
    {"nge",    3, {6, 4, 3},        3, '\0', 0, PFX_COLLOQ,    RR_ANY,          true,  2, 6},
    {"n",      1, {6},              1, 't',  8, PFX_COLLOQ,    RR_DROP_T,       true,  3, 0},
    {"n",      1, {6},              1, '\0', 0, PFX_COLLOQ,    RR_TD_CJ,        true,  3, 0},
    {"ny",     2, {6, 9},           2, 's',  7, PFX_COLLOQ,    RR_DROP_S,       true,  3, 0},
    {"ny",     2, {6, 9},           2, 'c',  2, PFX_COLLOQ,    RR_DROP_C,       true,  3, 0},
    {"m",      1, {6},              1, 'p',  7, PFX_COLLOQ,    RR_DROP_P,       true,  3, 0},
};

struct SuffixSpec {
    const char* text;
    uint8_t textLen;
    int digits[3];
    uint8_t digitLen;
    bool isSlang;
    bool isPun;
};

constexpr SuffixSpec kSuffix1[] = {
    {"",    0, {},        0, false, false},
    {"kan", 3, {5, 2, 6}, 3, false, false},
    {"an",  2, {2, 6},    2, false, false},
    {"i",   1, {4},       1, false, false},
    {"in",  2, {4, 6},    2, true,  false},
};

constexpr SuffixSpec kSuffix2[] = {
    {"",    0, {},        0, false, false},
    {"nya", 3, {6, 9, 2}, 3, false, false},
    {"ku",  2, {5, 8},    2, false, false},
    {"mu",  2, {6, 8},    2, false, false},
    {"lah", 3, {5, 2, 4}, 3, false, false},
    {"kah", 3, {5, 2, 4}, 3, false, false},
    {"pun", 3, {7, 8, 6}, 3, false, true},
};

inline bool checkRootMatchesRule(const char* root, uint8_t rootLen, RootRule rule) {
    if (rootLen == 0) return false;
    char c0 = static_cast<char>(std::tolower(static_cast<unsigned char>(root[0])));
    char c1 = (rootLen >= 2) ? static_cast<char>(std::tolower(static_cast<unsigned char>(root[1]))) : '\0';
    switch (rule) {
        case RR_ANY: return true;
        case RR_VOWEL_GHQX: return isVowel(c0) || c0 == 'g' || c0 == 'h' || c0 == 'q' || c0 == 'x';
        case RR_VOWEL_GH: return isVowel(c0) || c0 == 'g' || c0 == 'h';
        case RR_DROP_K: return c0 == 'k' && rootLen >= 3 && isVowel(c1);
        case RR_DROP_T: return c0 == 't' && rootLen >= 3 && isVowel(c1);
        case RR_DROP_S: return c0 == 's' && rootLen >= 3 && isVowel(c1);
        case RR_DROP_P: return c0 == 'p' && rootLen >= 3 && isVowel(c1);
        case RR_DROP_C: return c0 == 'c' && rootLen >= 3 && isVowel(c1);
        case RR_CDJZ: return c0 == 'c' || c0 == 'd' || c0 == 'j' || c0 == 'z';
        case RR_BFV: return c0 == 'b' || c0 == 'f' || c0 == 'v';
        case RR_LMNRWY: return c0 == 'l' || c0 == 'm' || c0 == 'n' || c0 == 'r' || c0 == 'w' || c0 == 'y';
        case RR_SHORT_MONO: return rootLen >= 2 && rootLen <= 4;
        case RR_TD_CJ: return c0 == 'd' || c0 == 'j' || c0 == 'c';
    }
    return false;
}

inline bool isAffixCombinationValid(const PrefixSpec& p, const SuffixSpec& s1, const SuffixSpec& s2, const char* root) {
    if (p.kind == PFX_NONE && s1.digitLen == 0 && s2.digitLen == 0) return false;

    // -pun only attaches to lexicalized particle stems without inner derivational suffix
    if (s2.isPun) {
        if (p.kind != PFX_NONE || s1.digitLen != 0) return false;
        return isParticleStemForPun(root);
    }

    // Standard Indonesian rejects bare -an on active/passive verb prefixes (meN-, di-, ter-, memper-, diper-)
    if (std::strcmp(s1.text, "an") == 0) {
        if (p.kind == PFX_ME_FAMILY || p.kind == PFX_DI || p.kind == PFX_TER ||
            p.kind == PFX_MEMPER || p.kind == PFX_DIPER || p.kind == PFX_COLLOQ) {
            return false;
        }
    }

    // Colloquial -in does not stack onto formal meN-/peN-/di-/ter-/ber-/ke-/se-/per-
    if (s1.isSlang && p.kind != PFX_NONE && p.kind != PFX_COLLOQ) {
        return false;
    }

    // Avoid odd double-clitic suffix combinations on peN-/per-/ke- nouns with -kan/-i
    if ((p.kind == PFX_PE_FAMILY || p.kind == PFX_PER || p.kind == PFX_KE) &&
        (std::strcmp(s1.text, "kan") == 0 || std::strcmp(s1.text, "i") == 0)) {
        return false;
    }

    // se- typically takes -nya (sebaiknya, seharusnya), bare root, or -an; avoid se-...-kan/-i unless real word
    if (p.kind == PFX_SE && (std::strcmp(s1.text, "kan") == 0 || std::strcmp(s1.text, "i") == 0)) {
        return false;
    }

    // -lah / -kah rarely follow -an directly, nor noun/comparative prefixes peN-/per-/se-
    if (std::strcmp(s2.text, "lah") == 0 || std::strcmp(s2.text, "kah") == 0) {
        if (std::strcmp(s1.text, "an") == 0 ||
            p.kind == PFX_PE_FAMILY || p.kind == PFX_PER || p.kind == PFX_SE) {
            return false;
        }
    }

    return true;
}

inline bool matchPrefixDigits(const int* digits, int strokeLen, const PrefixSpec& p) {
    if (p.digitLen > strokeLen) return false;
    for (uint8_t i = 0; i < p.digitLen; ++i) {
        if (digits[i] != p.digits[i]) return false;
    }
    return true;
}

inline bool matchSuffixDigits(const int* digits, int endPos, const SuffixSpec& s) {
    if (s.digitLen > endPos) return false;
    int start = endPos - static_cast<int>(s.digitLen);
    for (uint8_t i = 0; i < s.digitLen; ++i) {
        if (digits[start + i] != s.digits[i]) return false;
    }
    return true;
}

inline uint32_t approxRawFreqLocal(uint16_t quantizedLogFreq) {
    double lf = static_cast<double>(quantizedLogFreq) / static_cast<double>(LOG_FREQ_SCALE);
    double approx = std::pow(10.0, lf) - 1.0;
    if (approx < 0.0) return 0;
    if (approx > 4294967295.0) return UINT32_MAX;
    return static_cast<uint32_t>(std::llround(approx));
}

void addOrUpdateMorph(MorphCandidate* outCands, int& outCount, int maxCands,
                      const char* word, uint8_t len, float score, uint32_t freq, uint8_t isSlang) {
    for (int i = 0; i < outCount; ++i) {
        if (std::strcmp(outCands[i].word, word) == 0) {
            if (score > outCands[i].score) {
                outCands[i].score = score;
                outCands[i].frequency = std::max(outCands[i].frequency, freq);
            }
            return;
        }
    }
    if (outCount < maxCands) {
        MorphCandidate& mc = outCands[outCount++];
        std::memcpy(mc.word, word, len + 1);
        mc.length = len;
        mc.score = score;
        mc.frequency = freq;
        mc.is_slang = isSlang;
    } else {
        int worstIdx = 0;
        for (int i = 1; i < outCount; ++i) {
            if (outCands[i].score < outCands[worstIdx].score) worstIdx = i;
        }
        if (score > outCands[worstIdx].score) {
            MorphCandidate& mc = outCands[worstIdx];
            std::memcpy(mc.word, word, len + 1);
            mc.length = len;
            mc.score = score;
            mc.frequency = freq;
            mc.is_slang = isSlang;
        }
    }
}

uint32_t traverseExactDigits(
    const int* seq, int seqLen,
    const DigitNodeV2* nodes, size_t totalNodes,
    const DigitEdgeV2* edges, size_t totalEdges,
    uint32_t rootNodeIndex
) {
    uint32_t curNode = rootNodeIndex;
    for (int i = 0; i < seqLen; ++i) {
        if (curNode >= totalNodes) return UINT32_MAX;
        uint32_t eIdx = nodes[curNode].first_child_edge;
        bool found = false;
        while (eIdx > 0 && eIdx < totalEdges) {
            const DigitEdgeV2& e = edges[eIdx];
            if (e.digit == seq[i]) {
                curNode = e.target_node;
                found = true;
                break;
            }
            if (!e.has_next_sibling) break;
            eIdx++;
        }
        if (!found) return UINT32_MAX;
    }
    return curNode < totalNodes ? curNode : UINT32_MAX;
}

} // namespace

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
) {
    if (!digits || !outCands || maxCands <= 0 || strokeLen < 4 || strokeLen > static_cast<int>(MAX_WORD_CHARS) - 2) {
        return 0;
    }
    if (!nodes || !edges || !words || !bucketWords || !stringPool) {
        return 0;
    }

    int outCount = 0;
    int rootSeq[MAX_WORD_CHARS];

    for (const auto& pfx : kPrefixes) {
        if (pfx.isSlang && !slangEnabled) continue;
        if (!matchPrefixDigits(digits, strokeLen, pfx)) continue;

        int midStart = static_cast<int>(pfx.digitLen);
        for (const auto& sfx2 : kSuffix2) {
            if (!matchSuffixDigits(digits, strokeLen, sfx2)) continue;
            int afterSfx2 = strokeLen - static_cast<int>(sfx2.digitLen);

            for (const auto& sfx1 : kSuffix1) {
                if (sfx1.isSlang && !slangEnabled) continue;
                if (pfx.kind == PFX_NONE && sfx1.digitLen == 0 && sfx2.digitLen == 0) continue;
                if (!matchSuffixDigits(digits, afterSfx2, sfx1)) continue;

                int midEnd = afterSfx2 - static_cast<int>(sfx1.digitLen);
                int tailLen = midEnd - midStart;
                int fullRootLen = tailLen + (pfx.prependChar != '\0' ? 1 : 0);
                if (fullRootLen < static_cast<int>(pfx.minRootLen)) continue;
                if (pfx.maxRootLen > 0 && fullRootLen > static_cast<int>(pfx.maxRootLen)) continue;
                if (fullRootLen >= static_cast<int>(MAX_WORD_CHARS)) continue;

                int rPos = 0;
                if (pfx.prependChar != '\0') {
                    rootSeq[rPos++] = static_cast<int>(pfx.prependDigit);
                }
                for (int i = midStart; i < midEnd; ++i) {
                    rootSeq[rPos++] = digits[i];
                }

                uint32_t rootNode = traverseExactDigits(rootSeq, rPos, nodes, totalNodes, edges, totalEdges, rootNodeIndex);
                if (rootNode == UINT32_MAX) continue;

                int layers = (pfx.kind != PFX_NONE ? 1 : 0) + (sfx1.digitLen > 0 ? 1 : 0) + (sfx2.digitLen > 0 ? 1 : 0);
                bool anySlang = pfx.isSlang || sfx1.isSlang || sfx2.isSlang;
                // Keep synthesized forms cleanly below exact dictionary matches unless none exist
                float penalty = 0.72f + (0.28f * static_cast<float>(layers - 1)) + (anySlang ? 0.18f : 0.0f);

                const DigitNodeV2& tn = nodes[rootNode];
                uint16_t take = static_cast<uint16_t>(std::min<uint32_t>(tn.terminal_count, 6));
                for (uint16_t t = 0; t < take; ++t) {
                    uint32_t bIdx = tn.terminal_offset + t;
                    if (bIdx >= totalBucketWords) break;
                    uint32_t wid = bucketWords[bIdx];
                    if (wid >= totalWords) continue;
                    const LexiconWordV2& lw = words[wid];
                    if (lw.str_offset >= totalStringBytes || lw.length == 0 || lw.length >= MAX_WORD_CHARS) continue;
                    const char* rootWord = stringPool + lw.str_offset;
                    // Skip hyphenated or apostrophe roots for prefix/suffix concatenation
                    bool cleanAlpha = true;
                    for (uint8_t k = 0; k < lw.length; ++k) {
                        char rc = static_cast<char>(std::tolower(static_cast<unsigned char>(rootWord[k])));
                        if (rc < 'a' || rc > 'z') { cleanAlpha = false; break; }
                    }
                    if (!cleanAlpha) continue;
                    if (dynamicStore && dynamicStore->isDeleted(rootWord)) continue;
                    if (!checkRootMatchesRule(rootWord, lw.length, pfx.rule)) continue;
                    if (!isAffixCombinationValid(pfx, sfx1, sfx2, rootWord)) continue;

                    // Guard minimum corpus quality for roots so obscure homographs don't spawn bogus words
                    float rootLog = static_cast<float>(lw.log_freq) / LOG_FREQ_SCALE;
                    if (rootLog < 3.0f) continue;

                    const char* rootPiece = (pfx.prependChar != '\0') ? (rootWord + 1) : rootWord;
                    uint8_t rootPieceLen = (pfx.prependChar != '\0') ? static_cast<uint8_t>(lw.length - 1) : lw.length;
                    size_t totalLen = static_cast<size_t>(pfx.textLen) + rootPieceLen + sfx1.textLen + sfx2.textLen;
                    if (totalLen == 0 || totalLen >= MAX_WORD_CHARS) continue;

                    char synth[MAX_WORD_CHARS];
                    size_t pos = 0;
                    if (pfx.textLen > 0) {
                        std::memcpy(synth + pos, pfx.text, pfx.textLen);
                        pos += pfx.textLen;
                    }
                    std::memcpy(synth + pos, rootPiece, rootPieceLen);
                    pos += rootPieceLen;
                    if (sfx1.textLen > 0) {
                        std::memcpy(synth + pos, sfx1.text, sfx1.textLen);
                        pos += sfx1.textLen;
                    }
                    if (sfx2.textLen > 0) {
                        std::memcpy(synth + pos, sfx2.text, sfx2.textLen);
                        pos += sfx2.textLen;
                    }
                    synth[pos] = '\0';

                    if (dynamicStore && dynamicStore->isDeleted(synth)) continue;

                    // Verify synthesized word digit length matches strokeLen (sanity check)
                    int checkDigits = 0;
                    for (size_t k = 0; k < pos; ++k) {
                        if (charToT9(synth[k]) >= 2) checkDigits++;
                    }
                    if (checkDigits != strokeLen) continue;

                    float score = rootLog - penalty;
                    addOrUpdateMorph(outCands, outCount, maxCands, synth, static_cast<uint8_t>(pos),
                                     score, approxRawFreqLocal(lw.log_freq), anySlang ? 1 : 0);
                }
            }
        }
    }

    if (outCount > 1) {
        std::sort(outCands, outCands + outCount, [](const MorphCandidate& a, const MorphCandidate& b) {
            if (a.score != b.score) return a.score > b.score;
            return a.frequency > b.frequency;
        });
    }
    return outCount;
}
