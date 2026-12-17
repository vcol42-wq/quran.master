package com.sabah.bikhushue.utils

/**
 * محرك مطابقة وتحليل نصوص القرآن الكريم مع التلاوة الصوتية
 * يدعم التسامح والتساهل الصوتي (Fuzzy Arabic Matching) وتوحيد الرسم العثماني والإملائي بدقة
 * ومعالجة مواضع الألف الخنجرية (\u0670) والمسافات الضيقة (\u202F) لضمان عدم تجزئة الكلمات.
 */
object QuranTextMatcher {

    /**
     * تنظيف المسافات الضيقة الخفية وعلامات الوصل من داخل الكلمات (خاصة مع الألف الخنجرية \u0670)
     */
    fun cleanIntraWordSpacers(text: String): String {
        if (text.isBlank()) return text
        return text
            .replace("\u202F", "") // Narrow No-Break Space (NNBSP) الذي يسبق الألف الخنجرية في الرسم العثماني
            .replace("\u200B", "") // Zero Width Space
            .replace("\u200C", "") // Zero Width Non-Joiner (ZWNJ)
            .replace("\u200D", "") // Zero Width Joiner (ZWJ)
            .replace("\uFEFF", "") // Byte Order Mark
            .replace("\u00A0", " ") // Non-Breaking Space
    }

