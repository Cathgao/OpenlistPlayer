package com.openlist.player.util

import com.google.gson.JsonElement
import com.openlist.player.data.model.Account
import com.openlist.player.data.model.FsGetData
import com.openlist.player.data.model.FsItem
import java.net.URLEncoder
import java.util.Locale

enum class MediaCategory {
    FOLDER,
    AUDIO,
    VIDEO,
    IMAGE,
    OTHER
}

object MediaTypeUtils {

    private val AUDIO_EXTENSIONS = setOf(
        "mp3", "flac", "wav", "aac", "m4a", "ogg", "opus", "alac",
        "wma", "ape", "aiff", "aif", "dsf", "dff", "mka", "weba",
        "mp2", "amr", "mid", "midi", "ac3", "dts", "eac3"
    )

    private val VIDEO_EXTENSIONS = setOf(
        "mp4", "mkv", "avi", "mov", "webm", "flv", "ts", "m2ts",
        "mts", "m4v", "wmv", "3gp", "rmvb", "rm", "mpg", "mpeg",
        "vob", "ogv", "f4v", "asf"
    )

    private val IMAGE_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif",
        "avif", "svg", "ico", "tiff", "tif"
    )

    fun categorize(item: FsItem): MediaCategory {
        if (item.isDir || item.type == 1) return MediaCategory.FOLDER
        val ext = item.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when {
            ext in AUDIO_EXTENSIONS -> MediaCategory.AUDIO
            ext in VIDEO_EXTENSIONS -> MediaCategory.VIDEO
            ext in IMAGE_EXTENSIONS -> MediaCategory.IMAGE
            item.type == 3 -> MediaCategory.AUDIO
            item.type == 2 -> MediaCategory.VIDEO
            item.type == 5 -> MediaCategory.IMAGE
            else -> MediaCategory.OTHER
        }
    }

    fun joinPath(parent: String, name: String): String {
        val cleanParent = if (parent.isBlank()) "/" else parent.trimEnd('/').ifEmpty { "/" }
        return if (cleanParent == "/") "/$name" else "$cleanParent/$name"
    }

    fun parentPath(path: String): String {
        val trimmed = path.trimEnd('/')
        if (trimmed.isEmpty() || trimmed == "/") return "/"
        val idx = trimmed.lastIndexOf('/')
        return if (idx <= 0) "/" else trimmed.substring(0, idx)
    }

    fun resolveUrl(account: Account, rawOrRelative: String?): String? {
        if (rawOrRelative.isNullOrBlank()) return null
        val trimmed = rawOrRelative.trim()
        return when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("//") -> {
                val scheme = if (account.normalizedBaseUrl().startsWith("https", ignoreCase = true)) "https:" else "http:"
                "$scheme$trimmed"
            }
            trimmed.startsWith("/") -> "${account.normalizedBaseUrl()}$trimmed"
            else -> "${account.normalizedBaseUrl()}/$trimmed"
        }
    }

    fun resolvePlayableUrl(account: Account, path: String, fsGet: FsGetData?, sign: String?): String {
        val direct = resolveUrl(account, fsGet?.rawUrl) ?: resolveUrl(account, fsGet?.url)
        if (!direct.isNullOrBlank()) return direct

        val encodedSegments = path.split("/")
            .filter { it.isNotEmpty() }
            .joinToString("/") { segment ->
                URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
            }
        val effectiveSign = fsGet?.sign ?: sign
        val base = "${account.normalizedBaseUrl()}/d/$encodedSegments"
        return if (!effectiveSign.isNullOrBlank()) "$base?sign=$effectiveSign" else base
    }

    fun extractHeaders(headerElement: JsonElement?): Map<String, String> {
        if (headerElement == null || !headerElement.isJsonObject) return emptyMap()
        val obj = headerElement.asJsonObject
        val result = mutableMapOf<String, String>()
        for ((key, value) in obj.entrySet()) {
            if (value.isJsonPrimitive) {
                result[key] = value.asString
            } else if (value.isJsonArray && value.asJsonArray.size() > 0) {
                result[key] = value.asJsonArray[0].asString
            }
        }
        return result
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var idx = 0
        while (value >= 1024.0 && idx < units.lastIndex) {
            value /= 1024.0
            idx++
        }
        return if (idx == 0) "${bytes} B" else String.format(Locale.US, "%.1f %s", value, units[idx])
    }

    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "00:00"
        val totalSeconds = ms / 1000L
        val seconds = totalSeconds % 60
        val minutes = (totalSeconds / 60) % 60
        val hours = totalSeconds / 3600
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}
