package ai.pocket.heyclaude.media

import java.text.Normalizer

/**
 * Phonetic codes for matching misheard artist names: Kölner Phonetik (German pronunciation)
 * and Double Metaphone (English, after Lawrence Philips, 2000). Both take one word or a phrase;
 * a phrase is coded word by word and the codes are joined, so "kohl play" and "coldplay"
 * can be compared.
 */
object Phonetics {

    /** Upper-case A–Z (umlauts folded, ß -> SS), words split on everything else. */
    internal fun words(s: String): List<String> {
        val folded = Normalizer.normalize(
            s.uppercase().replace("ß", "SS").replace("ẞ", "SS"),
            Normalizer.Form.NFD,
        ).replace(Regex("\\p{M}+"), "")
        return folded.split(Regex("[^A-Z]+")).filter { it.isNotEmpty() }
    }

    // ------------------------------------------------------------------ Kölner Phonetik

    /** Kölner Phonetik of a phrase ("Müller-Lüdenscheidt" -> "65752682"). */
    fun koelner(s: String): String = words(s).joinToString("") { koelnerWord(it) }

    private fun koelnerWord(w: String): String {
        val raw = StringBuilder()
        for (i in w.indices) {
            val c = w[i]
            val prev = if (i > 0) w[i - 1] else ' '
            val next = if (i + 1 < w.length) w[i + 1] else ' '
            val code: String = when (c) {
                'A', 'E', 'I', 'J', 'O', 'U', 'Y' -> "0"
                'H' -> ""
                'B' -> "1"
                'P' -> if (next == 'H') "3" else "1"
                'D', 'T' -> if (next == 'C' || next == 'S' || next == 'Z') "8" else "2"
                'F', 'V', 'W' -> "3"
                'G', 'K', 'Q' -> "4"
                'C' -> when {
                    i == 0 -> if (next in "AHKLOQRUX") "4" else "8"
                    prev == 'S' || prev == 'Z' -> "8"
                    next in "AHKOQUX" -> "4"
                    else -> "8"
                }
                'X' -> if (prev == 'C' || prev == 'K' || prev == 'Q') "8" else "48"
                'L' -> "5"
                'M', 'N' -> "6"
                'R' -> "7"
                'S', 'Z' -> "8"
                else -> ""
            }
            raw.append(code)
        }
        val out = StringBuilder()
        for (i in raw.indices) {
            val c = raw[i]
            if (i > 0 && c == raw[i - 1]) continue
            if (c == '0' && i > 0) continue
            out.append(c)
        }
        return out.toString()
    }

    // ------------------------------------------------------------------ Double Metaphone

    /** Primary and alternate Double Metaphone code of a phrase (each word up to [maxPerWord]). */
    fun doubleMetaphone(s: String, maxPerWord: Int = 8): Pair<String, String> {
        val p = StringBuilder()
        val a = StringBuilder()
        for (w in words(s)) {
            val (wp, wa) = DoubleMetaphone(w, maxPerWord).encode()
            p.append(wp)
            a.append(wa)
        }
        return p.toString() to a.toString()
    }

    private class DoubleMetaphone(private val v: String, private val max: Int) {
        private val primary = StringBuilder()
        private val alternate = StringBuilder()
        private val slavoGermanic = v.contains('W') || v.contains('K') || v.contains("CZ") || v.contains("WITZ")
        private val last = v.length - 1

        private fun add(p: String, alt: String = p) {
            if (primary.length < max) primary.append(p)
            if (alternate.length < max) alternate.append(alt)
        }

        private fun at(i: Int): Char = if (i in v.indices) v[i] else '\u0000'

        private fun has(start: Int, vararg subs: String): Boolean {
            if (start < 0) return false
            for (s in subs) if (v.startsWith(s, start)) return true
            return false
        }

        private fun vowel(i: Int) = at(i) in "AEIOUY"

