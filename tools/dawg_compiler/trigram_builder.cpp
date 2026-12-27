#include <algorithm>
#include <cctype>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <fstream>
#include <iostream>
#include <map>
#include <sstream>
#include <string>
#include <unordered_map>
#include <vector>
#include "../../app/src/main/cpp/include/dawg_engine.hpp"
#include "../../app/src/main/cpp/include/trigram_engine.hpp"

namespace {

std::string trim(const std::string& s) {
    size_t start = 0;
    while (start < s.size() && std::isspace(static_cast<unsigned char>(s[start]))) start++;
    size_t end = s.size();
    while (end > start && std::isspace(static_cast<unsigned char>(s[end - 1]))) end--;
    return s.substr(start, end - start);
}

std::string toLowerString(const std::string& s) {
    std::string out = s;
    for (char& c : out) c = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
    return out;
}

std::string stripPunct(const std::string& s) {
    std::string out;
    out.reserve(s.size());
    for (char c : s) {
        char lc = static_cast<char>(std::tolower(static_cast<unsigned char>(c)));
        if (lc == '\'' || lc == '-') continue;
        out.push_back(lc);
    }
    return out;
}

struct LexiconLookup {
    std::vector<uint8_t> buffer;
    std::unordered_map<std::string, uint32_t> exactLowerToId;
    std::unordered_map<std::string, uint32_t> canonicalToId;
    std::vector<std::string> idToWord;

    bool load(const std::string& dawgPath) {
        std::ifstream in(dawgPath, std::ios::binary);
        if (!in.is_open()) {
            std::cerr << "Failed to open lexicon: " << dawgPath << "\n";
            return false;
        }
        in.seekg(0, std::ios::end);
        size_t sz = static_cast<size_t>(in.tellg());
        in.seekg(0, std::ios::beg);
        buffer.resize(sz);
        in.read(reinterpret_cast<char*>(buffer.data()), static_cast<std::streamsize>(sz));
        if (!in || sz < sizeof(DawgHeaderV2)) return false;

        const auto* hdr = reinterpret_cast<const DawgHeaderV2*>(buffer.data());
        if (std::memcmp(hdr->magic, "OPENT9D2", 8) != 0 || hdr->version != 2) {
            std::cerr << "Expected OPENT9D2 lexicon: " << dawgPath << "\n";
            return false;
        }

        size_t offset = sizeof(DawgHeaderV2)
            + static_cast<size_t>(hdr->node_count) * sizeof(DigitNodeV2)
            + static_cast<size_t>(hdr->edge_count) * sizeof(DigitEdgeV2);
        const auto* words = reinterpret_cast<const LexiconWordV2*>(buffer.data() + offset);
        offset += static_cast<size_t>(hdr->word_count) * sizeof(LexiconWordV2)
                + static_cast<size_t>(hdr->bucket_count) * sizeof(uint32_t);
        const char* strPool = reinterpret_cast<const char*>(buffer.data() + offset);

        idToWord.resize(hdr->word_count);
        for (uint32_t wid = 0; wid < hdr->word_count; ++wid) {
            std::string w(strPool + words[wid].str_offset);
            idToWord[wid] = w;
            std::string low = toLowerString(w);
            if (exactLowerToId.find(low) == exactLowerToId.end()) {
                exactLowerToId[low] = wid;
            }
            std::string canon = stripPunct(w);
            if (canonicalToId.find(canon) == canonicalToId.end()) {
                canonicalToId[canon] = wid;
            }
        }
        return true;
    }

    uint32_t findWordId(const std::string& word) const {
        std::string low = toLowerString(word);
        auto it = exactLowerToId.find(low);
        if (it != exactLowerToId.end()) return it->second;
        std::string canon = stripPunct(word);
        auto it2 = canonicalToId.find(canon);
        if (it2 != canonicalToId.end()) return it2->second;
        return UINT32_MAX;
    }
};

} // namespace

