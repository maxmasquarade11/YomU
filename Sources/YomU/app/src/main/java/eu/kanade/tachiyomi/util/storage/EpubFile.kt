package eu.kanade.tachiyomi.util.storage

import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/**
 * Fills manga and chapter metadata using this epub file's metadata.
 */
fun EpubFile.fillMetadata(chapter: SChapter, manga: SManga) {
    val ref = getPackageHref()
    val doc = getPackageDocument(ref)

    val title = doc.getElementsByTag("dc:title").first()
    val publisher = doc.getElementsByTag("dc:publisher").first()
    val creator = doc.getElementsByTag("dc:creator").first()
    val description = doc.getElementsByTag("dc:description").first()
    var date = doc.getElementsByTag("dc:date").first()
    if (date == null) {
        date = doc.select("meta[property=dcterms:modified]").first()
    }

    creator?.text()?.let { manga.author = it }
    description?.text()?.let { manga.description = it}

    title?.text()?.let { chapter.name = it }

    if (publisher != null) {
        chapter.scanlator = publisher.text()
    } else if (creator != null) {
        chapter.scanlator = creator.text()
    }

    if (date != null) {
        val rawDate = date.text().trim()
        try {
            val epochMillis = try {
                Instant.parse(rawDate).toEpochMilli()
            } catch (_: DateTimeParseException) {
                OffsetDateTime.parse(rawDate).toInstant().toEpochMilli()
            }
            chapter.date_upload = epochMillis
        } catch (_: DateTimeParseException) {
            // Unrecognized EPUB date format; leave default date_upload unchanged.
        }
    }
}