    // تجريد النص من التشكيل وتوحيد الحروف المتشابهة ورسم المصحف العثماني
    fun normalize(text: String): String {
        return cleanIntraWordSpacers(text)
            // 1. إزالة حركات التشكيل وعلامات الضبط القرآني والألف الخنجرية والمسافات الخفية
            .replace(Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED]"), "")
            .replace("ـ", "") // إزالة التطويل / الكشيدة
            // 2. توحيد جميع أشكال الألف والهمزات
            .replace(Regex("[إأآٱءا]"), "ا")
            // 3. توحيد جميع أشكال الياء والألف المقصورة ورسم المصحف (بما فيها الياء الفارسية \u06CC)
            .replace("ى", "ي")
            .replace("ی", "ي") // Farsi/Uthmani Yeh \u06CC -> \u064A
            .replace("ئ", "ي")
            .replace("ۍ", "ي")
            .replace("ێ", "ي")
            .replace("ے", "ي")
            // 4. توحيد التاء المربوطة والهاء
            .replace("ة", "ه")
            .replace("ھ", "ه")
            .replace("ہ", "ه")
            // 5. توحيد الواو
            .replace("ؤ", "و")
            .replace("ۥ", "و")
            .replace("ۄ", "و")
            // 6. توحيد الكاف والنون وباقي الأحرف
            .replace("ک", "ك") // Keheh \u06A9 -> ك
            .replace("گ", "ك")
            .replace("ں", "ن") // Noon Ghunna -> ن
            .replace("ڤ", "ف")
            .replace("پ", "ب")
            // 7. إزالة أرقام وعلامات نهاية الآيات
            .replace(Regex("[\\u06DD۝\\d\\u0660-\\u0669\\u06F0-\\u06F9]"), "")
            // 8. إزالة أي رموز غير عربية
            .replace(Regex("[^\\u0621-\\u064A\\s]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    // استخراج قائمة كلمات الآية بدون زوائد أو علامات نهاية الآية مع الحفاظ على ترابط الكلمات
    fun extractWords(rawVerseText: String, sura: Int = -1, aya: Int = -1): List<String> {
        val cleaned = cleanIntraWordSpacers(rawVerseText)
        val clean = if (sura != 1 && aya == 1 && (cleaned.contains("بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ") || cleaned.contains("بِسۡمِ ٱللَّهِ"))) {
            cleaned.replace(Regex("^بِسۡ?مِ\\s+ٱللَّهِ\\s+ٱلرَّحۡ?مَـٰنِ\\s+ٱلرَّحِیمِ\\s*"), "")
                .replace(Regex("^بِسْمِ\\s+اللَّهِ\\s+الرَّحْمَٰنِ\\s+الرَّحِيمِ\\s*"), "")
        } else cleaned

        return clean.split(Regex("\\s+"))
            .map { it.replace(Regex("[\\u06DD۝\\d\\u0660-\\u0669\\u06F0-\\u06F9]"), "").trim() }
            .filter { it.isNotBlank() && normalize(it).isNotBlank() }
    }

    // فحص تطابق كلمتين مع التسامح في الهمزات والزوائد والحركات والصوتيات
    fun isWordMatchTolerant(spoken: String, target: String): Boolean {
        val s = normalize(spoken)
        val t = normalize(target)

        if (s.isEmpty() || t.isEmpty()) return false
        if (s == t) return true

        // 1. فحص بادئة التعريف "ال"
        val sNoAl = if (s.startsWith("ال") && s.length > 3) s.substring(2) else s
        val tNoAl = if (t.startsWith("ال") && t.length > 3) t.substring(2) else t
        if (sNoAl == tNoAl || sNoAl == t || s == tNoAl) return true

        // 2. فحص البادئات الأخرى (و، ف، ب، ل، ك)
        val sNoPrefix = sNoAl.removePrefix("و").removePrefix("ف").removePrefix("ب").removePrefix("ل").removePrefix("ك")
        val tNoPrefix = tNoAl.removePrefix("و").removePrefix("ف").removePrefix("ب").removePrefix("ل").removePrefix("ك")
        if (sNoPrefix.isNotEmpty() && (sNoPrefix == tNoPrefix || sNoPrefix == tNoAl || sNoAl == tNoPrefix || sNoPrefix == t || s == tNoPrefix)) return true

        // 3. تسامح الحروف المتقاربة صوتياً (ص <-> س مثل الصراط والسراط، ذ <-> ز، ض <-> ظ، ط <-> ت)
        val sPhonetic = sNoAl.replace("ص", "س").replace("ذ", "ز").replace("ظ", "ض").replace("ط", "ت")
        val tPhonetic = tNoAl.replace("ص", "س").replace("ذ", "ز").replace("ظ", "ض").replace("ط", "ت")
        if (sPhonetic == tPhonetic) return true

        val sPhoneticNoPrefix = sNoPrefix.replace("ص", "س").replace("ذ", "ز").replace("ظ", "ض").replace("ط", "ت")
        val tPhoneticNoPrefix = tNoPrefix.replace("ص", "س").replace("ذ", "ز").replace("ظ", "ض").replace("ط", "ت")
        if (sPhoneticNoPrefix.isNotEmpty() && (sPhoneticNoPrefix == tPhoneticNoPrefix || sPhoneticNoPrefix == tPhonetic || sPhonetic == tPhoneticNoPrefix)) return true

        // 4. فحص نسبة التشابه بمسافة Levenshtein
        val dist = levenshteinDistance(sPhonetic, tPhonetic)
        val maxLen = maxOf(sPhonetic.length, tPhonetic.length)
        if (maxLen <= 3 && dist <= 1) return true
        if (maxLen in 4..6 && dist <= 2) return true
        if (maxLen > 6 && dist <= 3) return true

        val sim = 1.0 - (dist.toDouble() / maxLen)
        return sim >= 0.55
    }

    // مطابقة الكلمات المنطوقة مع كلمات الآية المستهدفة خطوة بخطوة مع التسامح الفوري
    fun matchWordsTolerant(
        verseWords: List<String>,
        spokenText: String,
        previousMatchedCount: Int = 0
    ): Int {
        if (verseWords.isEmpty()) return 0
        val spokenWords = normalize(spokenText).split(" ").filter { it.isNotBlank() }
        if (spokenWords.isEmpty()) return previousMatchedCount

        var targetIndex = previousMatchedCount
        var spokenIndex = 0

        while (targetIndex < verseWords.size && spokenIndex < spokenWords.size) {
            val targetWord = verseWords[targetIndex]
            val spokenWord = spokenWords[spokenIndex]

            if (isWordMatchTolerant(spokenWord, targetWord)) {
                targetIndex++
                spokenIndex++
            } else {
                // فحص الكلمات المنطوقة التالية للبحث عن الكلمة المستهدفة فوراً
                var foundAhead = false
                for (lookAhead in 1..3) {
                    if (spokenIndex + lookAhead < spokenWords.size) {
                        if (isWordMatchTolerant(spokenWords[spokenIndex + lookAhead], targetWord)) {
                            targetIndex++
                            spokenIndex += (lookAhead + 1)
                            foundAhead = true
                            break
                        }
                    }
                }
                if (!foundAhead) {
                    spokenIndex++
                }
            }
        }

        return maxOf(previousMatchedCount, targetIndex.coerceAtMost(verseWords.size))
    }

    // حساب نسبة التشابه الكلية
    fun calculateSimilarity(spoken: String, expected: String): Double {
        val s1 = normalize(spoken)
        val s2 = normalize(expected)

        if (s1.isEmpty() || s2.isEmpty()) return 0.0
        if (s1 == s2) return 1.0

        val distance = levenshteinDistance(s1, s2)
        val maxLength = maxOf(s1.length, s2.length)
        return (1.0 - distance.toDouble() / maxLength)
    }

    private fun levenshteinDistance(lhs: CharSequence, rhs: CharSequence): Int {
        val lhsLength = lhs.length
        val rhsLength = rhs.length
        var cost = Array(lhsLength + 1) { it }
        var newCost = Array(lhsLength + 1) { 0 }

        for (i in 1..rhsLength) {
            newCost[0] = i
            for (j in 1..lhsLength) {
                val match = if (lhs[j - 1] == rhs[i - 1]) 0 else 1
                val costReplace = cost[j - 1] + match
                val costInsert = cost[j] + 1
                val costDelete = newCost[j - 1] + 1
                newCost[j] = minOf(costInsert, costDelete, costReplace)
            }
            val swap = cost
            cost = newCost
            newCost = swap
        }
        return cost[lhsLength]
    }
}
