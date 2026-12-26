package com.pureplay.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject

data class Release(val code: Int,val name: String,val date: String,val changelog: String,
    val forced: Boolean,val url: String,val hash: String) {
    companion object {
        fun parse(text: String, arm: Boolean): Release {
            val json = JSONObject(text)
            val variant = if (arm) json.optJSONObject("arm64") ?: json else json
            val url = variant.getString("apkUrl").toHttpUrl()
            require(url.isHttps && url.username.isEmpty() && url.password.isEmpty())
            val hash = variant.getString("sha256").lowercase()
            require(Regex("[a-f0-9]{64}").matches(hash)) { "Invalid APK checksum" }
            return Release(json.getInt("versionCode"),json.getString("versionName"),json.optString("releaseDate"),
                json.getString("changelog"),json.optBoolean("forceUpdate"),url.toString(),hash)
        }
    }
}

class Updates(private val context: Context) {
    private val http = OkHttpClient.Builder().followSslRedirects(false)
        .readTimeout(40,TimeUnit.SECONDS).build()
    private fun request(url: String): Response {
        require(url.toHttpUrl().isHttps)
        return http.newCall(Request.Builder().url(url).header("Cache-Control","no-cache").build()).execute().also {
            if (!it.isSuccessful) { it.close(); error("Server returned ${it.code}") }
        }
    }
    suspend fun check(endpoint: String, installed: Int) = withContext(Dispatchers.IO) {
        request(endpoint).use {
            val bytes = requireNotNull(it.body).byteStream()
            val text = bytes.bufferedReader().use { reader ->
                val result = StringBuilder()
                val buf = CharArray(4096)
                while (true) {
                    val n = reader.read(buf)
                    if (n == -1) break
                    result.append(buf,0,n)
                    require(result.length <= 65536)
                }
                result.toString()
            }
            Release.parse(text, Build.SUPPORTED_ABIS.firstOrNull() == "arm64-v8a").takeIf { r -> r.code > installed }
        }
    }

    suspend fun download(release: Release, progress: (Float?) -> Unit) = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir,"updates").apply { mkdirs() }
        val target = File(dir,"PurePlay.apk")
        val temp = File.createTempFile("update-", ".part", dir)
        try {
            request(release.url).use { response ->
                val body = requireNotNull(response.body)
                val length = body.contentLength()
                val digest = MessageDigest.getInstance("SHA-256")
                var total = 0L
                var percent = -1
                val input = body.byteStream()
                val buf = ByteArray(65536)
                temp.outputStream().buffered().use { output ->
                    while (true) {
                        ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        require(total <= 512L * 1024 * 1024) { "Update exceeds size limit" }
                        digest.update(buf,0,n)
                        output.write(buf,0,n)
                        val next = if (length > 0) (100L * total / length).toInt() else 0
                        if (next != percent) {
                            percent = next
                            withContext(Dispatchers.Main) { progress(if (length > 0) next/100f else null) }
                        }
                    }
                }
                check(digest.digest().joinToString("") { "%02x".format(it) } == release.hash) { "Checksum mismatch" }
            }
            check(temp.renameTo(target)) { "Couldn’t store update" }
            try { verify(target,release) } catch (e: Exception) { target.delete(); throw e }
            target
        } finally { temp.delete() }
    }

    @Suppress("DEPRECATION")
    private fun verify(file: File, release: Release) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val installed = pm.getPackageInfo(context.packageName,flags)
        val apk = requireNotNull(pm.getPackageArchiveInfo(file.absolutePath,flags)) { "Invalid APK" }
        fun PackageInfo.signers() = if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners?.toSet() else signatures?.toSet()
        fun PackageInfo.code() = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()
        require(apk.packageName == context.packageName && apk.code() == release.code.toLong() && apk.code() > installed.code()) {
            "Package or version mismatch"
        }
        require(!installed.signers().isNullOrEmpty() && installed.signers() == apk.signers()) { "Unexpected signing key" }
    }

    fun canInstall() = context.packageManager.canRequestPackageInstalls()
    fun permission() = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:${context.packageName}"))
    @Suppress("DEPRECATION")
    fun installer(file: File): Intent {
        val uri = FileProvider.getUriForFile(context,context.packageName+".updates",file)
        return Intent(Intent.ACTION_INSTALL_PACKAGE,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
