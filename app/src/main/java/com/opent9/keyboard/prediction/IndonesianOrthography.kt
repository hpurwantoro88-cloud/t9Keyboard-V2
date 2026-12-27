package com.opent9.keyboard.prediction

object IndonesianOrthography {

    data class SuffixSpec(
        val suffix: String,
        val digits: List<Int>
    )

    private val productiveSuffixes = listOf(
        SuffixSpec("kannya", listOf(5, 2, 6, 6, 9, 2)),
        SuffixSpec("inya", listOf(4, 6, 9, 2)),
        SuffixSpec("annya", listOf(2, 6, 6, 9, 2)),
        SuffixSpec("nya", listOf(6, 9, 2)),
        SuffixSpec("kan", listOf(5, 2, 6)),
        SuffixSpec("lah", listOf(5, 2, 4)),
        SuffixSpec("kah", listOf(5, 2, 4)),
        SuffixSpec("an", listOf(2, 6)),
        SuffixSpec("in", listOf(4, 6)),
        SuffixSpec("ku", listOf(5, 8)),
        SuffixSpec("mu", listOf(6, 8)),
        SuffixSpec("i", listOf(4)),
        SuffixSpec("pun", listOf(7, 8, 6))
    )

    // Standard KBBI: -pun is written joined only for lexicalized particle stems
    private val lexicalizedPunStems = setOf(
        "walau", "meski", "mau", "atau", "ada", "bagaimana", "kala",
        "kendati", "biar", "sungguh", "sekali", "apa", "siapa", "kapan",
        "mana", "dimana", "kemana", "darimana", "betapa", "seberapa", "berapa"
    )

    fun toCanonical(word: String): String {
        return word.lowercase()
    }

    /**
     * Post-processes candidates for Bahasa Indonesia by synthesizing productive suffix
     * compounding (-nya, -kan, -i, -an, -ku, -mu, clitic stacks, restricted -pun)
     * when typing beyond a known root word. Native C++ handles full OPENT9D2 prefix/confix
     * assimilation (meN-/peN- K/T/S/P, ber-, ter-, di-, ke-, se-, colloquial ng-/nge-).
     */
    fun processCandidates(rawCandidates: List<String>, digits: List<Int> = emptyList()): List<String> {
        if (rawCandidates.isEmpty()) {
            return rawCandidates
        }

        val result = ArrayList<String>(rawCandidates.size + 4)
        result.addAll(rawCandidates)

        if (digits.size >= 4) {
            synthesizeSuffixCandidate(result, digits)
        }

        return if (result.size > 16) result.subList(0, 16) else result
    }

    private fun synthesizeSuffixCandidate(result: ArrayList<String>, digits: List<Int>) {
        val hasExactMatch = result.isNotEmpty() && WordCorrectionHelper.wordToDigits(result[0]) == digits
        var insertIndex = if (hasExactMatch) 1 else 0
        var inserted = 0

        for (spec in productiveSuffixes) {
            val sLen = spec.digits.size
            if (digits.size > sLen) {
                val trailing = digits.subList(digits.size - sLen, digits.size)
                if (trailing == spec.digits) {
                    val rootLen = digits.size - sLen
                    if (rootLen < 3) continue
                    val rootDigits = digits.subList(0, rootLen)
                    val matchingRoot = result.firstOrNull {
                        WordCorrectionHelper.wordToDigits(it) == rootDigits
                    }
                    if (matchingRoot != null) {
                        val rootLower = matchingRoot.lowercase()
                        if (spec.suffix == "pun" && rootLower !in lexicalizedPunStems) {
                            continue
                        }
                        if (spec.suffix == "an" && (rootLower.startsWith("di") || rootLower.startsWith("ter") ||
                                rootLower.startsWith("me"))) {
                            continue
                        }
                        val compounded = matchingRoot + spec.suffix
                        val alreadyExists = result.any { it.equals(compounded, ignoreCase = true) }
                        if (!alreadyExists) {
                            result.add(insertIndex.coerceAtMost(result.size), compounded)
                            insertIndex++
                            inserted++
                            if (inserted >= 3) break
                        }
                    }
                }
            }
        }
    }
}