        fun encode(): Pair<String, String> {
            if (v.isEmpty()) return "" to ""
            var i = 0
            if (has(0, "GN", "KN", "PN", "WR", "PS")) i = 1
            if (at(0) == 'X') {
                add("S")
                i = 1
            }
            while (i <= last && (primary.length < max || alternate.length < max)) {
                i = when (at(i)) {
                    'A', 'E', 'I', 'O', 'U', 'Y' -> {
                        if (i == 0) add("A")
                        i + 1
                    }
                    'B' -> {
                        add("P")
                        if (at(i + 1) == 'B') i + 2 else i + 1
                    }
                    'C' -> c(i)
                    'D' -> d(i)
                    'F' -> {
                        add("F")
                        if (at(i + 1) == 'F') i + 2 else i + 1
                    }
                    'G' -> g(i)
                    'H' -> if ((i == 0 || vowel(i - 1)) && vowel(i + 1)) {
                        add("H")
                        i + 2
                    } else i + 1
                    'J' -> j(i)
                    'K' -> {
                        add("K")
                        if (at(i + 1) == 'K') i + 2 else i + 1
                    }
                    'L' -> l(i)
                    'M' -> {
                        add("M")
                        val skip = at(i + 1) == 'M' ||
                            (has(i - 1, "UMB") && (i + 1 == last || has(i + 2, "ER")))
                        if (skip) i + 2 else i + 1
                    }
                    'N' -> {
                        add("N")
                        if (at(i + 1) == 'N') i + 2 else i + 1
                    }
                    'P' -> if (at(i + 1) == 'H') {
                        add("F")
                        i + 2
                    } else {
                        add("P")
                        if (has(i + 1, "P", "B")) i + 2 else i + 1
                    }
                    'Q' -> {
                        add("K")
                        if (at(i + 1) == 'Q') i + 2 else i + 1
                    }
                    'R' -> {
                        if (i == last && !slavoGermanic && has(i - 2, "IE") && !has(i - 4, "ME", "MA")) add("", "R")
                        else add("R")
                        if (at(i + 1) == 'R') i + 2 else i + 1
                    }
                    'S' -> s(i)
                    'T' -> t(i)
                    'V' -> {
                        add("F")
                        if (at(i + 1) == 'V') i + 2 else i + 1
                    }
                    'W' -> w(i)
                    'X' -> {
                        if (!(i == last && (has(i - 3, "IAU", "EAU") || has(i - 2, "AU", "OU")))) add("KS")
                        if (has(i + 1, "C", "X")) i + 2 else i + 1
                    }
                    'Z' -> z(i)
                    else -> i + 1
                }
            }
            return primary.toString().take(max) to alternate.toString().take(max)
        }

        private fun c(i: Int): Int {
            if (germanicAch(i)) {
                add("K")
                return i + 2
            }
            if (i == 0 && has(i, "CAESAR")) {
                add("S")
                return i + 2
            }
            if (has(i, "CH")) return ch(i)
            if (has(i, "CZ") && !has(i - 2, "WICZ")) {
                add("S", "X")
                return i + 2
            }
            if (has(i + 1, "CIA")) {
                add("X")
                return i + 3
            }
            if (has(i, "CC") && !(i == 1 && at(0) == 'M')) {
                if (has(i + 2, "I", "E", "H") && !has(i + 2, "HU")) {
                    if ((i == 1 && at(0) == 'A') || has(i - 1, "UCCEE", "UCCES")) add("KS") else add("X")
                    return i + 3
                }
                add("K")
                return i + 2
            }
            if (has(i, "CK", "CG", "CQ")) {
                add("K")
                return i + 2
            }
            if (has(i, "CI", "CE", "CY")) {
                if (has(i, "CIO", "CIE", "CIA")) add("S", "X") else add("S")
                return i + 2
            }
            add("K")
            return when {
                has(i + 1, "C", "K", "Q") && !has(i + 1, "CE", "CI") -> i + 2
                else -> i + 1
            }
        }

