package com.akrex.tv.data

/** Bir kanalın tek bir yayın adresi (yedek adresler de aynı yapıdadır). */
data class StreamSource(
    val url: String,
    val referrer: String? = null,
    val userAgent: String? = null,
)

data class Channel(
    val id: String,
    val name: String,
    /** ISO ülke kodu (TR, US, GB ...) */
    val country: String,
    /** Uygulamadaki ülke grubu: TR, US, GB, DE, FR, IT, ES, RU, AZ, ARAB, WORLD */
    val group: String,
    /** news, sports, documentary, music, movies, kids, entertainment, general */
    val category: String,
    val logo: String?,
    val streams: List<StreamSource>,
    val quality: String? = null,
    val featured: Boolean = false,
    val verifiedAt: String? = null,
    /** Yayın sadece bu ülkeden izlenebiliyorsa ülke kodu (ör. TR) */
    val geo: String? = null,
    /** Resmî web oynatıcısı: yerel HLS akışı sunulmayan yayınlar için. */
    val webUrl: String? = null,
    /** Ücretli kanal: yayın adresi yoktur, resmî abonelik platformuna yönlendirilir. */
    val paid: Boolean = false,
    val description: String? = null,
    /** Resmî izleme platformları (ad, adres) */
    val platforms: List<Pair<String, String>> = emptyList(),
) {
    val playable: Boolean get() = streams.isNotEmpty()
}

data class CountryGroup(val code: String, val name: String, val flag: String)

data class CategoryInfo(val key: String, val name: String)

data class CatalogMeta(
    val updated: String? = null,
    val source: CatalogSource = CatalogSource.BUNDLED,
    val count: Int = 0,
)

enum class CatalogSource(val label: String) {
    REMOTE("Uzak sunucu (güncel)"),
    CACHE("Önbellek"),
    BUNDLED("Uygulama içi liste"),
}

object Catalog {
    val groups = listOf(
        CountryGroup("TR", "Türkiye", "🇹🇷"),
        CountryGroup("US", "ABD", "🇺🇸"),
        CountryGroup("GB", "İngiltere", "🇬🇧"),
        CountryGroup("DE", "Almanya", "🇩🇪"),
        CountryGroup("FR", "Fransa", "🇫🇷"),
        CountryGroup("IT", "İtalya", "🇮🇹"),
        CountryGroup("ES", "İspanya", "🇪🇸"),
        CountryGroup("RU", "Rusya", "🇷🇺"),
        CountryGroup("AZ", "Azerbaycan", "🇦🇿"),
        CountryGroup("ARAB", "Arap Ülkeleri", "🌙"),
        CountryGroup("WORLD", "Diğer Ülkeler", "🌍"),
    )

    val categories = listOf(
        CategoryInfo("news", "Haber"),
        CategoryInfo("sports", "Spor"),
        CategoryInfo("movies", "Sinema"),
        CategoryInfo("series", "Film/Dizi"),
        CategoryInfo("music", "Müzik"),
        CategoryInfo("documentary", "Belgesel"),
        CategoryInfo("kids", "Çocuk"),
        CategoryInfo("animation", "Animasyon"),
        CategoryInfo("entertainment", "Eğlence"),
        CategoryInfo("general", "Genel Yayın"),
    )

    private val countryNames = mapOf(
        "TR" to "Türkiye", "US" to "ABD", "GB" to "İngiltere", "UK" to "İngiltere", "DE" to "Almanya",
        "FR" to "Fransa", "IT" to "İtalya", "ES" to "İspanya", "RU" to "Rusya", "AZ" to "Azerbaycan",
        "SA" to "Suudi Arabistan", "AE" to "BAE", "QA" to "Katar", "KW" to "Kuveyt", "BH" to "Bahreyn",
        "OM" to "Umman", "JO" to "Ürdün", "EG" to "Mısır", "LB" to "Lübnan", "IQ" to "Irak",
        "SY" to "Suriye", "MA" to "Fas", "DZ" to "Cezayir", "TN" to "Tunus", "LY" to "Libya",
        "PS" to "Filistin", "YE" to "Yemen", "SD" to "Sudan", "JP" to "Japonya", "CN" to "Çin",
        "KR" to "Güney Kore", "SG" to "Singapur", "IN" to "Hindistan", "PL" to "Polonya",
        "AU" to "Avustralya", "CA" to "Kanada", "AT" to "Avusturya", "CH" to "İsviçre",
        "NL" to "Hollanda", "BE" to "Belçika", "PT" to "Portekiz", "GR" to "Yunanistan",
        "UA" to "Ukrayna", "KZ" to "Kazakistan", "UZ" to "Özbekistan", "KG" to "Kırgızistan",
        "TM" to "Türkmenistan", "CY" to "Kıbrıs", "BR" to "Brezilya", "MX" to "Meksika",
        "AR" to "Arjantin", "ZA" to "Güney Afrika", "NG" to "Nijerya", "KE" to "Kenya",
        "IE" to "İrlanda", "SE" to "İsveç", "NO" to "Norveç", "DK" to "Danimarka", "FI" to "Finlandiya",
        "CZ" to "Çekya", "HU" to "Macaristan", "RO" to "Romanya", "BG" to "Bulgaristan",
        "RS" to "Sırbistan", "HR" to "Hırvatistan", "BA" to "Bosna Hersek", "AL" to "Arnavutluk",
        "MK" to "Kuzey Makedonya", "GE" to "Gürcistan", "IR" to "İran", "PK" to "Pakistan",
        "ID" to "Endonezya", "MY" to "Malezya", "PH" to "Filipinler", "TH" to "Tayland",
        "VN" to "Vietnam", "HK" to "Hong Kong", "TW" to "Tayvan", "INT" to "Uluslararası",
    )

    fun group(code: String): CountryGroup? = groups.firstOrNull { it.code == code }

    fun category(key: String): CategoryInfo =
        categories.firstOrNull { it.key == key } ?: categories.last()

    fun countryName(code: String): String = countryNames[code.uppercase()] ?: code.uppercase()

    /** ISO koddan bayrak emojisi üretir. */
    fun flag(code: String): String {
        val c = when (code.uppercase()) {
            "UK" -> "GB"
            else -> code.uppercase()
        }
        if (c.length != 2 || !c.all { it in 'A'..'Z' }) return "🌍"
        val first = Character.codePointAt(c, 0) - 0x41 + 0x1F1E6
        val second = Character.codePointAt(c, 1) - 0x41 + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }

    private val arabCodes = setOf(
        "SA", "AE", "QA", "KW", "BH", "OM", "JO", "EG", "LB", "IQ", "SY", "MA", "DZ", "TN", "LY", "PS", "YE", "SD",
    )

    fun groupForCountry(code: String): String {
        val c = code.uppercase().let { if (it == "UK") "GB" else it }
        return when {
            groups.any { it.code == c } -> c
            c in arabCodes -> "ARAB"
            else -> "WORLD"
        }
    }
}
