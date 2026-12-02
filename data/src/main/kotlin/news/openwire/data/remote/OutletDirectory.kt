// SPDX-License-Identifier: AGPL-3.0-only
package news.openwire.data.remote

/**
 * The main news outlets of a country, bundled with the app (refreshed with releases): the
 * newspapers, news sites, TV news channels and agencies a reader expects to find, whether or
 * not Google News happens to feature them today. Merged with what Google News shows in
 * "Add sources by country". Each is read through its site on Google News (its own language).
 */
object OutletDirectory {

    enum class Type { NEWSPAPER, NEWS_SITE, TV, AGENCY }

    /**
     * [country] is where the list shows ("ARAB" = the Arab world); [place] names a country
     * inside the Arab-world list; [lang] is the language the outlet publishes in.
     */
    data class Entry(val name: String, val domain: String, val type: Type, val country: String, val lang: String = "ar", val place: String? = null)

    /** The pseudo-country for pan-Arab outlets and smaller Arab countries' media. */
    const val ARAB = "ARAB"

    private fun e(country: String, type: Type, vararg list: Pair<String, String>, lang: String = "ar", place: String? = null) =
        list.map { (name, domain) -> Entry(name, domain, type, country, lang, place) }

    private val N = Type.NEWSPAPER
    private val S = Type.NEWS_SITE
    private val T = Type.TV
    private val A = Type.AGENCY

    val all: List<Entry> = buildList {
        // Egypt
        addAll(e("EG", N, "الأهرام" to "ahram.org.eg", "أخبار اليوم" to "akhbarelyom.com", "المصري اليوم" to "almasryalyoum.com",
            "الشروق" to "shorouknews.com", "الوطن" to "elwatannews.com", "الدستور" to "dostor.org", "الجمهورية" to "gomhuriaonline.com"))
        addAll(e("EG", S, "اليوم السابع" to "youm7.com", "مصراوي" to "masrawy.com", "القاهرة 24" to "cairo24.com", "صدى البلد" to "elbalad.news"))
        addAll(e("EG", S, "Ahram Online" to "english.ahram.org.eg", "Egypt Independent" to "egyptindependent.com", "Mada Masr" to "madamasr.com", lang = "en"))
        addAll(e("EG", T, "القاهرة الإخبارية" to "alqaheranews.net"))
        addAll(e("EG", A, "وكالة أنباء الشرق الأوسط" to "mena.org.eg"))
        // Saudi Arabia
        addAll(e("SA", N, "الشرق الأوسط" to "aawsat.com", "عكاظ" to "okaz.com.sa", "الرياض" to "alriyadh.com", "الوطن" to "alwatan.com.sa",
            "المدينة" to "al-madina.com", "اليوم" to "alyaum.com", "الاقتصادية" to "aleqt.com"))
        addAll(e("SA", N, "Arab News" to "arabnews.com", "Saudi Gazette" to "saudigazette.com.sa", lang = "en"))
        addAll(e("SA", S, "سبق" to "sabq.org"))
        addAll(e("SA", T, "العربية" to "alarabiya.net", "الحدث" to "alhadath.net", "الإخبارية" to "alekhbariya.net"))
        addAll(e("SA", A, "وكالة الأنباء السعودية" to "spa.gov.sa"))
        // Lebanon
        addAll(e("LB", N, "النهار" to "annahar.com", "الأخبار" to "al-akhbar.com", "الجمهورية" to "aljoumhouria.com", "نداء الوطن" to "nidaalwatan.com"))
        addAll(e("LB", N, "L'Orient-Le Jour" to "lorientlejour.com", lang = "fr"))
        addAll(e("LB", T, "LBCI" to "lbcgroup.tv", "MTV لبنان" to "mtv.com.lb", "الجديد" to "aljadeed.tv", "الميادين" to "almayadeen.net"))
        addAll(e("LB", A, "الوكالة الوطنية للإعلام" to "nna-leb.gov.lb"))
        // United Arab Emirates
        addAll(e("AE", N, "الخليج" to "alkhaleej.ae", "البيان" to "albayan.ae", "الاتحاد" to "aletihad.ae", "الإمارات اليوم" to "emaratalyoum.com"))
        addAll(e("AE", N, "The National" to "thenationalnews.com", "Gulf News" to "gulfnews.com", "Khaleej Times" to "khaleejtimes.com", lang = "en"))
        addAll(e("AE", T, "سكاي نيوز عربية" to "skynewsarabia.com", "الشرق" to "asharq.com"))
        addAll(e("AE", A, "وام" to "wam.ae"))
        // The Arab world: pan-Arab media, then smaller countries' own
        addAll(e(ARAB, T, "الجزيرة" to "aljazeera.net", "العربية" to "alarabiya.net", "سكاي نيوز عربية" to "skynewsarabia.com", "الحدث" to "alhadath.net",
            "CNN بالعربية" to "arabic.cnn.com", "RT عربي" to "arabic.rt.com", "يورونيوز عربي" to "arabic.euronews.com", "الميادين" to "almayadeen.net", "TRT عربي" to "trtarabi.com"))
        addAll(e(ARAB, T, "Al Jazeera English" to "aljazeera.com", lang = "en"))
        addAll(e(ARAB, N, "الشرق الأوسط" to "aawsat.com", "القدس العربي" to "alquds.co.uk", "العربي الجديد" to "alaraby.co.uk"))
        addAll(e(ARAB, S, "إندبندنت عربية" to "independentarabia.com", "عربي21" to "arabi21.com", "رصيف22" to "raseef22.net"))
        addAll(e(ARAB, S, "Middle East Eye" to "middleeasteye.net", "Al-Monitor" to "al-monitor.com", lang = "en"))
        addAll(e(ARAB, A, "الأناضول" to "aa.com.tr"))
        addAll(e(ARAB, N, "الشرق" to "al-sharq.com", "الراية" to "raya.com", place = "QA"))
        addAll(e(ARAB, A, "وكالة الأنباء القطرية" to "qna.org.qa", place = "QA"))
        addAll(e(ARAB, N, "القبس" to "alqabas.com", "الراي" to "alraimedia.com", place = "KW"))
        addAll(e(ARAB, A, "كونا" to "kuna.net.kw", place = "KW"))
        addAll(e(ARAB, N, "الغد" to "alghad.com", "الرأي" to "alrai.com", place = "JO"))
        addAll(e(ARAB, T, "رؤيا" to "royanews.tv", place = "JO"))
        addAll(e(ARAB, A, "بترا" to "petra.gov.jo", place = "JO"))
        addAll(e(ARAB, N, "القدس" to "alquds.com", place = "PS"))
        addAll(e(ARAB, S, "معا" to "maannews.net", "عرب 48" to "arab48.com", place = "PS"))
        addAll(e(ARAB, A, "وفا" to "wafa.ps", place = "PS"))
        addAll(e(ARAB, S, "شفق نيوز" to "shafaq.com", place = "IQ"))
        addAll(e(ARAB, T, "السومرية" to "alsumaria.tv", "رووداو" to "rudaw.net", place = "IQ"))
        addAll(e(ARAB, S, "عنب بلدي" to "enabbaladi.net", place = "SY"))
        addAll(e(ARAB, A, "سانا" to "sana.sy", place = "SY"))
        addAll(e(ARAB, S, "هسبريس" to "hespress.com", place = "MA"))
    }

    fun forCountry(code: String?): List<Entry> = all.filter { it.country.equals(code, true) }
}
