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
    var searches by mutableStateOf(runCatching {
        val entries = JSONArray(prefs.getString("searches","[]"))
        List(entries.length()) { entries.getString(it) }
    }.getOrDefault(emptyList()))
        private set
    var followed by mutableStateOf(read("followed"))
        private set
    var liked by mutableStateOf(read("liked"))
        private set
    var disliked by mutableStateOf(read("disliked"))
        private set
    var saved by mutableStateOf(read("saved"))
    var files by mutableStateOf(read("files"))
    var current by mutableStateOf<Entry?>(null)
    var queue by mutableStateOf(listOf<Entry>())
    var expanded by mutableStateOf(false)
    var fullscreen by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    val preferOfficial get() = "official" in filters
    var player by mutableStateOf<MediaController?>(null)
    var playing by mutableStateOf(false)
    enum class Playback { LOCAL, LOADING, STREAM, UNAVAILABLE, EMBED }
    var playback by mutableStateOf(Playback.LOCAL)
        private set
    var streamAudio by mutableStateOf(false)
        private set
    private var musicQueue = false
    private var resolving: Job? = null
    private var prefetch: Job? = null
    private var buffering: Job? = null
    private var sponsorJob: Job? = null
    private var usingExtractor = false
    private var retryCount = 0
    private var resumeMs = 0L
    var retrying by mutableIntStateOf(0)
        private set
    val canMinimize get() = playback == Playback.STREAM || playback == Playback.LOCAL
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
                        if (playback == Playback.STREAM) {
                            retryStream(p.currentPosition)
                            return
                        }
                        message = "Couldn’t play this file. Check the link, format or access permission."
                    }
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playback != Playback.STREAM) return
                        if (playbackState == Player.STATE_BUFFERING) {
                            buffering?.cancel()
                            buffering = viewModelScope.launch {
                                delay(15000)
                                if (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING) retryStream(p.currentPosition)
                            }
                        }
                        if (playbackState == Player.STATE_READY) {
                            buffering?.cancel()
                            prepareNext(p)
                        }
                        if (playbackState == Player.STATE_ENDED && musicQueue) {
                            val index = queue.indexOfFirst { it.id == current?.id }
                            if (index >= 0) queue.getOrNull(index+1)?.let { next ->
                                open(next,queue,expanded,asMusic = true)
                            }
                        }
                    }
                    override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                        if (item == null || item.mediaId == current?.id) return
                        val next = queue.find { it.id == item.mediaId } ?: return
                        if (next.youtube && playback != Playback.STREAM) return
                        current = next
                        record(next)
                        if (next.youtube) {
                            retryCount = 0
                            resumeMs = 0L
                            prefetch?.cancel()
                            prefetch = null
                            streamAudio = item.mediaMetadata.extras?.getBoolean("audio") == true
                            usingExtractor = item.mediaMetadata.extras?.getBoolean("extractor") == true
                            watchSegments(next,p)
                            prepareNext(p)
                        }
                    }
                })
                val active = p.currentMediaItem
                if (active != null && current == null) {
                    val restored = (files + history).distinctBy { it.id }
                    queue = (0 until p.mediaItemCount).mapNotNull { i -> restored.find { it.id == p.getMediaItemAt(i).mediaId } }
                    current = queue.find { it.id == active.mediaId }
                    if (active.mediaMetadata.extras?.getBoolean("online") == true) {
                        playback = Playback.STREAM
                        streamAudio = active.mediaMetadata.extras?.getBoolean("audio") == true
                        musicQueue = active.mediaMetadata.extras?.getBoolean("music") == true
                        if (current == null) current = Entry.video(active.mediaId,
                            active.mediaMetadata.title.toString(),active.mediaMetadata.artist.toString())
                        current?.let { watchSegments(it,p) }
                    }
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
    fun follow(channel: Entry) {
        val removing = followed.any { it.id == channel.id }
        followed = save("followed", if (removing) followed.filterNot { it.id == channel.id } else listOf(channel) + followed)
        message = if (removing) "Unsubscribed in PurePlay" else "Subscribed on this device in PurePlay"
    }
    fun react(item: Entry, positive: Boolean) {
        val remove = (if (positive) liked else disliked).any { it.id == item.id }
        fun updated(list: List<Entry>, add: Boolean) = if (add && !remove) listOf(item) + list
            else list.filterNot { it.id == item.id }
        liked = save("liked",updated(liked,positive))
        disliked = save("disliked",updated(disliked,!positive))
        message = when {
            remove -> "Reaction removed in PurePlay"
            positive -> "Added to Liked on this device"
            else -> "Disliked on this device"
        }
    }
    fun favorite(item: Entry) {
        saved = save("saved", if (saved.any { it.id == item.id }) saved.filterNot { it.id == item.id } else listOf(item) + saved)
    }
    private fun updateSearches(values: List<String>) {
        searches = values
        prefs.edit().putString("searches",JSONArray(values).toString()).apply()
    }
    fun rememberSearch(query: String) {
        if ("incognito" !in filters && canSuggest(query)) {
            updateSearches((listOf(query) + searches).distinctBy { it.lowercase() }.take(20))
        }
    }
    fun removeSearch(query: String) = updateSearches(searches - query)
    fun clearHistory() {
        history = save("history", emptyList())
        updateSearches(emptyList())
    }
    private fun record(item: Entry) {
        if ("incognito" !in filters)
            history = save("history",(listOf(item) + history).distinctBy { it.id }.take(80))
    }

    private fun cancelStream() {
        resolving?.cancel()
        prefetch?.cancel()
        buffering?.cancel()
        sponsorJob?.cancel()
        streamAudio = false
        playback = Playback.LOCAL
    }

    private fun retryStream(position: Long = 0L) {
        val item = current ?: return
        if (position > 0) resumeMs = position
        val tryExtractor = !usingExtractor || retryCount > 0
        cancelStream()
        player?.stop()
        player?.clearMediaItems()
        val wait = retryDelay(++retryCount)
        if (wait == null) {
            retrying = 0
            if ("allowGuestAds" in filters) playback = Playback.EMBED else streamUnavailable()
        } else {
            retrying = retryCount
            startStream(item,tryExtractor,wait)
        }
    }

    private fun streamUnavailable() {
        playback = Playback.UNAVAILABLE
        if (!expanded && current?.kind != "short") expanded = true
    }

    fun retryNative() {
        val item = current ?: return
        if (playback == Playback.UNAVAILABLE) {
            retryCount = 0
            startStream(item,true)
        }
    }

    fun allowEmbeddedPlayback() {
        if (playback == Playback.UNAVAILABLE && current?.embeddable == true) playback = Playback.EMBED
    }

    private fun startStream(item: Entry, extractor: Boolean, wait: Long = 0L) {
        playback = Playback.LOADING
        resolving = viewModelScope.launch {
            yield()
            if (wait > 0) delay(wait)
            val controller = player
            if (controller == null) {
                retryStream()
                return@launch
            }
            val extracted = if (extractor) catalog.extractedSource(item.id,musicQueue) else null
            val video = extracted ?: catalog.publicSource(item.id,musicQueue)
            ensureActive()
            if (video == null) {
                usingExtractor = false
                retryStream()
                return@launch
            }
            retrying = 0
            usingExtractor = extracted != null
            streamAudio = video.audioOnly
            val media = streamItem(item,video,usingExtractor)
            playback = Playback.STREAM
            if (resumeMs > 0 && item.duration != "LIVE") controller.setMediaItem(media,resumeMs)
            else controller.setMediaItem(media)
            controller.prepare()
            controller.play()
            watchSegments(item,controller)
        }
    }

    private fun streamItem(item: Entry, video: PublicVideo, extracted: Boolean): MediaItem {
        val extras = android.os.Bundle().apply {
            putBoolean("online",true)
            putBoolean("audio",video.audioOnly)
            putBoolean("extractor",extracted)
            putBoolean("music",musicQueue)
        }
        val metadata = MediaMetadata.Builder().setTitle(item.title).setArtist(item.author)
            .setArtworkUri(Uri.parse(item.image)).setExtras(extras).build()
        return MediaItem.Builder().setMediaId(item.id).setUri(video.url).withAudioTrack(video.audioUrl)
            .setMimeType(when {
                video.audioOnly -> MimeTypes.AUDIO_MP4
                video.hls -> MimeTypes.APPLICATION_M3U8
                else -> MimeTypes.VIDEO_MP4
            }).setMediaMetadata(metadata).build()
    }

    private fun prepareNext(controller: Player) {
        if (!musicQueue || controller.hasNextMediaItem() || prefetch?.isActive == true) return
        val index = queue.indexOfFirst { it.id == current?.id }
        if (index < 0) return
        val next = queue.getOrNull(index+1) ?: return
        prefetch = viewModelScope.launch {
            val extracted = catalog.extractedSource(next.id,true)
            val video = extracted ?: catalog.publicSource(next.id,true) ?: return@launch
            ensureActive()
            if (current?.id == queue.getOrNull(index)?.id && !controller.hasNextMediaItem() &&
                controller.playbackState != Player.STATE_ENDED) {
                controller.addMediaItem(streamItem(next,video,extracted != null))
            }
        }
    }

    private fun watchSegments(item: Entry, controller: Player) {
        sponsorJob?.cancel()
        if (filters.none { it in listOf("sponsor","intro","outro","selfpromo") }) return
        sponsorJob = viewModelScope.launch {
            val ranges = runCatching { catalog.segments(item.id) }.getOrDefault(emptyList())
            while (isActive && ranges.isNotEmpty()) {
                delay(400)
                if (!controller.isPlaying || !controller.isCurrentMediaItemSeekable) continue
                val time = controller.currentPosition / 1000.0
                ranges.firstOrNull { it.category in filters && time >= it.start && time < it.end }
                    ?.let { controller.seekTo((it.end * 1000).toLong()) }
            }
        }
    }

    fun open(item: Entry, all: List<Entry>, expand: Boolean = true, asMusic: Boolean = music) {
        if (!item.playable) return
        if (item.youtube && expand && preferOfficial && app.officialYouTube(videoUrl(item))) {
            player?.pause()
            record(item)
            return
        }
        val p = player
        if (!item.youtube && p == null) { message = "Player is still connecting. Try again."; return }
        cancelStream()
        musicQueue = asMusic
        retryCount = 0
        retrying = 0
        resumeMs = 0L
        usingExtractor = false
        queue = (all + item).filter { it.playable && it.youtube == item.youtube }.distinctBy { it.id }
            .map { if (asMusic && it.youtube) it.copy(musicTrack = true) else it }
        current = if (asMusic && item.youtube) item.copy(musicTrack = true) else item
        expanded = expand
        if (item.youtube) {
            p?.stop()
            p?.clearMediaItems()
            startStream(item,true)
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
        record(current ?: item)
    }

    fun close() {
        cancelStream()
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
