package com.example.pruebaunidad2alonsovasquez

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.GET

data class SensorData(
    @SerializedName("temperatura")
    val temperatura: Float = 0f,

    @SerializedName("humedadAmbiental")
    val humedadAmbiental: Float = 0f,

    @SerializedName("estadoSuelo")
    val estadoSuelo: String = "Desconocido",

    @SerializedName("lecturaAgua")
    val lecturaAgua: Int = 0,

    @SerializedName("nivelAgua")
    val nivelAgua: Int = 0,

    @SerializedName("bombaActiva")
    val bombaActiva: Boolean = false,

    @SerializedName("ventiladorActivo")
    val ventiladorActivo: Boolean = false
)

interface ApiService {
    @GET("sensores")
    suspend fun getDatos(): Response<SensorData>

    @GET("riego/encender")
    suspend fun encenderBomba(): Response<String>

    @GET("riego/apagar")
    suspend fun apagarBomba(): Response<String>

    @GET("ventilador/encender")
    suspend fun encenderVentilador(): Response<String>

    @GET("ventilador/apagar")
    suspend fun apagarVentilador(): Response<String>
}