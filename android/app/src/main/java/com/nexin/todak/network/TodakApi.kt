package com.nexin.todak.network

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*

data class OnboardReq(
    val gmail_address: String,
    val display_name: String,
    val gemini_link_agreed: Boolean,
    val face_gen_agreed: Boolean,
    val subscription_tier: String,
    val pet_name: String,
    val age_group: String,
    val egg_type: String,
    val first_mood: String,
    val first_thought: String
)

data class PetStateDto(
    val pet_name: String,
    val stage: Int,
    val stage_label: String,
    val score: Int,
    val affection: Int,
    val energy: Int,
    val sync: Int,
    val crystals: Int,
    val avatar_traits: String
)

data class OnboardRes(
    val status: String,
    val gmail_address: String,
    val tier: String,
    val pet: PetStateDto
)

data class ChatTurnReq(
    val gmail_address: String,
    val message: String,
    val pin_memory: Boolean = false,
    val media_url: String? = null,
    val is_late_night: Boolean = false
)

data class CareActionDto(
    val type: String,
    val media_title: String,
    val media_url: String,
    val unlock_at: String
)

data class ChatTurnRes(
    val reply_text: String,
    val care_action: CareActionDto?,
    val remaining_free_turns: Int,
    val pet_state: PetStateDto
)

data class TrainingReq(
    val gmail_address: String,
    val mission_type: String,
    val title: String,
    val content: String,
    val media_url: String? = null
)

interface TodakApiService {
    @POST("/api/v1/auth/onboard")
    suspend fun onboard(@Body req: OnboardReq): OnboardRes

    @Multipart
    @POST("/api/v1/pet/avatar-from-face")
    suspend fun uploadFaceAvatar(
        @Part("gmail_address") gmail: RequestBody,
        @Part file: MultipartBody.Part
    ): Map<String, String>

    @POST("/api/v1/chat/turn")
    suspend fun chatTurn(@Body req: ChatTurnReq): ChatTurnRes

    @POST("/api/v1/training/complete")
    suspend fun completeTraining(@Body req: TrainingReq): Map<String, Any>
}

object ApiClient {
    var BASE_URL = "https://todak-android.onrender.com/"

    private val okHttpClient = okhttp3.OkHttpClient.Builder()
        .connectTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    val service: TodakApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TodakApiService::class.java)
    }
}
