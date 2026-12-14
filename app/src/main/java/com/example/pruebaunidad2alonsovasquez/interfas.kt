package com.example.pruebaunidad2alonsovasquez

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.GET

data class SensorData(
    @SerializedName("temperatura")
    val temperatura: Float? = null,

    @SerializedName("humedadAmbiental")
    val humedadAmbiental: Float? = null,

    @SerializedName("estadoSuelo")
    val estadoSuelo: String? = null,

    @SerializedName("lecturaAgua")
    val lecturaAgua: Int? = null,

    @SerializedName("nivelAgua")
    val nivelAgua: Int? = null,

    @SerializedName("bombaActiva")
    val bombaActiva: Boolean? = null,

    @SerializedName("ventiladorActivo")
    val ventiladorActivo: Boolean? = null
) {
    /**
     * Valida que los datos recibidos desde el microcontrolador sean coherentes
     * y no contengan valores nulos, NaN o fuera de rango físico del sensor (DHT11/DHT22 y nivel).
     */
    fun esLecturaValida(): Boolean {
        val tempOk = temperatura != null && !temperatura.isNaN() && temperatura in -10f..65f
        val humOk = humedadAmbiental != null && !humedadAmbiental.isNaN() && humedadAmbiental in 0f..100f
        val aguaOk = nivelAgua != null && nivelAgua in 0..100
        val sueloOk = !estadoSuelo.isNullOrBlank() && estadoSuelo != "Desconocido"
        val actuadoresOk = bombaActiva != null && ventiladorActivo != null

        return tempOk && humOk && aguaOk && sueloOk && actuadoresOk
    }

    fun mensajeErrorValidacion(): String {
        return when {
            temperatura == null || temperatura.isNaN() || temperatura !in -10f..65f ->
                "Lectura inválida de temperatura (${temperatura ?: "nula"} °C)"
            humedadAmbiental == null || humedadAmbiental.isNaN() || humedadAmbiental !in 0f..100f ->
                "Lectura inválida de humedad (${humedadAmbiental ?: "nula"} %)"
            nivelAgua == null || nivelAgua !in 0..100 ->
                "Lectura inválida de nivel de agua (${nivelAgua ?: "nulo"} %)"
            estadoSuelo.isNullOrBlank() ->
                "Estado de suelo no recibido"
            else -> "Trama de sensores incompleta o corrupta"
        }
    }
}

interface ApiService {
    @GET("sensores")
    suspend fun getDatos(): Response<SensorData>

    @GET("riego/encender")
    suspend fun encenderBomba(): Response<Unit>

    @GET("riego/apagar")
    suspend fun apagarBomba(): Response<Unit>

    @GET("ventilador/encender")
    suspend fun encenderVentilador(): Response<Unit>

    @GET("ventilador/apagar")
    suspend fun apagarVentilador(): Response<Unit>
}