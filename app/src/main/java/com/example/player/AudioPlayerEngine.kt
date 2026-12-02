package com.example.player

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import com.example.data.model.AudioQuality
import com.example.data.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.sin

enum class RepeatMode {
    OFF,
    ALL,
    ONE
}

enum class EqualizerPreset(val title: String, val bassGain: Float, val midGain: Float, val trebleGain: Float) {
    BALANCED("Hi-Fi Flat", 1.0f, 1.0f, 1.0f),
    BASS_BOOST("Dynamic Bass Boost", 1.6f, 0.9f, 0.8f),
    VOCAL_CLARITY("Vocal Acoustic", 0.8f, 1.5f, 1.2f),
    CLUB_EDM("Club & Electronic", 1.5f, 1.0f, 1.4f),
    NIGHT_LOFI("Warm Lofi Tape", 1.2f, 0.8f, 0.7f)
}

class AudioPlayerEngine(
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
) {

    companion object {
        @Volatile
        private var INSTANCE: AudioPlayerEngine? = null

        fun getInstance(): AudioPlayerEngine {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AudioPlayerEngine().also { INSTANCE = it }
            }
        }
    }

    private var audioTrack: AudioTrack? = null
    private var mediaPlayer: MediaPlayer? = null
    private var synthJob: Job? = null
    private var mediaPlayerJob: Job? = null
    private var playbackProgressJob: Job? = null
    private var visualizerJob: Job? = null
    private var isUsingMediaPlayer: Boolean = false
    @Volatile private var isPlayRequested: Boolean = false
    @Volatile private var pendingStartPositionMs: Long = 0L

    private val sampleRate = 44100
    private val bufferSize = AudioTrack.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_OUT_STEREO,
        AudioFormat.ENCODING_PCM_16BIT
    ).coerceAtLeast(4096)

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentTrack = MutableStateFlow<Track?>(null)
    val currentTrack: StateFlow<Track?> = _currentTrack.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(180_000L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _isShuffle = MutableStateFlow(false)
    val isShuffle: StateFlow<Boolean> = _isShuffle.asStateFlow()

    private val _repeatMode = MutableStateFlow(RepeatMode.ALL)
    val repeatMode: StateFlow<RepeatMode> = _repeatMode.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _currentQuality = MutableStateFlow(AudioQuality.LOSSLESS)
    val currentQuality: StateFlow<AudioQuality> = _currentQuality.asStateFlow()

    private val _equalizerPreset = MutableStateFlow(EqualizerPreset.BALANCED)
    val equalizerPreset: StateFlow<EqualizerPreset> = _equalizerPreset.asStateFlow()

    // 16-band spectrum visualizer amplitudes
    private val _visualizerFrequencies = MutableStateFlow(FloatArray(16) { 0.1f })
    val visualizerFrequencies: StateFlow<FloatArray> = _visualizerFrequencies.asStateFlow()

    private var playbackQueue = mutableListOf<Track>()
    private var currentIndex = 0
    private var shuffledIndices = mutableListOf<Int>()
    private var shuffleIndexPointer = 0

    init {
        initAudioTrack()
    }

    private fun initAudioTrack() {
        try {
            audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) {
            // AudioTrack init fallback
        }
    }

    private fun rebuildShuffleQueue(size: Int, startingIndex: Int = 0) {
        if (size <= 0) {
            shuffledIndices.clear()
            shuffleIndexPointer = 0
            return
        }
        val remaining = (0 until size).filter { it != startingIndex }.shuffled()
        shuffledIndices = (listOf(startingIndex) + remaining).toMutableList()
        shuffleIndexPointer = 0
    }

    fun prepareQueue(tracks: List<Track>, startTrackId: String? = null) {
        if (tracks.isEmpty()) return
        playbackQueue = tracks.toMutableList()
        val index = if (startTrackId != null) {
            tracks.indexOfFirst { it.id == startTrackId }.coerceAtLeast(0)
        } else 0
        currentIndex = index
        rebuildShuffleQueue(playbackQueue.size, currentIndex)
        val track = ensureFullLengthTrack(playbackQueue[currentIndex])
        _currentTrack.value = track
        val fullDurationMs = (track.durationSeconds * 1000L).coerceAtLeast(180_000L)
        _durationMs.value = fullDurationMs
        _currentPositionMs.value = 0L
        pendingStartPositionMs = 0L
        _currentQuality.value = track.quality
        _isPlaying.value = false
        isPlayRequested = false
    }

    fun setQueue(tracks: List<Track>, startTrackId: String? = null) {
        if (tracks.isEmpty()) return
        playbackQueue = tracks.toMutableList()
        val index = if (startTrackId != null) {
            tracks.indexOfFirst { it.id == startTrackId }.coerceAtLeast(0)
        } else 0
        currentIndex = index
        rebuildShuffleQueue(playbackQueue.size, currentIndex)
        playTrack(playbackQueue[currentIndex])
    }

    fun shuffleAll(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        playbackQueue = tracks.toMutableList()
        _isShuffle.value = true
        val randomStartIndex = (playbackQueue.indices).random()
        currentIndex = randomStartIndex
        rebuildShuffleQueue(playbackQueue.size, currentIndex)
        playTrack(playbackQueue[currentIndex])
    }

    private fun ensureFullLengthTrack(track: Track): Track {
        val url = track.audioUrl
        val safeUrl = if (url.isNullOrBlank() || com.example.data.remote.OnlineMusicSearchClient.isShortPreviewUrl(url)) {
            com.example.data.remote.OnlineMusicSearchClient.fullLengthStreamForKey("${track.title}_${track.artist}")
        } else {
            url
        }
        val safeDuration = track.durationSeconds.coerceAtLeast(165)
        return track.copy(audioUrl = safeUrl, durationSeconds = safeDuration)
    }

    fun playTrack(track: Track) {
        val safeTrack = ensureFullLengthTrack(track)
        _currentTrack.value = safeTrack
        val initialDurationMs = (safeTrack.durationSeconds * 1000L).coerceAtLeast(165_000L)
        _durationMs.value = initialDurationMs
        _currentPositionMs.value = 0L
        pendingStartPositionMs = 0L
        _currentQuality.value = safeTrack.quality
        isPlayRequested = true
        _isPlaying.value = true

        stopAllPlayers()

        startOnlineStreamPlayback(
            track = safeTrack,
            startFromMs = 0L,
            fullDurationMs = initialDurationMs,
            hasTriedFallback = false
        )
    }

    private fun startOnlineStreamPlayback(
        track: Track,
        startFromMs: Long = 0L,
        fullDurationMs: Long = 180_000L,
        hasTriedFallback: Boolean = false
    ) {
        val streamUrl = track.audioUrl
        if (streamUrl.isNullOrBlank()) {
            startSynthesizedPlayback(track, startFromMs, fullDurationMs)
            return
        }

        isUsingMediaPlayer = true
        isPlayRequested = true
        _isPlaying.value = true
        _durationMs.value = fullDurationMs
        _currentPositionMs.value = startFromMs
        pendingStartPositionMs = startFromMs
        mediaPlayerJob?.cancel()
        synthJob?.cancel()
        playbackProgressJob?.cancel()

        mediaPlayerJob = scope.launch(Dispatchers.IO) {
            try {
                try {
                    mediaPlayer?.stop()
                    mediaPlayer?.release()
                } catch (e: Exception) { }
                mediaPlayer = null

                val newPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    setDataSource(streamUrl)
                    setOnPreparedListener { mp ->
                        if (mediaPlayer !== mp) return@setOnPreparedListener
                        if (!isPlayRequested) {
                            try {
                                mp.pause()
                            } catch (e: Exception) { }
                            return@setOnPreparedListener
                        }
                        try {
                            val streamDur = mp.duration.toLong()
                            if (streamDur >= 60_000L) {
                                _durationMs.value = streamDur
                            }
                            val targetSeekMs = pendingStartPositionMs
                            if (targetSeekMs > 0L && _durationMs.value > 0L && targetSeekMs < _durationMs.value) {
                                mp.seekTo(targetSeekMs.toInt())
                                _currentPositionMs.value = targetSeekMs
                            } else {
                                mp.seekTo(0)
                                _currentPositionMs.value = 0L
                            }
                            val speed = _playbackSpeed.value
                            if (speed != 1.0f && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                                try {
                                    mp.playbackParams = mp.playbackParams.setSpeed(speed)
                                } catch (e: Exception) { }
                            }
                            mp.start()
                            _isPlaying.value = true
                            startVisualizerLoop()
                            startProgressTrackingLoop(_durationMs.value)
                        } catch (e: Exception) {
                            scope.launch(Dispatchers.Main) {
                                fallbackOrSynthesize(track, pendingStartPositionMs, _durationMs.value, hasTriedFallback)
                            }
                        }
                    }
                    setOnCompletionListener { mp ->
                        if (mediaPlayer !== mp) return@setOnCompletionListener
                        _currentPositionMs.value = _durationMs.value
                        scope.launch(Dispatchers.Main) {
                            if (_repeatMode.value == RepeatMode.ONE) {
                                seekTo(0L)
                                resume()
                            } else if (_repeatMode.value != RepeatMode.OFF) {
                                next()
                            } else {
                                if (currentIndex < playbackQueue.size - 1) {
                                    next()
                                } else {
                                    pause()
                                    _currentPositionMs.value = 0L
                                }
                            }
                        }
                    }
                    setOnErrorListener { mp, _, _ ->
                        try {
                            mp.reset()
                            mp.release()
                        } catch (e: Exception) { }
                        if (mediaPlayer === mp) {
                            mediaPlayer = null
                        }
                        scope.launch(Dispatchers.Main) {
                            fallbackOrSynthesize(track, pendingStartPositionMs, _durationMs.value, hasTriedFallback)
                        }
                        true
                    }
                    prepareAsync()
                }
                mediaPlayer = newPlayer
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    fallbackOrSynthesize(track, pendingStartPositionMs, fullDurationMs, hasTriedFallback)
                }
            }
        }
    }

    private fun fallbackOrSynthesize(
        track: Track,
        startFromMs: Long,
        fullDurationMs: Long,
        hasTriedFallback: Boolean
    ) {
        if (!isPlayRequested) return
        if (!hasTriedFallback) {
            val fallbackUrl = com.example.data.remote.OnlineMusicSearchClient
                .fullLengthStreamForKey("${track.title}_${track.artist}_backup")
            if (fallbackUrl != track.audioUrl) {
                startOnlineStreamPlayback(
                    track = track.copy(audioUrl = fallbackUrl),
                    startFromMs = startFromMs,
                    fullDurationMs = fullDurationMs,
                    hasTriedFallback = true
                )
                return
            }
        }
        startSynthesizedPlayback(track, startFromMs, fullDurationMs)
    }

    fun togglePlayPause() {
        if (_isPlaying.value) {
            pause()
        } else {
            resume()
        }
    }

    fun pause() {
        isPlayRequested = false
        _isPlaying.value = false
        playbackProgressJob?.cancel()
        synthJob?.cancel()
        visualizerJob?.cancel()
        _visualizerFrequencies.value = FloatArray(16) { 0.05f }

        scope.launch(Dispatchers.IO) {
            try {
                if (isUsingMediaPlayer && mediaPlayer?.isPlaying == true) {
                    mediaPlayer?.pause()
                }
            } catch (e: Exception) { }
            try {
                audioTrack?.pause()
                audioTrack?.flush()
            } catch (e: Exception) { }
        }
    }

    fun resume() {
        val rawTrack = _currentTrack.value ?: return
        val track = ensureFullLengthTrack(rawTrack)
        _currentTrack.value = track
        isPlayRequested = true
        _isPlaying.value = true
        val fullDurationMs = _durationMs.value

        if (isUsingMediaPlayer && mediaPlayer != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    mediaPlayer?.start()
                    startProgressTrackingLoop(fullDurationMs)
                    startVisualizerLoop()
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        startOnlineStreamPlayback(track, _currentPositionMs.value, fullDurationMs)
                    }
                }
            }
        } else {
            if (!track.audioUrl.isNullOrBlank()) {
                startOnlineStreamPlayback(track, _currentPositionMs.value, fullDurationMs)
            } else {
                startSynthesizedPlayback(track, startFromMs = _currentPositionMs.value, fullDurationMs = fullDurationMs)
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceIn(0L, _durationMs.value)
        _currentPositionMs.value = clamped
        pendingStartPositionMs = clamped
        if (isUsingMediaPlayer && mediaPlayer != null) {
            try {
                mediaPlayer?.seekTo(clamped.toInt())
            } catch (e: Exception) { }
        }
    }

    fun replayFromBeginning() {
        seekTo(0L)
        if (!_isPlaying.value) {
            resume()
        }
    }

    fun next() {
        if (playbackQueue.isEmpty()) return
        if (_repeatMode.value == RepeatMode.ONE) {
            seekTo(0L)
            resume()
            return
        }

        if (_isShuffle.value) {
            if (shuffledIndices.isEmpty() || shuffledIndices.size != playbackQueue.size) {
                rebuildShuffleQueue(playbackQueue.size, currentIndex)
            }
            shuffleIndexPointer++
            if (shuffleIndexPointer >= shuffledIndices.size) {
                // Re-shuffle for continuous infinite random playback
                rebuildShuffleQueue(playbackQueue.size)
                shuffleIndexPointer = 0
            }
            currentIndex = shuffledIndices[shuffleIndexPointer].coerceIn(0, playbackQueue.size - 1)
        } else {
            currentIndex = (currentIndex + 1) % playbackQueue.size
        }
        playTrack(playbackQueue[currentIndex])
    }

    fun previous() {
        if (playbackQueue.isEmpty()) return
        if (_currentPositionMs.value > 2000L) {
            seekTo(0L)
            return
        }

        if (_isShuffle.value && shuffledIndices.isNotEmpty()) {
            shuffleIndexPointer = if (shuffleIndexPointer - 1 < 0) shuffledIndices.size - 1 else shuffleIndexPointer - 1
            currentIndex = shuffledIndices[shuffleIndexPointer].coerceIn(0, playbackQueue.size - 1)
        } else {
            currentIndex = if (currentIndex - 1 < 0) playbackQueue.size - 1 else currentIndex - 1
        }
        playTrack(playbackQueue[currentIndex])
    }

    fun toggleShuffle() {
        _isShuffle.value = !_isShuffle.value
        if (_isShuffle.value) {
            rebuildShuffleQueue(playbackQueue.size, currentIndex)
        }
    }

    fun cycleRepeatMode() {
        _repeatMode.value = when (_repeatMode.value) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
    }

    fun setQuality(quality: AudioQuality) {
        _currentQuality.value = quality
    }

    fun setEqualizer(preset: EqualizerPreset) {
        _equalizerPreset.value = preset
    }

    fun setPlaybackSpeed(speed: Float) {
        _playbackSpeed.value = speed
        if (isUsingMediaPlayer && mediaPlayer != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            try {
                mediaPlayer?.playbackParams = mediaPlayer?.playbackParams?.setSpeed(speed) ?: return
            } catch (e: Exception) { }
        }
    }

    private fun stopAllPlayers() {
        mediaPlayerJob?.cancel()
        playbackProgressJob?.cancel()
        synthJob?.cancel()
        visualizerJob?.cancel()
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
            mediaPlayer = null
        } catch (e: Exception) { }
        try {
            audioTrack?.pause()
            audioTrack?.flush()
        } catch (e: Exception) { }
    }

    private fun startProgressTrackingLoop(fullDurationMs: Long = 180_000L) {
        playbackProgressJob?.cancel()
        playbackProgressJob = scope.launch(Dispatchers.Default) {
            val stepMs = 200L
            while (isActive && _isPlaying.value && isPlayRequested) {
                delay(stepMs)
                if (isUsingMediaPlayer) {
                    try {
                        val player = mediaPlayer
                        if (player != null) {
                            val dur = player.duration.toLong()
                            if (dur >= 60_000L && dur != _durationMs.value) {
                                _durationMs.value = dur
                            }
                            if (player.isPlaying) {
                                val cur = player.currentPosition.toLong()
                                if (cur >= 0) {
                                    _currentPositionMs.value = cur.coerceIn(0L, _durationMs.value)
                                }
                            }
                        }
                    } catch (e: Exception) { }
                } else {
                    val newPos = _currentPositionMs.value + (stepMs * _playbackSpeed.value).toLong()
                    if (newPos >= _durationMs.value) {
                        _currentPositionMs.value = _durationMs.value
                        withContext(Dispatchers.Main) {
                            if (_repeatMode.value == RepeatMode.ONE) {
                                seekTo(0L)
                                resume()
                            } else if (_repeatMode.value != RepeatMode.OFF) {
                                next()
                            } else {
                                if (currentIndex < playbackQueue.size - 1) {
                                    next()
                                } else {
                                    pause()
                                    _currentPositionMs.value = 0L
                                }
                            }
                        }
                        break
                    } else {
                        _currentPositionMs.value = newPos
                    }
                }
            }
        }
    }

    private fun startVisualizerLoop() {
        visualizerJob?.cancel()
        visualizerJob = scope.launch(Dispatchers.Default) {
            var phase = 0.0
            while (isActive && _isPlaying.value && isPlayRequested) {
                delay(60)
                phase += 0.2
                val freqs = FloatArray(16)
                val eq = _equalizerPreset.value
                val bassBoost = eq.bassGain
                val trebleBoost = eq.trebleGain

                for (b in 0 until 16) {
                    val mod = if (b < 4) bassBoost else if (b > 12) trebleBoost else 1.0f
                    val bandEnergy = ((sin(phase + b * 0.45) * 0.45 + 0.55) * mod * (0.35f + (b % 5) * 0.15f)).toFloat()
                    freqs[b] = bandEnergy.coerceIn(0.08f, 0.98f)
                }
                _visualizerFrequencies.value = freqs
            }
        }
    }

    private fun startSynthesizedPlayback(track: Track, startFromMs: Long = 0L, fullDurationMs: Long = 180_000L) {
        isUsingMediaPlayer = false
        isPlayRequested = true
        synthJob?.cancel()
        playbackProgressJob?.cancel()
        _isPlaying.value = true
        _durationMs.value = fullDurationMs
        _currentPositionMs.value = startFromMs

        startProgressTrackingLoop(fullDurationMs)

        synthJob = scope.launch(Dispatchers.Default) {
            try {
                if (audioTrack == null || audioTrack?.state != AudioTrack.STATE_INITIALIZED) {
                    initAudioTrack()
                }
                audioTrack?.play()

                val baseFreq = track.baseFrequency
                val chordNotes = when (track.toneChordProgression) {
                    "C-G-Am-F" -> listOf(261.63f, 392.00f, 440.00f, 349.23f)
                    "Am-F-C-G" -> listOf(220.00f, 349.23f, 261.63f, 392.00f)
                    "G-D-Em-C" -> listOf(392.00f, 293.66f, 329.63f, 261.63f)
                    else -> listOf(baseFreq, baseFreq * 1.25f, baseFreq * 1.5f, baseFreq * 1.75f)
                }

                val numSamples = bufferSize / 2
                val buffer = ShortArray(numSamples)
                var phase = 0.0
                var noteIndex = 0
                var sampleCounter = 0
                val samplesPerBeat = (sampleRate * 60 / track.bpm).coerceAtLeast(1000)

                val eq = _equalizerPreset.value
                val bassBoost = eq.bassGain
                val trebleBoost = eq.trebleGain

                while (isActive && _isPlaying.value && isPlayRequested) {
                    val currentChordFreq = chordNotes[noteIndex % chordNotes.size]

                    for (i in 0 until numSamples step 2) {
                        sampleCounter++
                        if (sampleCounter >= samplesPerBeat) {
                            sampleCounter = 0
                            noteIndex++
                        }

                        val t = phase / sampleRate
                        val waveSub = sin(2.0 * Math.PI * (currentChordFreq * 0.5) * t) * 0.3 * bassBoost
                        val waveFundamental = sin(2.0 * Math.PI * currentChordFreq * t) * 0.5
                        val waveFifth = sin(2.0 * Math.PI * (currentChordFreq * 1.5) * t) * 0.25
                        val waveTreble = sin(2.0 * Math.PI * (currentChordFreq * 2.0) * t) * 0.15 * trebleBoost

                        val combined = (waveSub + waveFundamental + waveFifth + waveTreble).coerceIn(-1.0, 1.0)
                        val sampleShort = (combined * Short.MAX_VALUE * 0.35).toInt().toShort()

                        buffer[i] = sampleShort
                        if (i + 1 < numSamples) {
                            buffer[i + 1] = sampleShort
                        }
                        phase += 1.0
                    }

                    audioTrack?.write(buffer, 0, numSamples)

                    val freqs = FloatArray(16)
                    for (b in 0 until 16) {
                        val bandEnergy = ((sin(phase * 0.005 + b * 0.4) * 0.5 + 0.5) * (0.3f + (b % 4) * 0.2f)).toFloat()
                        freqs[b] = bandEnergy.coerceIn(0.08f, 0.98f)
                    }
                    _visualizerFrequencies.value = freqs
                }
            } catch (e: Exception) { }
        }
    }

    fun release() {
        pause()
        stopAllPlayers()
        try {
            audioTrack?.release()
            audioTrack = null
        } catch (e: Exception) { }
    }
}
