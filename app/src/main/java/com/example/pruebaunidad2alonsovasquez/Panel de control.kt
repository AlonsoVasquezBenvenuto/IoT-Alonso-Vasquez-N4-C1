package com.example.pruebaunidad2alonsovasquez

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.SocketTimeoutException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class EstadoPanelIoT {
    object Conectando : EstadoPanelIoT()
    data class EnLinea(val datos: SensorData) : EstadoPanelIoT()
    data class LecturaInvalida(val detalle: String, val respaldo: RespaldoSensores?) : EstadoPanelIoT()
    data class SinConexion(val motivo: String, val respaldo: RespaldoSensores?) : EstadoPanelIoT()
}

@Composable
fun HomeScreen(onLogout: () -> Unit = {}) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }

    // Inicializamos cargando inmediatamente el respaldo cifrado si existe
    var estadoPanel by remember {
        val backupInicial = sessionManager.obtenerRespaldoSensores()
        mutableStateOf<EstadoPanelIoT>(
            if (backupInicial != null) {
                EstadoPanelIoT.SinConexion("Conectando a PlantaIoT...", backupInicial)
            } else {
                EstadoPanelIoT.Conectando
            }
        )
    }

    var cargandoComando by remember { mutableStateOf(false) }
    var mensajeOperacion by remember { mutableStateOf<String?>(null) }

    var mostrarTemp by remember { mutableStateOf(true) }
    var mostrarHum by remember { mutableStateOf(true) }

    val scope = rememberCoroutineScope()

    suspend fun actualizarDatos() {
        // Verifica timeout de sesión antes de operar
        if (!sessionManager.verificarYRenovarSesion()) {
            onLogout()
            return
        }

        val respaldoActual = sessionManager.obtenerRespaldoSensores()

        try {
            val response = RetrofitClient.api.getDatos()
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null && body.esLecturaValida()) {
                    sessionManager.guardarRespaldoSensores(body)
                    estadoPanel = EstadoPanelIoT.EnLinea(body)
                } else {
                    val detalle = body?.mensajeErrorValidacion() ?: "Respuesta vacía del microcontrolador"
                    estadoPanel = EstadoPanelIoT.LecturaInvalida(detalle, respaldoActual)
                }
            } else {
                val motivoHttp = when (response.code()) {
                    401, 403 -> "Acceso denegado por la placa (Token inválido)"
                    404 -> "Endpoint de sensores no encontrado en Wemos"
                    in 500..599 -> "Error interno en el servidor Wemos (${response.code()})"
                    else -> "Error de comunicación HTTP ${response.code()}"
                }
                estadoPanel = EstadoPanelIoT.SinConexion(motivoHttp, respaldoActual)
            }
        } catch (e: SocketTimeoutException) {
            estadoPanel = EstadoPanelIoT.SinConexion(
                "Tiempo de espera agotado. La placa Wemos no responde.",
                respaldoActual
            )
        } catch (e: IOException) {
            estadoPanel = EstadoPanelIoT.SinConexion(
                "Sin conexión de red. Verifica que estés conectado al WiFi PlantaIoT.",
                respaldoActual
            )
        } catch (e: Exception) {
            estadoPanel = EstadoPanelIoT.SinConexion(
                "Error inesperado al procesar la telemetría.",
                respaldoActual
            )
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            actualizarDatos()
            delay(3000)
        }
    }

    // Extraemos datos activos o de respaldo seguro para renderizar
    val datosAMostrar: SensorData? = when (val estado = estadoPanel) {
        is EstadoPanelIoT.EnLinea -> estado.datos
        is EstadoPanelIoT.LecturaInvalida -> estado.respaldo?.datos
        is EstadoPanelIoT.SinConexion -> estado.respaldo?.datos
        EstadoPanelIoT.Conectando -> null
    }

    val estaEnLinea = estadoPanel is EstadoPanelIoT.EnLinea
    val timestampRespaldo: Long? = when (val estado = estadoPanel) {
        is EstadoPanelIoT.LecturaInvalida -> estado.respaldo?.timestampMillis
        is EstadoPanelIoT.SinConexion -> estado.respaldo?.timestampMillis
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Panel de Control IoT", style = MaterialTheme.typography.headlineMedium)
            OutlinedButton(onClick = {
                sessionManager.cerrarSesion()
                onLogout()
            }) {
                Text("Salir")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Banner de estado de conexión y fail-safe
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (estaEnLinea)
                    MaterialTheme.colorScheme.primaryContainer
                else
                    MaterialTheme.colorScheme.errorContainer
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = when (val estado = estadoPanel) {
                        is EstadoPanelIoT.Conectando -> "Conectando con Wemos (192.168.4.1)..."
                        is EstadoPanelIoT.EnLinea -> "● En línea — Conectado a Wemos (192.168.4.1)"
                        is EstadoPanelIoT.LecturaInvalida -> "⚠ Datos de sensor corruptos: ${estado.detalle}"
                        is EstadoPanelIoT.SinConexion -> "✕ Modo Sin Conexión: ${estado.motivo}"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = if (estaEnLinea)
                        MaterialTheme.colorScheme.onPrimaryContainer
                    else
                        MaterialTheme.colorScheme.onErrorContainer
                )

                if (!estaEnLinea) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (timestampRespaldo != null) {
                            "Mostrando respaldo local cifrado del ${formatearFecha(timestampRespaldo)}. Controles bloqueados por seguridad."
                        } else {
                            "Sin respaldo local previo disponible. Controles bloqueados por seguridad."
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Filtros de visualización
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { mostrarTemp = true; mostrarHum = false },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
            ) {
                Text("Solo Temp", textAlign = TextAlign.Center, fontSize = 12.sp)
            }

            Button(
                onClick = { mostrarTemp = false; mostrarHum = true },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
            ) {
                Text("Solo Humedad", textAlign = TextAlign.Center, fontSize = 12.sp)
            }

            Button(
                onClick = { mostrarTemp = true; mostrarHum = true },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
            ) {
                Text("Ver Todo", textAlign = TextAlign.Center, fontSize = 12.sp)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Botones de control de Bomba y Ventilador (deshabilitados si no hay conexión válida)
        val bombaActiva = datosAMostrar?.bombaActiva ?: false
        val ventiladorActivo = datosAMostrar?.ventiladorActivo ?: false
        val nivelAguaBajo = (datosAMostrar?.nivelAgua ?: 0) <= 5

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    // Fail-safe extra: impedir encender bomba si el tanque está vacío (<= 5%)
                    if (!bombaActiva && nivelAguaBajo) {
                        mensajeOperacion = "Bloqueo Fail-Safe: Nivel de agua crítico (${datosAMostrar?.nivelAgua ?: 0}%). No se puede encender la bomba."
                        return@Button
                    }

                    scope.launch {
                        cargandoComando = true
                        mensajeOperacion = null
                        try {
                            val resp = if (bombaActiva) {
                                RetrofitClient.api.apagarBomba()
                            } else {
                                RetrofitClient.api.encenderBomba()
                            }
                            if (resp.isSuccessful) {
                                actualizarDatos()
                            } else {
                                mensajeOperacion = "La placa rechazó la orden de bomba (HTTP ${resp.code()})"
                            }
                        } catch (e: Exception) {
                            mensajeOperacion = "Fallo de red al enviar orden a la bomba. Verifica conexión."
                            actualizarDatos()
                        } finally {
                            cargandoComando = false
                        }
                    }
                },
                enabled = estaEnLinea && !cargandoComando,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (bombaActiva) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)
            ) {
                Text(
                    text = if (bombaActiva) "Apagar Bomba" else "Encender Bomba",
                    textAlign = TextAlign.Center,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Button(
                onClick = {
                    scope.launch {
                        cargandoComando = true
                        mensajeOperacion = null
                        try {
                            val resp = if (ventiladorActivo) {
                                RetrofitClient.api.apagarVentilador()
                            } else {
                                RetrofitClient.api.encenderVentilador()
                            }
                            if (resp.isSuccessful) {
                                actualizarDatos()
                            } else {
                                mensajeOperacion = "La placa rechazó la orden de ventilador (HTTP ${resp.code()})"
                            }
                        } catch (e: Exception) {
                            mensajeOperacion = "Fallo de red al enviar orden al ventilador. Verifica conexión."
                            actualizarDatos()
                        } finally {
                            cargandoComando = false
                        }
                    }
                },
                enabled = estaEnLinea && !cargandoComando,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (ventiladorActivo) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                ),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)
            ) {
                Text(
                    text = if (ventiladorActivo) "Apagar Vent." else "Encender Vent.",
                    textAlign = TextAlign.Center,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (mensajeOperacion != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = mensajeOperacion!!,
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(
            onClick = {
                scope.launch {
                    cargandoComando = true
                    mensajeOperacion = null
                    actualizarDatos()
                    cargandoComando = false
                }
            },
            enabled = !cargandoComando,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (estaEnLinea) "Actualizar Lecturas Ahora" else "Reintentar Conexión",
                textAlign = TextAlign.Center,
                fontSize = 13.sp
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Tarjeta de lecturas (Tiempo real o Respaldo local cifrado)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (estaEnLinea) "Lecturas en Tiempo Real" else "Último Respaldo Local Seguro",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                HorizontalDivider()

                if (datosAMostrar == null) {
                    Text(
                        text = "No hay lecturas válidas disponibles todavía. Conéctate a la red PlantaIoT para sincronizar los sensores.",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    if (mostrarTemp) {
                        Text(
                            text = "Temperatura Ambiente: ${String.format(Locale.US, "%.1f", datosAMostrar.temperatura)} °C",
                            fontSize = 16.sp
                        )
                    }
                    if (mostrarHum) {
                        Text(
                            text = "Humedad Ambiente: ${String.format(Locale.US, "%.1f", datosAMostrar.humedadAmbiental)} %",
                            fontSize = 16.sp
                        )
                    }

                    Text("Estado del Suelo: ${datosAMostrar.estadoSuelo}", fontSize = 16.sp)
                    Text(
                        text = "Nivel de Agua: ${datosAMostrar.nivelAgua} % ${if (nivelAguaBajo) "(⚠ Nivel crítico)" else ""}",
                        fontSize = 16.sp,
                        color = if (nivelAguaBajo) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Bomba: ${if (bombaActiva) "ENCENDIDA" else "APAGADA"}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (bombaActiva) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Ventilador: ${if (ventiladorActivo) "ENCENDIDO" else "APAGADO"}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (ventiladorActivo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

private fun formatearFecha(timestampMillis: Long): String {
    val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
    return sdf.format(Date(timestampMillis))
}