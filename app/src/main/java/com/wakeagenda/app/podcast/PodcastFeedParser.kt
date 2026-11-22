package com.wakeagenda.app.podcast

import java.io.StringReader
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

/**
 * Lee el RSS de un pódcast (RSS 2.0 con las etiquetas de iTunes): título, audio, fecha, duración, resumen e imagen de
 * cada episodio. Solo cuenta lo que trae audio. Lógica pura (SAX de Java), comprobable sin Android.
 */
object PodcastFeedParser {

    fun parse(xml: String): List<PodcastEpisode> {
        val handler = Handler()
        val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = false }
        // Sin entidades externas (seguridad); si el analizador no admite la opción, se sigue sin ella.
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        factory.newSAXParser().parse(InputSource(StringReader(xml.trimStart('﻿', ' ', '\n', '\r', '\t'))), handler)
        val channelImage = handler.channelImage
        return handler.items
            .mapNotNull { it.build(channelImage) }
            .distinctBy { it.audioUrl }
            .sortedByDescending { it.publishedMillis ?: Long.MIN_VALUE }
    }

    private class Item {
        var title = StringBuilder()
        var guid = StringBuilder()
        var audio: String? = null
        var pubDate = StringBuilder()
        var duration = StringBuilder()
        var summary = StringBuilder()
        var description = StringBuilder()
        var image: String? = null

        fun build(channelImage: String?): PodcastEpisode? {
            val url = audio ?: return null
            val name = title.toString().trim().ifBlank { return null }
            val text = cleanText(summary.toString().ifBlank { description.toString() })
            return PodcastEpisode(
                guid = guid.toString().trim().ifBlank { url },
                title = name,
                audioUrl = url,
                publishedMillis = parseDate(pubDate.toString()),
                durationSeconds = parseDuration(duration.toString()),
                description = text,
                imageUrl = image ?: channelImage,
            )
        }
    }

    private class Handler : DefaultHandler() {
        val items = ArrayList<Item>()
        var channelImage: String? = null
        private var item: Item? = null
        private var target: StringBuilder? = null
        private var depth = 0
        private var inImageTag = false
        private val channelImageText = StringBuilder()

        override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
            depth++
            val tag = qName.lowercase(Locale.ROOT)
            val current = item
            if (tag == "item" || tag == "entry") {
                item = Item()
                target = null
                return
            }
            if (current == null) {
                // Imagen del programa: <itunes:image href="…"/> o <image><url>…</url></image>.
                when (tag) {
                    "itunes:image" -> if (channelImage == null) channelImage = attributes.getValue("href")?.takeIf { it.startsWith("http") }
                    "image" -> inImageTag = true
                    "url" -> if (inImageTag) { channelImageText.setLength(0); target = channelImageText }
                }
                return
            }
            target = when (tag) {
                "title" -> current.title.also { it.setLength(0) }
                "guid" -> current.guid
                "pubdate", "published" -> current.pubDate
                "itunes:duration" -> current.duration
                "itunes:summary" -> current.summary
                "description", "content:encoded" -> if (current.description.isEmpty()) current.description else null
                else -> null
            }
            when (tag) {
                "enclosure" -> {
                    val type = attributes.getValue("type").orEmpty()
                    val url = attributes.getValue("url")
                    if (url != null && current.audio == null && (type.isBlank() || type.startsWith("audio") || type.startsWith("video/mp4") || looksLikeAudio(url))) {
                        current.audio = url.trim()
                    }
                }
                "itunes:image" -> attributes.getValue("href")?.takeIf { it.startsWith("http") }?.let { current.image = it }
                "media:content" -> {
                    val url = attributes.getValue("url")
                    val medium = attributes.getValue("medium").orEmpty() + attributes.getValue("type").orEmpty()
                    if (url != null && current.audio == null && medium.contains("audio")) current.audio = url.trim()
                }
            }
        }

        override fun endElement(uri: String?, localName: String?, qName: String) {
            depth--
            val tag = qName.lowercase(Locale.ROOT)
            if (tag == "item" || tag == "entry") {
                item?.let { items += it }
                item = null
            }
            if (item == null) {
                if (tag == "url" && inImageTag && channelImage == null) {
                    channelImage = channelImageText.toString().trim().takeIf { it.startsWith("http") }
                }
                if (tag == "image") inImageTag = false
            }
            target = null
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            target?.append(ch, start, length)
        }
    }

    private fun looksLikeAudio(url: String): Boolean =
        Regex("""\.(mp3|m4a|aac|ogg|opus|wav)(\?|$)""", RegexOption.IGNORE_CASE).containsMatchIn(url)

    /** «1:02:03» → 3723, «45:10» → 2710, «3600» → 3600; null si no se entiende. */
    fun parseDuration(text: String): Int? {
        val t = text.trim()
        if (t.isEmpty()) return null
        if (':' in t) {
            val parts = t.split(':').map { it.trim().toDoubleOrNull() ?: return null }
            var total = 0.0
            parts.forEach { total = total * 60 + it }
            return total.toInt().takeIf { it > 0 }
        }
        return t.toDoubleOrNull()?.toInt()?.takeIf { it > 0 }
    }

    private val dateFormats = listOf(
        DateTimeFormatter.RFC_1123_DATE_TIME,
        DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm:ss zzz", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("EEE, d MMM yyyy HH:mm zzz", Locale.ENGLISH),
        DateTimeFormatter.ofPattern("d MMM yyyy HH:mm:ss Z", Locale.ENGLISH),
        DateTimeFormatter.ISO_OFFSET_DATE_TIME,
    )

    /** Fecha del RSS («Tue, 18 Nov 2026 06:00:00 +0000», también «PST», «GMT» o ISO) en milisegundos; null si no se entiende. */
    fun parseDate(text: String): Long? {
        val t = text.trim().replace(Regex("""\s+"""), " ")
        if (t.isEmpty()) return null
        for (f in dateFormats) {
            runCatching { return ZonedDateTime.parse(t, f).toInstant().toEpochMilli() }
        }
        return null
    }

    /** Resumen legible: sin etiquetas HTML, sin entidades y con los espacios colapsados. */
    fun cleanText(html: String): String = html
        .replace(Regex("""(?i)<br\s*/?>|</p>"""), "\n")
        .replace(Regex("""<[^>]+>"""), " ")
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        .replace(Regex("""&#(\d+);""")) { m -> m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: "" }
        .replace(Regex("""[ \t ]+"""), " ")
        .replace(Regex("""\s*\n\s*"""), "\n")
        .replace(Regex("""\n{2,}"""), "\n")
        .trim()
}