        /** "-ach-" as in "Bacher", "Macher" (and "chia"): a hard K. */
        private fun germanicAch(i: Int): Boolean {
            if (has(i, "CHIA")) return true
            if (i <= 1 || vowel(i - 2) || !has(i - 1, "ACH")) return false
            val c2 = at(i + 2)
            return (c2 != 'I' && c2 != 'E') || has(i - 2, "BACHER", "MACHER")
        }

        private fun ch(i: Int): Int {
            if (i > 0 && has(i, "CHAE")) {
                add("K", "X")
                return i + 2
            }
            val greek = i == 0 && (has(i + 1, "HARAC", "HARIS") || has(i + 1, "HOR", "HYM", "HIA", "HEM")) && !has(0, "CHORE")
            if (greek) {
                add("K")
                return i + 2
            }
            val germanic = has(0, "SCH") ||
                has(i - 2, "ORCHES", "ARCHIT", "ORCHID") ||
                has(i + 2, "T", "S") ||
                ((has(i - 1, "A", "O", "U", "E") || i == 0) && (has(i + 2, "L", "R", "N", "M", "B", "H", "F", "V", "W") || i + 1 == last))
            if (germanic) {
                add("K")
                return i + 2
            }
            if (i > 0) {
                if (has(0, "MC")) add("K") else add("X", "K")
            } else {
                add("X")
            }
            return i + 2
        }

        private fun d(i: Int): Int {
            if (has(i, "DG")) {
                return if (has(i + 2, "I", "E", "Y")) {
                    add("J")
                    i + 3
                } else {
                    add("TK")
                    i + 2
                }
            }
            add("T")
            return if (has(i, "DT", "DD")) i + 2 else i + 1
        }

        private fun g(i: Int): Int {
            val n1 = at(i + 1)
            if (n1 == 'H') return gh(i)
            if (n1 == 'N') {
                when {
                    i == 1 && vowel(0) && !slavoGermanic -> add("KN", "N")
                    !has(i + 2, "EY") && !slavoGermanic -> add("N", "KN")
                    else -> add("KN")
                }
                return i + 2
            }
            if (has(i + 1, "LI") && !slavoGermanic) {
                add("KL", "L")
                return i + 2
            }
            if (i == 0 && (n1 == 'Y' || has(i + 1, "ES", "EP", "EB", "EL", "EY", "IB", "IL", "IN", "IE", "EI", "ER"))) {
                add("K", "J")
                return i + 2
            }
            if ((has(i + 1, "ER") || n1 == 'Y') && !has(0, "DANGER", "RANGER", "MANGER") &&
                !has(i - 1, "E", "I") && !has(i - 1, "RGY", "OGY")
            ) {
                add("K", "J")
                return i + 2
            }
            if (has(i + 1, "E", "I", "Y") || has(i - 1, "AGGI", "OGGI")) {
                when {
                    has(0, "SCH") || has(i + 1, "ET") -> add("K")
                    has(i + 1, "IER") -> add("J")
                    else -> add("J", "K")
                }
                return i + 2
            }
            add("K")
            return if (n1 == 'G') i + 2 else i + 1
        }

        private fun gh(i: Int): Int {
            if (i > 0 && !vowel(i - 1)) {
                add("K")
                return i + 2
            }
            if (i == 0) {
                if (at(i + 2) == 'I') add("J") else add("K")
                return i + 2
            }
            if ((i > 1 && has(i - 2, "B", "H", "D")) || (i > 2 && has(i - 3, "B", "H", "D")) || (i > 3 && has(i - 4, "B", "H"))) {
                return i + 2
            }
            if (i > 2 && at(i - 1) == 'U' && has(i - 3, "C", "G", "L", "R", "T")) {
                add("F")
            } else if (at(i - 1) != 'I') {
                add("K")
            }
            return i + 2
        }

