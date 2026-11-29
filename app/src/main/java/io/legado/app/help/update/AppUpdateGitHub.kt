package io.legado.app.help.update

import androidx.annotation.Keep
import io.legado.app.BuildConfig
import io.legado.app.R
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.http.newCallResponse
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.http.text
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import kotlinx.coroutines.CoroutineScope
import splitties.init.appCtx

@Keep
object AppUpdateGitHub : AppUpdate.AppUpdateInterface {

    private suspend fun getLatestRelease(): GithubRelease? {
        return okHttpClient.newCallResponse {
            url("https://api.github.com/repos/Hoixg/yejian-reader/releases/latest")
        }.use { response ->
            if (response.code == 404) return@use null
            if (!response.isSuccessful) {
                throw NoStackTraceException("获取新版本出错(${response.code})")
            }
            GSON.fromJsonObject<GithubRelease>(response.body.text()).getOrElse {
                throw NoStackTraceException("获取新版本出错 " + it.localizedMessage)
            }
        }
    }

    override fun check(
        scope: CoroutineScope,
    ): Coroutine<AppUpdate.UpdateInfo> {
        return Coroutine.async(scope) {
            val release = getLatestRelease() ?: throw noUpdate()
            val version = release.tagName?.removePrefix("v") ?: throw noUpdate()
            if (!isNewerVersion(version, BuildConfig.VERSION_NAME)) throw noUpdate()
            val fileName = "yejian_${BuildConfig.BUILD_TYPE}_${version}.apk"
            val asset = release.assets?.firstOrNull { it.name == fileName && it.state == "uploaded" }
                ?: throw noUpdate()
            AppUpdate.UpdateInfo(version, release.body.orEmpty(), asset.apkUrl, asset.name)
        }.timeout(10000)
    }

    private fun noUpdate() = NoStackTraceException(appCtx.getString(R.string.yejian_no_app_update))
}

private val versionPattern = Regex("""(\d+)\.(\d+)\.(\d+)""")

private fun parseVersion(version: String): List<Int>? =
    versionPattern.matchEntire(version)?.groupValues?.drop(1)
        ?.map { it.toIntOrNull() ?: return null }

internal fun isNewerVersion(candidate: String, installed: String): Boolean {
    val candidateParts = parseVersion(candidate) ?: return false
    val installedParts = parseVersion(installed) ?: return false
    return compareValuesBy(candidateParts, installedParts, { it[0] }, { it[1] }, { it[2] }) > 0
}
