package com.looi.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MusicTrack(val uri: Uri, val title: String)

class MusicController(private val context: Context) {
    private var player: MediaPlayer? = null
    private var preparedIndex = -1

    private val _tracks = MutableStateFlow<List<MusicTrack>>(emptyList())
    val tracks: StateFlow<List<MusicTrack>> = _tracks.asStateFlow()

    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing.asStateFlow()

    private val _currentIndex = MutableStateFlow(-1)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _title = MutableStateFlow("")
    val title: StateFlow<String> = _title.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun setUris(uris: List<Uri>) {
        releasePlayer()
        val list = uris.filter { it.toString().isNotBlank() }.mapIndexed { index, uri ->
            MusicTrack(uri, resolveTitle(uri) ?: "Música ${index + 1}")
        }
        _tracks.value = list
        _currentIndex.value = -1
        _title.value = ""
        _error.value = null
        if (list.isNotEmpty()) playAt(0)
    }

    private fun resolveTitle(uri: Uri): String? {
        val fromProvider = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        val raw = fromProvider?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: return null
        return raw.removeSuffix(".mp3").removeSuffix(".m4a").removeSuffix(".ogg").removeSuffix(".wav").take(80)
    }

    private fun releasePlayer() {
        val p = player
        player = null
        _playing.value = false
        if (p != null) {
            runCatching { p.setOnCompletionListener(null) }
            runCatching { p.setOnErrorListener(null) }
            runCatching { if (p.isPlaying) p.stop() }
            runCatching { p.reset() }
            runCatching { p.release() }
        }
    }

    private fun playAt(index: Int) {
        val list = _tracks.value
        if (list.isEmpty()) return
        val safeIndex = ((index % list.size) + list.size) % list.size
        val track = list[safeIndex]
        releasePlayer()
        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            val afd = context.contentResolver.openAssetFileDescriptor(track.uri, "r")
                ?: throw IllegalStateException("Arquivo indisponível")
            afd.use { desc ->
                mp.setDataSource(desc.fileDescriptor, desc.startOffset, desc.length)
                mp.prepare()
            }
            mp.setOnCompletionListener {
                val current = _currentIndex.value
                try {
                    playAt(current + 1)
                } catch (_: Exception) {
                    releasePlayer()
                }
            }
            mp.setOnErrorListener { _, _, _ ->
                _error.value = "Não consegui continuar tocando ${track.title}."
                releasePlayer()
                true
            }
            mp.start()
            player = mp
            preparedIndex = safeIndex
            _currentIndex.value = safeIndex
            _title.value = track.title
            _playing.value = true
        } catch (e: Exception) {
            _error.value = "Não consegui tocar ${track.title}: ${e.message ?: "formato não suportado"}"
            releasePlayer()
            _currentIndex.value = safeIndex
            _title.value = track.title
        }
    }

    fun play() {
        val p = player
        if (p != null) {
            if (!_playing.value) {
                runCatching {
                    p.start()
                    _playing.value = true
                }.onFailure { _error.value = "Não consegui retomar a música." }
            }
            return
        }
        val list = _tracks.value
        if (list.isEmpty()) {
            _error.value = "Nenhuma música escolhida. Use \"Escolher\" no painel Música."
            return
        }
        val index = if (preparedIndex in list.indices) preparedIndex else 0
        playAt(index)
    }

    fun pause() {
        val p = player ?: return
        runCatching {
            if (p.isPlaying) p.pause()
            _playing.value = false
        }
    }

    fun toggle() {
        if (_playing.value) pause() else play()
    }

    fun next() {
        if (_tracks.value.isEmpty()) return
        playAt(_currentIndex.value + 1)
    }

    fun previous() {
        if (_tracks.value.isEmpty()) return
        playAt(_currentIndex.value - 1)
    }

    fun stop() {
        releasePlayer()
        _playing.value = false
        _currentIndex.value = -1
        _title.value = ""
    }

    fun clearError() {
        _error.value = null
    }
}
