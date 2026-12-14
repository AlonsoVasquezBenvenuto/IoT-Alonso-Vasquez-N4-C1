package com.example.pruebaunidad2alonsovasquez

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {
    // IP estática del Access Point local Wemos D1 Mini
    private const val BASE_URL = "http://192.168.4.1/"
    // Token compartido con el firmware del microcontrolador para evitar peticiones no autorizadas
    private const val DEVICE_API_TOKEN = "SmartPlant_Wemos_Token_2026"

    private val authAndSecurityInterceptor = Interceptor { chain ->
        val originalRequest = chain.request()
        val secureRequest = originalRequest.newBuilder()
            .header("X-Device-Token", DEVICE_API_TOKEN)
            .header("Accept", "application/json")
            .header("Cache-Control", "no-store")
            .build()
        chain.proceed(secureRequest)
    }

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        // NUNCA usar Level.BODY en producción/evaluación para no exponer payloads ni cabeceras en Logcat
        level = HttpLoggingInterceptor.Level.NONE
    }

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false) // Fail-safe: no reintentar órdenes de actuadores automáticamente
        .addInterceptor(authAndSecurityInterceptor)
        .addInterceptor(loggingInterceptor)
        .build()

    val api: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}