package com.airoaddetector.engine.plate

/**
 * Result of parsing and validating a Malaysian JPJ vehicle registration number.
 */
data class MalaysiaPlateResult(
    val plateNumber: String,
    val region: String,
    val category: String
)

/**
 * Parser, OCR error-corrector, and validator for official Malaysian JPJ license plates.
 *
 * Supports:
 * - Peninsular Malaysia standard (e.g., WXY 1234, WA 1234 B, VAA 88, BQA 5678, JDT 1)
 * - Sabah & Sarawak (e.g., SAA 1234 A, SAB 5678, QAA 1234 B, QK 999)
 * - Federal Territories & Special Series (F 1234 Putrajaya, KV 1234 A Langkawi, L 1234 A Labuan,
 *   PUTRAJAYA 1234, MALAYSIA 1234, EV 1234)
 * - Commercial / Taxi (HWA 1234, HB 5678) and Military (Z 1234, ZA 5678)
 */
object MalaysiaPlateParser {

    private val STATE_PREFIX_MAP: Map<String, Pair<String, String>> = mapOf(
        "KV" to ("Langkawi" to "Special"),
        "EV" to ("Electric Vehicle" to "EV"),
        "A" to ("Perak" to "Peninsular"),
        "B" to ("Selangor" to "Peninsular"),
        "C" to ("Pahang" to "Peninsular"),
        "D" to ("Kelantan" to "Peninsular"),
        "F" to ("Putrajaya" to "Federal"),
        "H" to ("Taxi" to "Commercial"),
        "J" to ("Johor" to "Peninsular"),
        "K" to ("Kedah" to "Peninsular"),
        "L" to ("Labuan" to "Federal"),
        "M" to ("Melaka" to "Peninsular"),
        "N" to ("Negeri Sembilan" to "Peninsular"),
        "P" to ("Penang" to "Peninsular"),
        "Q" to ("Sarawak" to "East Malaysia"),
        "R" to ("Perlis" to "Peninsular"),
        "S" to ("Sabah" to "East Malaysia"),
        "T" to ("Terengganu" to "Peninsular"),
        "V" to ("Kuala Lumpur" to "Federal"),
        "W" to ("Kuala Lumpur" to "Federal"),
        "Z" to ("Military" to "Government")
    )

    private val SPECIAL_WORDS = setOf("MALAYSIA", "PUTRAJAYA", "PROTON", "PERODUA", "PATRIOT", "SUKOM", "RIMAU", "G1M")

    // Standard JPJ: 1-3 letters + 1-4 digits + optional trailing letter (no I or O in JPJ standard)
    private val STANDARD_REGEX = Regex("^([A-HJ-NP-Z]{1,3})\\s*([1-9][0-9]{0,3})\\s*([A-HJ-NP-Z])?$")

    // Special commemorative prefix word + 1-4 digits
    private val SPECIAL_REGEX = Regex("^(MALAYSIA|PUTRAJAYA|PROTON|PERODUA|PATRIOT|SUKOM|RIMAU|G1M)\\s*([1-9][0-9]{0,3})$")

