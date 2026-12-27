package com.pureplay.app

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.*
import androidx.media3.session.MediaController
import com.pureplay.engine.*
import com.pureplay.player.*
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

@Suppress("DEPRECATION")
private fun certificate(context: Context): String {
    val data = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
    val bytes = data.signatures?.firstOrNull()?.toByteArray() ?: return ""
    return MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02X".format(it) }
}

class Library(private val app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("pureplay",Context.MODE_PRIVATE)
    private val cert = certificate(app)
    var catalog by mutableStateOf(YouTube(BuildConfig.YOUTUBE_KEY,null,cert))
        private set
    var theme by mutableStateOf(prefs.getString("theme","Dark")!!)
    var accent by mutableIntStateOf(prefs.getInt("accent",0xff52f2c0.toInt()))
    var filters by mutableStateOf(prefs.getStringSet("features", emptySet())!!.toSet())
    var endpoint by mutableStateOf(prefs.getString("endpoint",BuildConfig.UPDATE_URL)!!)
    var music by mutableStateOf(prefs.getBoolean("music",false))
    var history by mutableStateOf(read("history"))
    var saved by mutableStateOf(read("saved"))
    var files by mutableStateOf(read("files"))
    var current by mutableStateOf<Entry?>(null)
    var queue by mutableStateOf(listOf<Entry>())
    var expanded by mutableStateOf(false)
    var fullscreen by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var browserUrl by mutableStateOf<String?>(null)
    val preferOfficial get() = "official" in filters
    var player by mutableStateOf<MediaController?>(null)
    var playing by mutableStateOf(false)
    var authWanted get() = prefs.getBoolean("connected",false)
        set(value) { prefs.edit().putBoolean("connected",value).apply() }

    init {
        viewModelScope.launch {
            try {
                val p = connectPlayer(app)
                player = p
                p.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
                    override fun onPlayerError(error: PlaybackException) {
                        message = "Couldn’t play this file. Check the link, format or access permission."
                    }
                    override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                        val next = queue.find { it.id == item?.mediaId && !it.youtube } ?: return
                        if (current?.youtube == false) { current = next; record(next) }
                    }
                })
                val active = p.currentMediaItem
                if (active != null) {
                    val restored = (files + history).distinctBy { it.id }
                    queue = (0 until p.mediaItemCount).mapNotNull { i -> restored.find { it.id == p.getMediaItemAt(i).mediaId } }
                    current = queue.find { it.id == active.mediaId }
                    playing = p.isPlaying
                }
            } catch (_: Exception) { message = "Couldn’t connect to the media service." }
        }
        refreshDownloads()
    }
    override fun onCleared() { player?.release() }

    fun session(token: String?) {
        catalog = YouTube(BuildConfig.YOUTUBE_KEY, token, cert)
        authWanted = token != null
        if (token == null) {
            clearHistory()
            saved = save("saved",saved.filterNot { it.youtube })
            close()
        }
    }

    fun persist() {
        prefs.edit().putString("theme",theme).putInt("accent",accent)
            .putString("endpoint",endpoint).putStringSet("features",filters)
            .putBoolean("music",music).apply()
    }
    private fun read(name: String): List<Entry> = runCatching {
        val arr = JSONArray(prefs.getString(name, "[]"))
        List(arr.length()) { Entry.parse(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun save(name: String, list: List<Entry>): List<Entry> {
        prefs.edit().putString(name, JSONArray(list.map { it.json() }).toString()).apply()
        return list
    }
    fun favorite(item: Entry) {
        saved = save("saved", if (saved.any { it.id == item.id }) saved.filterNot { it.id == item.id } else listOf(item) + saved)
    }
    fun clearHistory() { history = save("history", emptyList()) }
    private fun record(item: Entry) {
        if ("incognito" !in filters)
            history = save("history",(listOf(item) + history).distinctBy { it.id }.take(80))
    }

    fun browseYouTube(url: String) {
        player?.pause()
        if (preferOfficial && app.officialYouTube(url)) return
        browserUrl = url
    }

    fun open(item: Entry, all: List<Entry>, expand: Boolean = true) {
        if (!item.playable) return
        if (item.youtube && (preferOfficial || !item.embeddable)) {
            record(item)
            browseYouTube(videoUrl(item))
            return
        }
        val p = player
        if (!item.youtube && p == null) { message = "Player is still connecting. Try again."; return }
        queue = (all + item).filter { it.playable && it.youtube == item.youtube }.distinctBy { it.id }
        current = item
        expanded = expand
        if (item.youtube) {
            p?.stop()
            p?.clearMediaItems()
        } else {
            val media = queue.map { track ->
                val metadata = MediaMetadata.Builder().setTitle(track.title).setArtist(track.author).setAlbumTitle(track.album)
                if (track.image.isNotBlank()) metadata.setArtworkUri(Uri.parse(track.image))
                MediaItem.Builder().setMediaId(track.id).setUri(track.offline.ifBlank { track.id })
                    .setMediaMetadata(metadata.build()).build()
            }
            p!!.setMediaItems(media,queue.indexOfFirst { it.id == item.id },0)
            p.prepare()
            p.play()
        }
        record(item)
    }

    fun close() {
        player?.stop()
        player?.clearMediaItems()
        current = null
        queue = emptyList()
        expanded = false
        fullscreen = false
    }

    fun import(uri: Uri) = viewModelScope.launch {
        runCatching {
            val file = withContext(Dispatchers.IO) {
                val resolver = app.contentResolver
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val title = resolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                } ?: "My media"
                val kind = if (resolver.getType(uri)?.startsWith("audio/") == true) "audio" else "local"
                val m = MediaMetadataRetriever()
                try {
                    m.setDataSource(app,uri)
                    Entry(uri.toString(),m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: title,
                        m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: "On this device", duration = clock((m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0)/1000),
                        kind = kind,album = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty())
                } finally { m.release() }
            }
            add(file)
        }.onFailure { message = "Couldn’t import this file. Choose a local audio or video file." }
    }
    fun add(item: Entry) { files = save("files", (listOf(item) + files).distinctBy { it.id }) }
    fun remove(item: Entry) {
        if (current?.id == item.id) close()
        files = save("files", files.filterNot { it.id == item.id })
        history = save("history", history.filterNot { it.id == item.id })
        saved = save("saved", saved.filterNot { it.id == item.id })
        if (item.offline.isNotEmpty()) runCatching {
            val file = java.io.File(Uri.parse(item.offline).path!!)
            if (file.canonicalFile.parentFile == app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.canonicalFile)
                file.delete()
        }
    }

    private val manager get() = app.getSystemService(DownloadManager::class.java)
    fun download(item: Entry) {
        require(item.id.startsWith("https://") && !item.youtube)
        val name = UUID.randomUUID().toString() + "." + Uri.parse(item.id).lastPathSegment.orEmpty()
            .substringAfterLast('.', "bin").takeIf { it.matches(Regex("[A-Za-z0-9]{2,5}")) }.orEmpty()
        val dir = app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return
        val target = Uri.fromFile(java.io.File(dir,name))
        val id = manager.enqueue(DownloadManager.Request(Uri.parse(item.id)).setTitle(item.title)
            .setDestinationInExternalFilesDir(app,Environment.DIRECTORY_DOWNLOADS,name)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED))
        prefs.edit().putString("pending-$id",item.copy(offline = target.toString()).json().toString()).apply()
        message = "Downloading to this device"
        refreshDownloads()
    }
    private var observer: Job? = null
    fun refreshDownloads() {
        if (observer?.isActive == true) return
        observer = viewModelScope.launch {
            while (isActive) {
                val jobs = prefs.all.keys.filter { it.startsWith("pending-") }
                if (jobs.isEmpty()) break
                jobs.forEach { key ->
                    val id = key.substringAfter("-").toLong()
                    val status = withContext(Dispatchers.IO) {
                        manager.query(DownloadManager.Query().setFilterById(id))?.use {
                            if (it.moveToFirst()) it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) else null
                        }
                    }
                    if (status == null || status == DownloadManager.STATUS_FAILED || status == DownloadManager.STATUS_SUCCESSFUL) {
                        if (status == DownloadManager.STATUS_SUCCESSFUL) {
                            add(Entry.parse(JSONObject(prefs.getString(key,null)!!)))
                            message = "Saved in Downloads"
                        } else message = "Download failed. Check the source and available storage."
                        prefs.edit().remove(key).apply()
                    }
                }
                delay(3000)
            }
        }
    }
}
