package com.akrex.tv.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Kanal listesini JSON (AKREX biçimi) veya M3U/M3U8 playlist biçiminden okur.
 */
object ChannelParser {

    data class Parsed(val channels: List<Channel>, val updated: String?)

    fun parse(text: String): Parsed {
        val trimmed = text.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        return if (trimmed.startsWith("#EXTM3U") || trimmed.startsWith("#EXTINF")) {
            Parsed(parseM3u(trimmed), null)
        } else {
            parseJson(trimmed)
        }
    }

    private fun parseJson(text: String): Parsed {
        val root = JSONObject(text)
        val arr = root.optJSONArray("channels") ?: JSONArray()
        val list = ArrayList<Channel>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val streams = mutableListOf<StreamSource>()
            o.optJSONArray("streams")?.let { sa ->
                for (j in 0 until sa.length()) {
                    val s = sa.optJSONObject(j) ?: continue
                    val url = s.optString("url").trim()
                    if (url.isNotEmpty()) {
                        streams += StreamSource(
                            url = url,
                            referrer = s.optString("referrer").ifBlank { null },
                            userAgent = s.optString("user_agent").ifBlank { null },
                        )
                    }
                }
            }
            if (streams.isEmpty()) {
                val url = o.optString("url").trim()
                if (url.isNotEmpty()) streams += StreamSource(url)
            }
            if (streams.isEmpty()) continue
            val country = o.optString("country", "INT").uppercase().let { if (it == "UK") "GB" else it }
            list += Channel(
                id = o.optString("id").ifBlank { o.optString("name") + "_$i" },
                name = o.optString("name").ifBlank { "Kanal ${i + 1}" },
                country = country,
                group = o.optString("group").ifBlank { Catalog.groupForCountry(country) },
                category = normalizeCategory(o.optString("category")),
                logo = o.optString("logo").ifBlank { null },
                streams = streams,
                quality = o.optString("quality").ifBlank { null },
                featured = o.optBoolean("featured", false),
                verifiedAt = o.optString("verified_at").ifBlank { null },
                geo = o.optString("geo").ifBlank { null },
            )
        }
        return Parsed(list.distinctBy { it.id }, root.optString("updated").ifBlank { null })
    }

    private val attrRegex = Regex("""([a-zA-Z0-9\-]+)="([^"]*)"""")

    private fun parseM3u(text: String): List<Channel> {
        val result = ArrayList<Channel>()
        var pendingAttrs: Map<String, String> = emptyMap()
        var pendingName: String? = null
        var referrer: String? = null
        var ua: String? = null
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    pendingAttrs = attrRegex.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    pendingName = line.substringAfterLast(",", "").trim().ifBlank { null }
                    referrer = null; ua = null
                }
                line.startsWith("#EXTVLCOPT:http-referrer=", true) -> referrer = line.substringAfter("=").trim()
                line.startsWith("#EXTVLCOPT:http-user-agent=", true) -> ua = line.substringAfter("=").trim()
                line.isNotEmpty() && !line.startsWith("#") && pendingName != null -> {
                    val attrs = pendingAttrs
                    val rawCountry = (attrs["tvg-country"]?.ifBlank { null }
                        ?: attrs["tvg-id"]?.substringAfterLast('.', "")?.substringBefore('@')).orEmpty()
                    val country = if (rawCountry.length < 2) "INT"
                    else rawCountry.take(2).uppercase().let { if (it == "UK") "GB" else it }
                    val name = pendingName!!
                    result += Channel(
                        id = attrs["tvg-id"]?.ifBlank { null } ?: "m3u_${result.size}_$name",
                        name = name,
                        country = country,
                        group = Catalog.groupForCountry(country),
                        category = normalizeCategory(attrs["group-title"] ?: ""),
                        logo = attrs["tvg-logo"]?.ifBlank { null },
                        streams = listOf(StreamSource(line, referrer, ua)),
                    )
                    pendingName = null
                }
            }
        }
        return result.distinctBy { it.id }
    }

    fun normalizeCategory(raw: String): String {
        val r = raw.lowercase()
        return when {
            r.isBlank() -> "general"
            r in setOf("news", "sports", "documentary", "music", "movies", "kids", "entertainment", "general") -> r
            "news" in r || "haber" in r -> "news"
            "sport" in r || "spor" in r -> "sports"
            "doc" in r || "belgesel" in r -> "documentary"
            "music" in r || "müzik" in r || "muzik" in r -> "music"
            "movie" in r || "film" in r || "sinema" in r || "cinema" in r -> "movies"
            "kid" in r || "child" in r || "çocuk" in r || "cocuk" in r || "animation" in r -> "kids"
            "entertain" in r || "eğlence" in r || "comedy" in r || "series" in r || "lifestyle" in r -> "entertainment"
            else -> "general"
        }
    }
}
