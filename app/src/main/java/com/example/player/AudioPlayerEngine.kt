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

class AudioPlayerEngine(private val scope: CoroutineScope) {

    private var audioTrack: AudioTrack? = null
    private var mediaPlayer: MediaPlayer? = null
    private var synthJob: Job? = null
    private var playbackProgressJob: Job? = null
    private var isUsingMediaPlayer: Boolean = false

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

    fun setQueue(tracks: List<Track>, startTrackId: String? = null) {
        if (tracks.isEmpty()) return
        playbackQueue = tracks.toMutableList()
        val index = if (startTrackId != null) {
            tracks.indexOfFirst { it.id == startTrackId }.coerceAtLeast(0)
        } else 0
        currentIndex = index
        playTrack(playbackQueue[currentIndex])
    }

    fun playTrack(track: Track) {
        _currentTrack.value = track
        _durationMs.value = (track.durationSeconds * 1000L).coerceAtLeast(30_000L)
        _currentPositionMs.value = 0L
        _currentQuality.value = track.quality

        stopAllPlayers()

        if (!track.audioUrl.isNullOrBlank()) {
            startOnlineStreamPlayback(track)
        } else {
            startSynthesizedPlayback(track)
        }
    }

    private fun startOnlineStreamPlayback(track: Track, startFromMs: Long = 0L) {
        isUsingMediaPlayer = true
        _isPlaying.value = true
        synthJob?.cancel()
        playbackProgressJob?.cancel()

        scope.launch(Dispatchers.IO) {
            try {
                mediaPlayer?.release()
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    setDataSource(track.audioUrl)
                    setOnPreparedListener { mp ->
                        if (startFromMs > 0) {
                            mp.seekTo(startFromMs.toInt())
                        }
                        if (mp.duration > 0) {
                            _durationMs.value = mp.duration.toLong()
                        }
                        mp.start()
                        _isPlaying.value = true
                        startVisualizerLoop()
                    }
                    setOnCompletionListener {
                        if (_repeatMode.value == RepeatMode.ONE) {
                            seekTo(0L)
                            start()
                        } else if (_repeatMode.value != RepeatMode.OFF) {
                            next()
                        } else {
                            _isPlaying.value = false
                        }
                    }
                    setOnErrorListener { _, _, _ ->
                        // Fallback to synthesizer if online stream fails
                        scope.launch(Dispatchers.Main) {
                            startSynthesizedPlayback(track, startFromMs)
                        }
                        true
                    }
                    prepareAsync()
                }

                startProgressTrackingLoop()
            } catch (e: Exception) {
                // Fallback to synthesized playback
                withContext(Dispatchers.Main) {
                    startSynthesizedPlayback(track, startFromMs)
                }
            }
        }
    }

    fun togglePlayPause() {
        if (_isPlaying.value) {
            pause()
        } else {
            resume()
        }
    }

    fun pause() {
        _isPlaying.value = false
        playbackProgressJob?.cancel()
        synthJob?.cancel()
        try {
            if (isUsingMediaPlayer && mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
            audioTrack?.pause()
        } catch (e: Exception) { }
    }

    fun resume() {
        val track = _currentTrack.value ?: return
        _isPlaying.value = true
        if (isUsingMediaPlayer && mediaPlayer != null) {
            try {
                mediaPlayer?.start()
                startProgressTrackingLoop()
                startVisualizerLoop()
            } catch (e: Exception) {
                if (!track.audioUrl.isNullOrBlank()) {
                    startOnlineStreamPlayback(track, _currentPositionMs.value)
                } else {
                    startSynthesizedPlayback(track, _currentPositionMs.value)
                }
            }
        } else {
            if (!track.audioUrl.isNullOrBlank()) {
                startOnlineStreamPlayback(track, _currentPositionMs.value)
            } else {
                startSynthesizedPlayback(track, startFromMs = _currentPositionMs.value)
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceIn(0L, _durationMs.value)
        _currentPositionMs.value = clamped
        if (isUsingMediaPlayer && mediaPlayer != null) {
            try {
                mediaPlayer?.seekTo(clamped.toInt())
            } catch (e: Exception) { }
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
            currentIndex = (playbackQueue.indices).random()
        } else {
            currentIndex = (currentIndex + 1) % playbackQueue.size
        }
        playTrack(playbackQueue[currentIndex])
    }

    fun previous() {
        if (playbackQueue.isEmpty()) return
        if (_currentPositionMs.value > 3000L) {
            seekTo(0L)
            return
        }
        currentIndex = if (currentIndex - 1 < 0) playbackQueue.size - 1 else currentIndex - 1
        playTrack(playbackQueue[currentIndex])
    }

    fun toggleShuffle() {
        _isShuffle.value = !_isShuffle.value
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
        playbackProgressJob?.cancel()
        synthJob?.cancel()
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
            mediaPlayer = null
        } catch (e: Exception) { }
        try {
            audioTrack?.pause()
        } catch (e: Exception) { }
    }

    private fun startProgressTrackingLoop() {
        playbackProgressJob?.cancel()
        playbackProgressJob = scope.launch(Dispatchers.Default) {
            val stepMs = 150L
            while (isActive && _isPlaying.value) {
                delay(stepMs)
                if (isUsingMediaPlayer && mediaPlayer != null) {
                    try {
                        val current = mediaPlayer?.currentPosition?.toLong() ?: 0L
                        val total = mediaPlayer?.duration?.toLong() ?: _durationMs.value
                        if (total > 0) _durationMs.value = total
                        _currentPositionMs.value = current.coerceIn(0L, _durationMs.value)
                    } catch (e: Exception) { }
                } else {
                    val newPos = _currentPositionMs.value + (stepMs * _playbackSpeed.value).toLong()
                    if (newPos >= _durationMs.value) {
                        _currentPositionMs.value = _durationMs.value
                        if (_repeatMode.value != RepeatMode.OFF) {
                            next()
                        } else {
                            pause()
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
        synthJob?.cancel()
        synthJob = scope.launch(Dispatchers.Default) {
            var phase = 0.0
            while (isActive && _isPlaying.value) {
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

    private fun startSynthesizedPlayback(track: Track, startFromMs: Long = 0L) {
        isUsingMediaPlayer = false
        synthJob?.cancel()
        playbackProgressJob?.cancel()
        _isPlaying.value = true
        _currentPositionMs.value = startFromMs

        startProgressTrackingLoop()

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

                while (isActive && _isPlaying.value) {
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