    /**
     * Scans raw OCR lines from a vehicle crop and extracts the highest-confidence valid
     * Malaysian license plate, handling both single-line and two-line (stacked) plates.
     */
    fun extractFromOcrText(rawText: String): MalaysiaPlateResult? {
        if (rawText.isBlank()) return null

        val cleanedLines = rawText
            .uppercase()
            .lines()
            .map { it.replace(Regex("[^A-Z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim() }
            .filter { it.length >= 2 }

        // 1. Try each individual line first
        for (line in cleanedLines) {
            parseCandidate(line)?.let { return it }
        }

        // 2. Try joining adjacent lines for 2-row plates (common on Malaysian motorcycles & SUVs: e.g. "WXY\n1234")
        for (i in 0 until cleanedLines.size - 1) {
            val combined = "${cleanedLines[i]} ${cleanedLines[i + 1]}"
            parseCandidate(combined)?.let { return it }
        }

        return null
    }

    /**
     * Validates and formats a single candidate string into a canonical Malaysian plate.
     */
    fun parseCandidate(candidate: String): MalaysiaPlateResult? {
        val compact = candidate
            .uppercase()
            .replace(Regex("[^A-Z0-9]"), "")
            .trim()

        if (compact.length < 2 || compact.length > 13) return null

        // Check special commemorative plates first (e.g., PUTRAJAYA 1234)
        SPECIAL_REGEX.matchEntire(compact)?.let { m ->
            val word = m.groupValues[1]
            val num = m.groupValues[2]
            return MalaysiaPlateResult(
                plateNumber = "$word $num",
                region = if (word == "PUTRAJAYA") "Putrajaya" else "Malaysia Special",
                category = "Special"
            )
        }

        // Attempt OCR position-aware normalization (letters first, digits in middle, optional letter last)
        val normalized = normalizeOcrConfusions(compact) ?: return null
        val match = STANDARD_REGEX.matchEntire(normalized) ?: return null

        val prefix = match.groupValues[1]
        val digits = match.groupValues[2]
        val suffix = match.groupValues[3]

        // Reject if prefix isn't a recognized Malaysian JPJ state/category code
        val twoLetter = if (prefix.length >= 2) prefix.substring(0, 2) else ""
        val origin = STATE_PREFIX_MAP[twoLetter]
            ?: STATE_PREFIX_MAP[prefix.substring(0, 1)]
            ?: return null

        // Guard against false positives like single letter + 1 digit without strong JPJ context
        if (prefix.length == 1 && digits.length == 1 && suffix.isEmpty()) return null

        // Suffix rules: trailing single letter is mainly used on KL (W/WA..WY), Sabah (S), Sarawak (Q), Langkawi (KV), Labuan (L)
        if (suffix.isNotEmpty() && prefix.first() !in setOf('W', 'S', 'Q', 'K', 'L', 'H')) {
            return null
        }

        val formatted = buildString {
            append(prefix)
            append(' ')
            append(digits)
            if (suffix.isNotEmpty()) {
                append(' ')
                append(suffix)
            }
        }

        return MalaysiaPlateResult(
            plateNumber = formatted,
            region = origin.first,
            category = origin.second
        )
    }

    /**
     * Corrects common OCR letter/digit confusions (0<->O, 1<->I, 5<->S, 8<->B)
     * based on the structural position within a Malaysian plate (prefix letters -> middle digits -> optional suffix letter).
     */
    private fun normalizeOcrConfusions(compact: String): String? {
        if (compact.length < 2 || compact.length > 9) return null

        // Find the first digit-like boundary after 1..3 leading characters
        val chars = compact.toCharArray()
        var digitStart = -1
        for (i in 1..minOf(3, chars.lastIndex)) {
            if (chars[i].isDigit()) {
                digitStart = i
                break
            }
        }
        if (digitStart == -1) return null

        var digitEnd = digitStart
        while (digitEnd < chars.size && (chars[digitEnd].isDigit() || chars[digitEnd] in setOf('O', 'I', 'L', 'S', 'B', 'Z'))) {
            // Stop before a genuine trailing suffix letter if we already have >=1 digit and it's the last char
            if (digitEnd == chars.lastIndex && chars[digitEnd].isLetter() && digitEnd > digitStart && chars[digitEnd] !in setOf('O', 'I')) {
                break
            }
            digitEnd++
        }

        val prefixRaw = compact.substring(0, digitStart)
        val digitsRaw = compact.substring(digitStart, digitEnd)
        val suffixRaw = compact.substring(digitEnd)

        if (prefixRaw.length !in 1..3 || digitsRaw.length !in 1..4 || suffixRaw.length > 1) return null

        val prefixFixed = prefixRaw
            .replace('0', 'D')
            .replace('1', 'J')
            .replace('5', 'S')
            .replace('8', 'B')

        val digitsFixed = digitsRaw
            .replace('O', '0')
            .replace('I', '1')
            .replace('L', '1')
            .replace('S', '5')
            .replace('B', '8')
            .replace('Z', '2')

        val suffixFixed = suffixRaw
            .replace('0', 'D')
            .replace('1', 'J')
            .replace('5', 'S')
            .replace('8', 'B')

        if (!prefixFixed.all { it.isLetter() } || !digitsFixed.all { it.isDigit() }) return null
        if (suffixFixed.isNotEmpty() && !suffixFixed.all { it.isLetter() }) return null

        return prefixFixed + digitsFixed + suffixFixed
    }
}