        private fun j(i: Int): Int {
            if (has(i, "JOSE") || has(0, "SAN")) {
                if ((i == 0 && at(i + 4) == '\u0000') || v.length == 4 || has(0, "SAN")) add("H") else add("J", "H")
                return i + 1
            }
            when {
                i == 0 -> add("J", "A")
                vowel(i - 1) && !slavoGermanic && (at(i + 1) == 'A' || at(i + 1) == 'O') -> add("J", "H")
                i == last -> add("J", "")
                !has(i + 1, "L", "T", "K", "S", "N", "M", "B", "Z") && !has(i - 1, "S", "K", "L") -> add("J")
            }
            return if (at(i + 1) == 'J') i + 2 else i + 1
        }

        private fun l(i: Int): Int {
            if (at(i + 1) == 'L') {
                val spanish = (i == v.length - 3 && has(i - 1, "ILLO", "ILLA", "ALLE")) ||
                    ((has(v.length - 2, "AS", "OS") || has(last, "A", "O")) && has(i - 1, "ALLE"))
                if (spanish) add("L", "") else add("L")
                return i + 2
            }
            add("L")
            return i + 1
        }

        private fun s(i: Int): Int {
            if (has(i - 1, "ISL", "YSL")) return i + 1
            if (i == 0 && has(i, "SUGAR")) {
                add("X", "S")
                return i + 1
            }
            if (has(i, "SH")) {
                if (has(i + 1, "HEIM", "HOEK", "HOLM", "HOLZ")) add("S") else add("X")
                return i + 2
            }
            if (has(i, "SIO", "SIA") || has(i, "SIAN")) {
                if (slavoGermanic) add("S") else add("S", "X")
                return i + 3
            }
            if ((i == 0 && has(i + 1, "M", "N", "L", "W")) || has(i + 1, "Z")) {
                add("S", "X")
                return if (has(i + 1, "Z")) i + 2 else i + 1
            }
            if (has(i, "SC")) {
                when {
                    at(i + 2) == 'H' -> when {
                        has(i + 3, "OO", "ER", "EN", "UY", "ED", "EM") ->
                            if (has(i + 3, "ER", "EN")) add("X", "SK") else add("SK")
                        i == 0 && !vowel(3) && at(3) != 'W' -> add("X", "S")
                        else -> add("X")
                    }
                    has(i + 2, "I", "E", "Y") -> add("S")
                    else -> add("SK")
                }
                return i + 3
            }
            if (i == last && has(i - 2, "AI", "OI")) add("", "S") else add("S")
            return if (has(i + 1, "S", "Z")) i + 2 else i + 1
        }

        private fun t(i: Int): Int {
            if (has(i, "TION") || has(i, "TIA", "TCH")) {
                add("X")
                return i + 3
            }
            if (has(i, "TH") || has(i, "TTH")) {
                if (has(i + 2, "OM", "AM") || has(0, "SCH")) add("T") else add("0", "T")
                return i + 2
            }
            add("T")
            return if (has(i + 1, "T", "D")) i + 2 else i + 1
        }

        private fun w(i: Int): Int {
            if (has(i, "WR")) {
                add("R")
                return i + 2
            }
            if (i == 0 && (vowel(i + 1) || has(i, "WH"))) {
                if (vowel(i + 1)) add("A", "F") else add("A")
                return i + 1
            }
            if ((i == last && vowel(i - 1)) || has(i - 1, "EWSKI", "EWSKY", "OWSKI", "OWSKY") || has(0, "SCH")) {
                add("", "F")
                return i + 1
            }
            if (has(i, "WICZ", "WITZ")) {
                add("TS", "FX")
                return i + 4
            }
            return i + 1
        }

        private fun z(i: Int): Int {
            if (at(i + 1) == 'H') {
                add("J")
                return i + 2
            }
            if (has(i + 1, "ZO", "ZI", "ZA") || (slavoGermanic && i > 0 && at(i - 1) != 'T')) add("S", "TS") else add("S")
            return if (at(i + 1) == 'Z') i + 2 else i + 1
        }
    }
}