int main(int argc, char** argv) {
    if (argc < 4) {
        std::cerr << "Usage: trigram_builder [--smooth-k K] [--virtual-vocab V] [--max-per-ctx M] <lexicon_v2.dawg> <output.bin> <trigrams_1.tsv> [trigrams_2.tsv ...]\n";
        return 1;
    }

    double smoothK = 120.0;
    double virtualVocab = 10.0;
    size_t maxPerCtx = 0;
    int argIdx = 1;
    while (argIdx < argc && argv[argIdx][0] == '-' && argv[argIdx][1] == '-') {
        std::string flag = argv[argIdx];
        if (flag == "--smooth-k" && argIdx + 1 < argc) {
            try {
                smoothK = std::stod(argv[++argIdx]);
            } catch (...) {
                std::cerr << "Invalid --smooth-k value: " << argv[argIdx] << "\n";
                return 1;
            }
            if (!std::isfinite(smoothK) || smoothK <= 0.0) {
                std::cerr << "--smooth-k must be a finite number > 0\n";
                return 1;
            }
        } else if (flag == "--virtual-vocab" && argIdx + 1 < argc) {
            try {
                virtualVocab = std::stod(argv[++argIdx]);
            } catch (...) {
                std::cerr << "Invalid --virtual-vocab value: " << argv[argIdx] << "\n";
                return 1;
            }
            if (!std::isfinite(virtualVocab) || virtualVocab <= 0.0) {
                std::cerr << "--virtual-vocab must be a finite number > 0\n";
                return 1;
            }
        } else if (flag == "--max-per-ctx" && argIdx + 1 < argc) {
            std::string raw = argv[++argIdx];
            if (raw.empty() || raw[0] == '-') {
                std::cerr << "--max-per-ctx must be a non-negative integer\n";
                return 1;
            }
            try {
                maxPerCtx = static_cast<size_t>(std::stoul(raw));
            } catch (...) {
                std::cerr << "Invalid --max-per-ctx value: " << raw << "\n";
                return 1;
            }
        } else {
            break;
        }
        argIdx++;
    }
    if (argIdx + 3 > argc) {
        std::cerr << "Usage: trigram_builder [--smooth-k K] [--virtual-vocab V] [--max-per-ctx M] <lexicon_v2.dawg> <output.bin> <trigrams_1.tsv> [trigrams_2.tsv ...]\n";
        return 1;
    }

    LexiconLookup lex;
    if (!lex.load(argv[argIdx])) {
        return 1;
    }

    std::string outputPath = argv[argIdx + 1];
    std::map<std::pair<uint32_t, uint32_t>, std::unordered_map<uint32_t, double>> trigrams;
    size_t skippedOov = 0;
    size_t skippedInvalid = 0;
    size_t loadedTriples = 0;

    for (int i = argIdx + 2; i < argc; ++i) {
        std::ifstream in(argv[i]);
        if (!in.is_open()) {
            std::cerr << "Warning: Could not open " << argv[i] << "\n";
            continue;
        }
        std::string line;
        while (std::getline(in, line)) {
            std::string t = trim(line);
            if (t.empty() || t[0] == '#') continue;

            std::stringstream ss(t);
            std::string w2, w1, nextWord, weightStr;
            std::getline(ss, w2, '\t');
            std::getline(ss, w1, '\t');
            std::getline(ss, nextWord, '\t');
            std::getline(ss, weightStr, '\t');

            w2 = trim(w2);
            w1 = trim(w1);
            nextWord = trim(nextWord);
            if (w2.empty() || w1.empty() || nextWord.empty()) {
                skippedInvalid++;
                continue;
            }
            double weight = 100.0;
            if (!weightStr.empty()) {
                try {
                    weight = std::stod(trim(weightStr));
                } catch (...) {
                    std::cerr << "Warning: Skipping malformed trigram weight '" << weightStr << "'\n";
                    skippedInvalid++;
                    continue;
                }
                if (!std::isfinite(weight) || weight < 0.0) {
                    std::cerr << "Warning: Skipping invalid trigram weight (" << weight << ")\n";
                    skippedInvalid++;
                    continue;
                }
            }

            uint32_t id2 = lex.findWordId(w2);
            uint32_t id1 = lex.findWordId(w1);
            uint32_t idNext = lex.findWordId(nextWord);
            if (id2 == UINT32_MAX || id1 == UINT32_MAX || idNext == UINT32_MAX) {
                skippedOov++;
                continue;
            }
            auto& inner = trigrams[{id2, id1}];
            inner[idNext] = std::max(inner[idNext], weight);
            loadedTriples++;
        }
    }

    std::vector<TrigramCtxKeyV1> ctxKeys;
    std::vector<TrigramBucketV1> buckets;
    std::vector<TrigramEdgeV1> allEdges;
    ctxKeys.reserve(trigrams.size());
    buckets.reserve(trigrams.size());

    constexpr size_t MAX_TOP_K = 16;
    const double SMOOTH_K = smoothK;
    const double VIRTUAL_VOCAB = virtualVocab;
    constexpr double LOG10_P_FLOOR = -2.20;
    constexpr double BOOST_SCALE = 0.80;
    constexpr double MIN_BOOST = 0.10;
    constexpr double MAX_BOOST = 1.85;

    for (const auto& kv : trigrams) {
        const auto& ctx = kv.first;
        const auto& nextMap = kv.second;
        if (nextMap.empty()) continue;

        double totalWeight = 0.0;
        for (const auto& nk : nextMap) totalWeight += nk.second;
        double denom = totalWeight + SMOOTH_K * (static_cast<double>(nextMap.size()) + VIRTUAL_VOCAB);

        struct ScoredEdge { uint32_t nextId; uint8_t qProb; double weight; };
        std::vector<ScoredEdge> list;
        list.reserve(nextMap.size());

        for (const auto& nk : nextMap) {
            double pCond = (nk.second + SMOOTH_K) / denom;
            double boost = BOOST_SCALE * (std::log10(pCond) - LOG10_P_FLOOR);
            if (boost < MIN_BOOST) boost = MIN_BOOST;
            if (boost > MAX_BOOST) boost = MAX_BOOST;
            int q = static_cast<int>(std::llround(boost * TRIGRAM_PROB_SCALE));
            if (q < 8) q = 8;
            if (q > 255) q = 255;
            list.push_back({nk.first, static_cast<uint8_t>(q), nk.second});
        }

        std::sort(list.begin(), list.end(), [](const ScoredEdge& a, const ScoredEdge& b) {
            if (a.qProb != b.qProb) return a.qProb > b.qProb;
            if (a.weight != b.weight) return a.weight > b.weight;
            return a.nextId < b.nextId;
        });

        if (maxPerCtx > 0 && list.size() > maxPerCtx) {
            list.resize(maxPerCtx);
        }

        uint32_t bucketIdx = static_cast<uint32_t>(buckets.size());
        TrigramBucketV1 bucket{};
        bucket.top_offset = static_cast<uint32_t>(allEdges.size());
        bucket.top_count = static_cast<uint16_t>(std::min(list.size(), MAX_TOP_K));
        for (uint16_t i = 0; i < bucket.top_count; ++i) {
            allEdges.push_back(TrigramEdgeV1{list[i].nextId, list[i].qProb, 0, 0});
        }

        std::sort(list.begin(), list.end(), [](const ScoredEdge& a, const ScoredEdge& b) {
            return a.nextId < b.nextId;
        });
        bucket.sorted_offset = static_cast<uint32_t>(allEdges.size());
        bucket.sorted_count = static_cast<uint16_t>(std::min<size_t>(list.size(), 65535));
        for (uint16_t i = 0; i < bucket.sorted_count; ++i) {
            allEdges.push_back(TrigramEdgeV1{list[i].nextId, list[i].qProb, 0, 0});
        }

        buckets.push_back(bucket);
        TrigramCtxKeyV1 ck{};
        ck.hash = fnv1aHash64PairLower(lex.idToWord[ctx.first].c_str(), lex.idToWord[ctx.second].c_str());
        ck.prev2_word_id = ctx.first;
        ck.prev1_word_id = ctx.second;
        ck.bucket_idx = bucketIdx;
        ctxKeys.push_back(ck);
    }

    std::sort(ctxKeys.begin(), ctxKeys.end(), [](const TrigramCtxKeyV1& a, const TrigramCtxKeyV1& b) {
        if (a.hash != b.hash) return a.hash < b.hash;
        if (a.prev2_word_id != b.prev2_word_id) return a.prev2_word_id < b.prev2_word_id;
        return a.prev1_word_id < b.prev1_word_id;
    });

    TrigramHeaderV1 hdr{};
    std::memcpy(hdr.magic, "OPENT9T1", 8);
    hdr.version = TRIGRAM_FORMAT_VERSION;
    hdr.ctx_entry_count = static_cast<uint32_t>(buckets.size());
    hdr.trigram_count = static_cast<uint32_t>(allEdges.size());
    hdr.flags = 0;

    std::ofstream out(outputPath, std::ios::binary | std::ios::trunc);
    if (!out.is_open()) {
        std::cerr << "Failed to open output: " << outputPath << "\n";
        return 1;
    }
    out.write(reinterpret_cast<const char*>(&hdr), sizeof(hdr));
    out.write(reinterpret_cast<const char*>(ctxKeys.data()), ctxKeys.size() * sizeof(TrigramCtxKeyV1));
    out.write(reinterpret_cast<const char*>(buckets.data()), buckets.size() * sizeof(TrigramBucketV1));
    out.write(reinterpret_cast<const char*>(allEdges.data()), allEdges.size() * sizeof(TrigramEdgeV1));
    out.close();

    size_t totalBytes = sizeof(hdr)
        + ctxKeys.size() * sizeof(TrigramCtxKeyV1)
        + buckets.size() * sizeof(TrigramBucketV1)
        + allEdges.size() * sizeof(TrigramEdgeV1);

    std::cout << "Generated OPENT9T1 v" << TRIGRAM_FORMAT_VERSION << " " << outputPath << "\n"
              << "  Loaded triples:  " << loadedTriples << " (skipped OOV: " << skippedOov
              << ", invalid: " << skippedInvalid << ")\n"
              << "  Context entries: " << buckets.size() << "\n"
              << "  Edge entries:    " << allEdges.size() << "\n"
              << "  Total size:      " << totalBytes << " bytes (" << (totalBytes / 1024.0) << " KB)\n";
    return 0;
}
