package com.example.data.remote

import android.util.Log
import com.example.data.model.AiDjSessionResult
import com.example.data.model.AiMusicRecommendation
import com.example.data.model.AiSongInsight
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

object GeminiClient {
    private const val TAG = "GeminiClient"
    private const val MODEL_NAME = "gemini-3.8-flash"
    private const val REQUEST_TIMEOUT_MS = 60_000L

    private val djRecommendationItemSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Judul lagu populer atau relevan yang nyata"),
            "artist" to Schema.string(description = "Nama artis atau band"),
            "genre" to Schema.string(description = "Genre musik (contoh: Pop Indo, Synthwave, Indie Folk, R&B, EDM)"),
            "bpm" to Schema.integer(description = "Perkiraan tempo BPM lagu, misal 110"),
            "mood" to Schema.string(description = "Suasana lagu, misal Energetic, Chill, Melancholic, Upbeat"),
            "reasonWhyYouWillLoveIt" to Schema.string(description = "Alasan singkat personal kenapa pendengar akan menyukai lagu ini dalam bahasa Indonesia")
        )
    )

    private val djSessionSchema = Schema.obj(
        properties = mapOf(
            "playlistName" to Schema.string(description = "Judul playlist kreatif dan menarik"),
            "playlistDescription" to Schema.string(description = "Deskripsi singkat 1-2 kalimat mengenai nuansa playlist"),
            "djIntroMessage" to Schema.string(description = "Pesan sambutan hangat dan energik dari AI DJ dalam bahasa Indonesia yang ramah"),
            "recommendations" to Schema.array(
                items = djRecommendationItemSchema,
                description = "Daftar 5 sampai 6 rekomendasi lagu terkurasi"
            )
        )
    )

    private val songInsightSchema = Schema.obj(
        properties = mapOf(
            "vibeSummary" to Schema.string(description = "Ringkasan vibe, nuansa aransemen, dan warna musik dalam 2 kalimat bahasa Indonesia"),
            "keyAndTempo" to Schema.string(description = "Perkiraan nada dasar, BPM, dan karakter soundstage, misal: Key F# Minor • 124 BPM • Deep Bassline"),
            "deepMeaning" to Schema.string(description = "Interpretasi makna lirik dan pesan emosional lagu dalam 2-3 kalimat bahasa Indonesia"),
            "similarArtists" to Schema.array(
                items = Schema.string(),
                description = "3 sampai 5 nama artis dengan gaya musik serupa"
            )
        )
    )

    private val djModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.75f
                responseMimeType = "application/json"
                responseSchema = djSessionSchema
            },
            systemInstruction = content {
                text(
                    "Kamu adalah Harmoniq AI DJ, kurator musik profesional dengan pengetahuan luas tentang musik Indonesia dan Internasional. " +
                        "Selalu berikan respons JSON valid sesuai skema tanpa markdown tambahan."
                )
            }
        )
    }

    private val insightModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                temperature = 0.5f
                responseMimeType = "application/json"
                responseSchema = songInsightSchema
            },
            systemInstruction = content {
                text(
                    "Kamu adalah analis musik dan produser audio profesional untuk aplikasi streaming Hi-Fi Harmoniq. " +
                        "Berikan analisis mendalam dalam bahasa Indonesia dengan format JSON sesuai skema."
                )
            }
        )
    }

    suspend fun generateAiDjRecommendations(
        moodVibe: String,
        favoriteGenres: List<String> = emptyList(),
        customPrompt: String = ""
    ): Result<AiDjSessionResult> = withContext(Dispatchers.IO) {
        val promptText = buildString {
            append("Buatkan kurasi playlist Harmoniq AI DJ berdasarkan suasana/vibe: \"$moodVibe\". ")
            if (favoriteGenres.isNotEmpty()) {
                append("Preferensi genre pengguna: ${favoriteGenres.joinToString(", ")}. ")
            }
            if (customPrompt.isNotBlank()) {
                append("Permintaan tambahan pengguna: \"$customPrompt\". ")
            }
            append("Sertakan 5 sampai 6 lagu nyata (perpaduan lagu Indonesia dan/atau Internasional yang sangat cocok dengan vibe tersebut).")
        }

        try {
            val response = withTimeout(REQUEST_TIMEOUT_MS) {
                djModel.generateContent(promptText)
            }
            val rawJson = response.text
                ?: throw IllegalStateException("Respons dari AI DJ kosong.")

            val jsonObject = JSONObject(rawJson)
            val playlistName = jsonObject.optString("playlistName")
                .ifBlank { "Harmoniq AI Mix: $moodVibe" }
            val playlistDescription = jsonObject.optString("playlistDescription")
                .ifBlank { "Kurasi lagu personal pilihan Harmoniq AI untuk suasana $moodVibe." }
            val djIntroMessage = jsonObject.optString("djIntroMessage")
                .ifBlank { "Hai! AI DJ sudah menyiapkan tracklist spesial untuk menemani momenmu." }

            val recArray = jsonObject.optJSONArray("recommendations") ?: JSONArray()
            val list = mutableListOf<AiMusicRecommendation>()

            for (i in 0 until recArray.length()) {
                val item = recArray.optJSONObject(i) ?: continue
                val title = item.optString("title").trim()
                val artist = item.optString("artist").trim()
                if (title.isBlank() || artist.isBlank()) continue

                list.add(
                    AiMusicRecommendation(
                        title = title,
                        artist = artist,
                        genre = item.optString("genre", "Pop").ifBlank { "Pop" },
                        bpm = item.optInt("bpm", 115).coerceIn(60, 200),
                        mood = item.optString("mood", moodVibe).ifBlank { moodVibe },
                        reasonWhyYouWillLoveIt = item.optString(
                            "reasonWhyYouWillLoveIt",
                            "Cocok dengan mood dan irama pilihanmu hari ini."
                        )
                    )
                )
            }

            if (list.isEmpty()) {
                throw IllegalStateException("Daftar rekomendasi AI kosong.")
            }

            Result.success(
                AiDjSessionResult(
                    playlistName = playlistName,
                    playlistDescription = playlistDescription,
                    djIntroMessage = djIntroMessage,
                    recommendations = list
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI DJ generation timed out", e)
            Result.failure(
                Exception("Permintaan AI DJ melebihi batas waktu 60 detik. Silakan coba lagi.", e)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI DJ generation failed", e)
            Result.failure(
                Exception(e.localizedMessage ?: "Gagal memuat rekomendasi AI DJ.", e)
            )
        }
    }

    suspend fun analyzeSongInsight(trackTitle: String, artist: String): Result<AiSongInsight> = withContext(Dispatchers.IO) {
        val promptText = """
            Analisis lagu "$trackTitle" oleh "$artist" untuk fitur Bedah Musik AI di aplikasi Harmoniq.
            Jelaskan karakter suara & aransemennya, perkiraan nada dasar serta tempo BPM, makna lirik atau nuansa emosionalnya, dan daftar artis serupa.
        """.trimIndent()

        try {
            val response = withTimeout(REQUEST_TIMEOUT_MS) {
                insightModel.generateContent(promptText)
            }
            val rawJson = response.text
                ?: throw IllegalStateException("Respons analisis lagu AI kosong.")

            val obj = JSONObject(rawJson)
            val artistsArray = obj.optJSONArray("similarArtists") ?: JSONArray()
            val similarList = mutableListOf<String>()
            for (i in 0 until artistsArray.length()) {
                val artistName = artistsArray.optString(i).trim()
                if (artistName.isNotBlank()) {
                    similarList.add(artistName)
                }
            }

            Result.success(
                AiSongInsight(
                    trackTitle = trackTitle,
                    artist = artist,
                    vibeSummary = obj.optString(
                        "vibeSummary",
                        "Nuansa sonik dinamis dengan melodi dan aransemen yang kaya."
                    ),
                    keyAndTempo = obj.optString(
                        "keyAndTempo",
                        "Key A Minor • 118 BPM • Hi-Fi Soundstage"
                    ),
                    deepMeaning = obj.optString(
                        "deepMeaning",
                        "Menghadirkan refleksi mendalam tentang emosi, perjalanan hidup, dan harmoni yang menyentuh."
                    ),
                    similarArtistSuggestions = similarList.ifEmpty {
                        listOf("Tulus", "Nadin Amizah", "The Weeknd")
                    }
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI song insight timed out", e)
            Result.failure(
                Exception("Analisis musik AI melebihi batas waktu 60 detik. Silakan coba lagi.", e)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI song insight failed", e)
            Result.failure(
                Exception(e.localizedMessage ?: "Gagal menganalisis lagu dengan AI.", e)
            )
        }
    }
}
