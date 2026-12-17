package com.sabah.bikhushue

data class HadithChapterInfo(
    val chapterId: Int,
    val chapterName: String,
    val hadithCount: Int,
    val firstHadithNumber: Int
)

data class HadithBook(
    val id: Int,
    val titleAr: String,
    val titleEn: String,
    val authorAr: String,
    val authorEn: String,
    val length: Int,
    val categoryAr: String = "السنن والمسانيد",
    val descriptionAr: String = "",
    val spineColorHex: String = "#1F4E3D",
    val spineAccentHex: String = "#D4AF37",
    val shortBadge: String = ""
) {
    companion object {
        const val CAT_ALL = "ALL"
        const val CAT_FORTIES = "الأربعينيات والقدسيات"
        const val CAT_SAHIHAYN = "الصحيحان"
        const val CAT_ADAB = "الآداب والشمائل"
        const val CAT_SUNAN = "السنن والمسانيد"
        const val CAT_FAVORITES = "FAVORITES"

        /**
         * الفهرس الكامل لـ 17 كتاباً في مكتبة الأحاديث النبوية مع ألوان كعوب المجلدات والتصنيفات.
         */
        fun getDefaultCatalog(): List<HadithBook> = listOf(
            HadithBook(
                id = 10,
                titleAr = "الأربعون النووية",
                titleEn = "Forty Hadith of an-Nawawi",
                authorAr = "الإمام يحيى بن شرف النووي",
                authorEn = "Imam Yahya ibn Sharaf al-Nawawi",
                length = 42,
                categoryAr = CAT_FORTIES,
                descriptionAr = "جوامع الكلم النبوي في أصول الدين والأحكام والآداب",
                spineColorHex = "#1B4D3E",
                spineAccentHex = "#E5C158",
                shortBadge = "الأربعينيات"
            ),
            HadithBook(
                id = 11,
                titleAr = "الأربعون القدسية",
                titleEn = "Forty Hadith Qudsi",
                authorAr = "الأحاديث القدسية المنتقاة",
                authorEn = "Sacred Hadith Qudsi",
                length = 40,
                categoryAr = CAT_FORTIES,
                descriptionAr = "أحاديث يرويها النبي ﷺ عن ربه عز وجل في العظمة والرحمة",
                spineColorHex = "#1E3A5F",
                spineAccentHex = "#F0C75E",
                shortBadge = "قدسيات"
            ),
            HadithBook(
                id = 12,
                titleAr = "أربعون ولي الله الدهلوي",
                titleEn = "Forty Hadith of Shah Waliullah",
                authorAr = "الإمام الشاه ولي الله الدهلوي",
                authorEn = "Shah Waliullah Dehlawi",
                length = 40,
                categoryAr = CAT_FORTIES,
                descriptionAr = "أربعون حديثاً مختارة بأوجز العبارات وأجمع المعاني",
                spineColorHex = "#4A2545",
                spineAccentHex = "#E5C158",
                shortBadge = "الأربعينيات"
            ),
            HadithBook(
                id = 13,
                titleAr = "رياض الصالحين",
                titleEn = "Riyad as-Salihin",
                authorAr = "الإمام يحيى بن شرف النووي",
                authorEn = "Imam Yahya ibn Sharaf al-Nawawi",
                length = 1896,
                categoryAr = CAT_ADAB,
                descriptionAr = "من كلام سيد المرسلين في الزهد والرقائق والآداب الإسلامية",
                spineColorHex = "#24553A",
                spineAccentHex = "#D4AF37",
                shortBadge = "تزكية وآداب"
            ),
            HadithBook(
                id = 1,
                titleAr = "صحيح البخاري",
                titleEn = "Sahih al-Bukhari",
                authorAr = "الإمام محمد بن إسماعيل البخاري",
                authorEn = "Imam Muhammad al-Bukhari",
                length = 7277,
                categoryAr = CAT_SAHIHAYN,
                descriptionAr = "الجامع المسند الصحيح المختصر من أمور رسول الله ﷺ وسننه وأيامه",
                spineColorHex = "#163E31",
                spineAccentHex = "#FFD700",
                shortBadge = "الصحيحان"
            ),
            HadithBook(
                id = 2,
                titleAr = "صحيح مسلم",
                titleEn = "Sahih Muslim",
                authorAr = "الإمام مسلم بن الحجاج النيسابوري",
                authorEn = "Imam Muslim ibn al-Hajjaj",
                length = 7459,
                categoryAr = CAT_SAHIHAYN,
                descriptionAr = "المسند الصحيح المختصر بنقل العدل عن العدل إلى رسول الله ﷺ",
                spineColorHex = "#5A1F27",
                spineAccentHex = "#E5C158",
                shortBadge = "الصحيحان"
            ),
            HadithBook(
                id = 15,
                titleAr = "الأدب المفرد",
                titleEn = "Al-Adab Al-Mufrad",
                authorAr = "الإمام محمد بن إسماعيل البخاري",
                authorEn = "Imam Muhammad al-Bukhari",
                length = 1326,
                categoryAr = CAT_ADAB,
                descriptionAr = "جامع الآداب النبوية في بر الوالدين وصلة الرحم وحسن الخلق",
                spineColorHex = "#2D4739",
                spineAccentHex = "#D4AF37",
                shortBadge = "الأخلاق والآداب"
            ),
            HadithBook(
                id = 16,
                titleAr = "الشمائل المحمدية",
                titleEn = "Ash-Shama'il Al-Muhammadiyya",
                authorAr = "الإمام أبو عيسى الترمذي",
                authorEn = "Imam Abu Isa al-Tirmidhi",
                length = 402,
                categoryAr = CAT_ADAB,
                descriptionAr = "وصف خَلْق وخُلُق وسيرة ومعيشة المصطفى ﷺ كأنك تراه",
                spineColorHex = "#1D4E4A",
                spineAccentHex = "#F5D061",
                shortBadge = "السيرة والشمائل"
            ),
            HadithBook(
                id = 17,
                titleAr = "بلوغ المرام",
                titleEn = "Bulugh al-Maram",
                authorAr = "الحافظ ابن حجر العسقلاني",
                authorEn = "Ibn Hajar al-Asqalani",
                length = 1767,
                categoryAr = CAT_ADAB,
                descriptionAr = "بلوغ المرام من أدلة الأحكام الشرعية المستنبطة من السنة",
                spineColorHex = "#543824",
                spineAccentHex = "#E5C158",
                shortBadge = "أدلة الأحكام"
            ),
            HadithBook(
                id = 3,
                titleAr = "سنن النسائي",
                titleEn = "Sunan an-Nasa'i",
                authorAr = "الإمام أحمد بن شعيب النسائي",
                authorEn = "Imam Ahmad an-Nasa'i",
                length = 5768,
                categoryAr = CAT_SUNAN,
                descriptionAr = "المجتبى من السنن الكبرى في أحاديث الأحكام والعبادات",
                spineColorHex = "#2C3E50",
                spineAccentHex = "#D4AF37",
                shortBadge = "السنن الأربعة"
            ),
            HadithBook(
                id = 4,
                titleAr = "سنن أبي داود",
                titleEn = "Sunan Abi Dawud",
                authorAr = "الإمام أبو داود السجستاني",
                authorEn = "Imam Abu Dawud as-Sijistani",
                length = 5276,
                categoryAr = CAT_SUNAN,
                descriptionAr = "جامع أحاديث الأحكام الفقهية والسنن النبوية",
                spineColorHex = "#3E2723",
                spineAccentHex = "#E5C158",
                shortBadge = "السنن الأربعة"
            ),
            HadithBook(
                id = 5,
                titleAr = "جامع الترمذي",
                titleEn = "Jami' at-Tirmidhi",
                authorAr = "الإمام أبو عيسى الترمذي",
                authorEn = "Imam Abu Isa at-Tirmidhi",
                length = 4053,
                categoryAr = CAT_SUNAN,
                descriptionAr = "الجامع المختصر من السنن مع بيان درجات الحديث ومذاهب الفقهاء",
                spineColorHex = "#1A3C40",
                spineAccentHex = "#D4AF37",
                shortBadge = "السنن الأربعة"
            ),
            HadithBook(
                id = 6,
                titleAr = "سنن ابن ماجه",
                titleEn = "Sunan Ibn Majah",
                authorAr = "الإمام محمد بن يزيد بن ماجه",
                authorEn = "Imam Ibn Majah al-Qazwini",
                length = 4345,
                categoryAr = CAT_SUNAN,
                descriptionAr = "سادس الكتب الستة في الأصول والأحكام والفضائل",
                spineColorHex = "#4A2E1B",
                spineAccentHex = "#E5C158",
                shortBadge = "السنن الأربعة"
            ),
            HadithBook(
                id = 7,
                titleAr = "موطأ الإمام مالك",
                titleEn = "Muwatta Malik",
                authorAr = "الإمام مالك بن أنس",
                authorEn = "Imam Malik ibn Anas",
                length = 1985,
                categoryAr = CAT_SUNAN,
                descriptionAr = "من أقدم وأجلّ دواوين السنة النبوية وآثار الصحابة والتابعين",
                spineColorHex = "#5D4037",
                spineAccentHex = "#F0C75E",
                shortBadge = "الدواوين الأولى"
            ),
            HadithBook(
                id = 8,
                titleAr = "مسند الإمام أحمد",
                titleEn = "Musnad Ahmad ibn Hanbal",
                authorAr = "الإمام أحمد بن حنبل",
                authorEn = "Imam Ahmad ibn Hanbal",
                length = 1374,
                categoryAr = CAT_SUNAN,
                descriptionAr = "مختارات مسند إمام أهل السنة المرتب على مسانيد الصحابة",
                spineColorHex = "#4E1A24",
                spineAccentHex = "#D4AF37",
                shortBadge = "المسانيد"
            ),
            HadithBook(
                id = 9,
                titleAr = "سنن الدارمي",
                titleEn = "Sunan ad-Darimi",
                authorAr = "الإمام عبد الله بن عبد الرحمن الدارمي",
                authorEn = "Imam Abdullah ad-Darimi",
                length = 3406,
                categoryAr = CAT_SUNAN,
                descriptionAr = "المسند الجامع في العلم والفضائل والسنن والأحكام",
                spineColorHex = "#283747",
                spineAccentHex = "#E5C158",
                shortBadge = "السنن والمسانيد"
            ),
            HadithBook(
                id = 14,
                titleAr = "مشكاة المصابيح",
                titleEn = "Mishkat al-Masabih",
                authorAr = "الإمام الخطيب التبريزي",
                authorEn = "Al-Khatib at-Tabrizi",
                length = 4428,
                categoryAr = CAT_SUNAN,
                descriptionAr = "تهذيب وتكميل مصابيح السنة للبغوي من صحاح الأحاديث وحسانها",
                spineColorHex = "#21463E",
                spineAccentHex = "#D4AF37",
                shortBadge = "الجوامع"
            )
        )

        fun getCatalogBookById(bookId: Int): HadithBook? {
            return getDefaultCatalog().find { it.id == bookId }
        }
    }
}
