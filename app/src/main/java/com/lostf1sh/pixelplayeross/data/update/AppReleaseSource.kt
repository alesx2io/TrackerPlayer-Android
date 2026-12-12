package com.lostf1sh.pixelplayeross.data.update

import android.os.Build
import com.lostf1sh.pixelplayeross.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Looks up the newest published build of each channel. */
@Singleton
class AppReleaseSource @Inject constructor(
    baseClient: OkHttpClient,
) {
    private val client = baseClient.newBuilder()
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", "YePlayer/${BuildConfig.VERSION_NAME} ($PROJECT_URL)")
                    .build()
            )
        }
        .build()

    /**
     * Ye Player: le build vengono pubblicate come release di alesx2io/TrackerPlayer, con l'APK
     * universale `TrackerPlayer-android-<versione>.apk`. Il canale non conta più.
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun latest(channel: UpdateChannel): AppRelease? = withContext(Dispatchers.IO) {
        parseLatestYeRelease(JSONArray(getBody(YE_RELEASES_API)))
    }

    private fun getJson(url: String): JSONObject = JSONObject(getBody(url))

    private fun getBody(url: String): String {
        val request = Request.Builder().url(url).header("Accept", "application/json").get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} from $url")
            return response.body.string()
        }
    }

    companion object {
        private const val PROJECT_URL = "https://github.com/alesx2io/TrackerPlayer"
        private const val YE_RELEASES_API =
            "https://api.github.com/repos/alesx2io/TrackerPlayer/releases?per_page=20"
        private val YE_APK = Regex("""^TrackerPlayer-android-(\d+(?:\.\d+)*)\.apk$""")

        /** Release più recente (per versione) che contiene un APK Android. */
        internal fun parseLatestYeRelease(releases: JSONArray): AppRelease? =
            (0 until releases.length())
                .mapNotNull { releases.optJSONObject(it) }
                .filter { !it.optBoolean("draft") && !it.optBoolean("prerelease") }
                .mapNotNull { release ->
                    val assets = release.optJSONArray("assets") ?: return@mapNotNull null
                    (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }.firstNotNullOfOrNull { asset ->
                        val version = YE_APK.matchEntire(asset.optString("name"))?.groupValues?.get(1)
                            ?: return@firstNotNullOfOrNull null
                        val url = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                            ?: return@firstNotNullOfOrNull null
                        AppRelease(
                            channel = UpdateChannel.STABLE,
                            versionName = version,
                            versionCode = null,
                            apkUrl = url,
                            apkSizeBytes = asset.optLong("size", -1L).takeIf { it > 0 },
                            pageUrl = release.optString("html_url").ifBlank { "$PROJECT_URL/releases" },
                        )
                    }
                }
                .maxWithOrNull { a, b -> compareYeVersions(a.versionName, b.versionName) }

        /** Confronta "1.3.10" e "1.3.2" numero per numero. */
        internal fun compareYeVersions(a: String, b: String): Int {
            val x = a.split('.', '-').map { it.toIntOrNull() ?: 0 }
            val y = b.split('.', '-').map { it.toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(x.size, y.size)) {
                val c = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
                if (c != 0) return c
            }
            return 0
        }

        /** Release applicationId; debug builds add a suffix but should still see real releases. */
        internal const val PUBLISHED_PACKAGE = "com.yeplayer.app"
        private const val FDROID_API = "https://f-droid.org/api/v1/packages"
        private const val FDROID_REPO = "https://f-droid.org/repo"
        private const val GITHUB_RELEASES_API =
            "https://api.github.com/repos/PixelPlayerHQ/PixelPlayerOSS/releases?per_page=30"

        fun fdroidPageUrl(packageName: String) = "https://f-droid.org/packages/$packageName/"

        /** F-Droid's suggested build; F-Droid publishes one universal APK per version code. */
        internal fun parseFdroidPackage(json: JSONObject, packageName: String): AppRelease? {
            val packages = json.optJSONArray("packages") ?: return null
            val versions = (0 until packages.length()).mapNotNull { packages.optJSONObject(it) }
            val suggestedCode = json.optLong("suggestedVersionCode", -1L)
            val chosen = versions.firstOrNull { it.optLong("versionCode", -1L) == suggestedCode }
                ?: versions.maxByOrNull { it.optLong("versionCode", -1L) }
                ?: return null
            val versionCode = chosen.optLong("versionCode", -1L).takeIf { it > 0 } ?: return null
            val versionName = chosen.optString("versionName").takeIf { it.isNotBlank() } ?: return null
            return AppRelease(
                channel = UpdateChannel.STABLE,
                versionName = versionName,
                versionCode = versionCode,
                apkUrl = "$FDROID_REPO/${packageName}_$versionCode.apk",
                apkSizeBytes = null,
                pageUrl = fdroidPageUrl(packageName),
            )
        }

        /**
         * Newest alpha prerelease with an APK for one of [supportedAbis] (in device preference
         * order). Alpha workflow assets are named `PixelPlayerOSS-<version>-<abi>.apk`.
         */
        internal fun parseLatestAlpha(releases: JSONArray, supportedAbis: List<String>): AppRelease? {
            return (0 until releases.length())
                .mapNotNull { releases.optJSONObject(it) }
                .filter { it.optBoolean("prerelease") && !it.optBoolean("draft") }
                .mapNotNull { release ->
                    val tag = release.optString("tag_name")
                    val version = AlphaVersion.parse(tag) ?: return@mapNotNull null
                    val asset = pickAsset(release.optJSONArray("assets"), supportedAbis) ?: return@mapNotNull null
                    version to AppRelease(
                        channel = UpdateChannel.ALPHA,
                        versionName = tag.removePrefix("v"),
                        versionCode = null,
                        apkUrl = asset.optString("browser_download_url"),
                        apkSizeBytes = asset.optLong("size", -1L).takeIf { it > 0 },
                        pageUrl = release.optString("html_url").ifBlank { "$PROJECT_URL/releases/tag/$tag" },
                    )
                }
                .maxByOrNull { (version, _) -> version }
                ?.second
        }

        private fun pickAsset(assets: JSONArray?, supportedAbis: List<String>): JSONObject? {
            if (assets == null) return null
            val apks = (0 until assets.length())
                .mapNotNull { assets.optJSONObject(it) }
                .filter {
                    it.optString("name").endsWith(".apk") && it.optString("browser_download_url").isNotBlank()
                }
            return supportedAbis.firstNotNullOfOrNull { abi ->
                apks.firstOrNull { it.optString("name").endsWith("-$abi.apk") }
            }
        }
    }
}
