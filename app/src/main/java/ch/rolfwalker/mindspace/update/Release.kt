package ch.rolfwalker.mindspace.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A published version of the app. */
data class Release(val name: String, val code: Long, val url: String, val size: Long)

@Serializable
private data class GithubAsset(val name: String, val browser_download_url: String, val size: Long = 0)

@Serializable
private data class GithubRelease(val assets: List<GithubAsset> = emptyList())

private val lenient = Json { ignoreUnknownKeys = true }

/** The APK is called androidMindSpace-<version>-<versionCode>.apk; other assets (icon.png) do not match. */
private val apk = Regex("""androidMindSpace-([0-9.]+)-(\d+)\.apk""")

/** Reads GitHub's description of a release; null if it carries no app APK. */
fun parseRelease(json: String): Release? = lenient.decodeFromString<GithubRelease>(json).assets.firstNotNullOfOrNull { asset ->
    val match = apk.matchEntire(asset.name) ?: return@firstNotNullOfOrNull null
    if (!asset.browser_download_url.startsWith("https://github.com/")) return@firstNotNullOfOrNull null
    val code = match.groupValues[2].toLongOrNull() ?: return@firstNotNullOfOrNull null
    Release(match.groupValues[1], code, asset.browser_download_url, asset.size)
}
