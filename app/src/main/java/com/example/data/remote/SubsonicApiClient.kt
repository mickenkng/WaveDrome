package com.example.data.remote

import com.example.data.local.ServerProfileEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class SubsonicApiException(message: String, val code: Int? = null) : IOException(message)

class SubsonicApiClient {

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val envelopeAdapter = moshi.adapter(SubsonicEnvelope::class.java)

    suspend fun execute(
        profile: ServerProfileEntity,
        endpoint: String,
        params: Map<String, String> = emptyMap()
    ): SubsonicResponse = withContext(Dispatchers.IO) {
        val url = SubsonicAuth.buildEndpointUrl(profile, endpoint, params)
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()

        val response = try {
            okHttpClient.newCall(request).execute()
        } catch (e: IOException) {
            throw SubsonicApiException("Не удалось подключиться к серверу: ${e.localizedMessage ?: "ошибка сети"}")
        }

        response.use { res ->
            if (!res.isSuccessful) {
                throw SubsonicApiException("Сервер вернул HTTP ${res.code}", res.code)
            }
            val bodyString = res.body?.string()
                ?: throw SubsonicApiException("Пустой ответ от сервера")

            val parsed = try {
                envelopeAdapter.fromJson(bodyString)?.response
            } catch (e: Exception) {
                throw SubsonicApiException("Неверный формат ответа Subsonic API")
            } ?: throw SubsonicApiException("Сервер не распознан как Subsonic / Navidrome")

            if (parsed.status.equals("failed", ignoreCase = true)) {
                val err = parsed.error
                val localized = when (err?.code) {
                    40 -> "Неверное имя пользователя или пароль"
                    41 -> "Авторизация по токену не поддерживается — включите Legacy-режим"
                    50 -> "Недостаточно прав пользователя"
                    70 -> "Запрошенный объект не найден"
                    else -> err?.message ?: "Ошибка сервера Subsonic"
                }
                throw SubsonicApiException(localized, err?.code)
            }
            parsed
        }
    }
}
