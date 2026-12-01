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

@Composable
fun HomeScreen(onLogout: () -> Unit = {}) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }

    var sensorData by remember { mutableStateOf(SensorData()) }
    var estadoConexion by remember { mutableStateOf("Conectando a PlantaIoT...") }
    var cargando by remember { mutableStateOf(false) }

    var mostrarTemp by remember { mutableStateOf(true) }
    var mostrarHum by remember { mutableStateOf(true) }

    val scope = rememberCoroutineScope()

    suspend fun actualizarDatos() {
        try {
            val response = RetrofitClient.api.getDatos()
            if (response.isSuccessful && response.body() != null) {
                sensorData = response.body()!!
                estadoConexion = "Conectado a Wemos (192.168.4.1)"
            } else {
                estadoConexion = "Error HTTP: ${response.code()}"
            }
        } catch (e: Exception) {
            estadoConexion = "Sin conexión con la placa. Verifica el WiFi PlantaIoT."
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            actualizarDatos()
            delay(3000)
        }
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

        Text(
            text = estadoConexion,
            style = MaterialTheme.typography.bodySmall,
            color = if (estadoConexion.startsWith("Conectado")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )

        Spacer(modifier = Modifier.height(16.dp))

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

        Spacer(modifier = Modifier.height(16.dp))

        // Botones de control de Bomba (D6) y Ventilador (D7)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    scope.launch {
                        cargando = true
                        try {
                            val resp = if (sensorData.bombaActiva) {
                                RetrofitClient.api.apagarBomba()
                            } else {
                                RetrofitClient.api.encenderBomba()
                            }
                            if (resp.isSuccessful) {
                                actualizarDatos()
                            }
                        } catch (e: Exception) {
                            estadoConexion = "Error al enviar orden a la bomba"
                        } finally {
                            cargando = false
                        }
                    }
                },
                enabled = !cargando,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (sensorData.bombaActiva) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)
            ) {
                Text(
                    text = if (sensorData.bombaActiva) "Apagar Bomba" else "Encender Bomba",
                    textAlign = TextAlign.Center,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Button(
                onClick = {
                    scope.launch {
                        cargando = true
                        try {
                            val resp = if (sensorData.ventiladorActivo) {
                                RetrofitClient.api.apagarVentilador()
                            } else {
                                RetrofitClient.api.encenderVentilador()
                            }
                            if (resp.isSuccessful) {
                                actualizarDatos()
                            }
                        } catch (e: Exception) {
                            estadoConexion = "Error al enviar orden al ventilador"
                        } finally {
                            cargando = false
                        }
                    }
                },
                enabled = !cargando,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (sensorData.ventiladorActivo) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                ),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)
            ) {
                Text(
                    text = if (sensorData.ventiladorActivo) "Apagar Vent." else "Encender Vent.",
                    textAlign = TextAlign.Center,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(
            onClick = {
                scope.launch {
                    cargando = true
                    actualizarDatos()
                    cargando = false
                }
            },
            enabled = !cargando,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Actualizar Lecturas Ahora", textAlign = TextAlign.Center, fontSize = 13.sp)
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Tarjeta con lecturas reales de los sensores
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Lecturas en Tiempo Real", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                HorizontalDivider()

                if (mostrarTemp) {
                    Text("Temperatura Ambiente: ${sensorData.temperatura} °C", fontSize = 16.sp)
                }
                if (mostrarHum) {
                    Text("Humedad Ambiente: ${sensorData.humedadAmbiental} %", fontSize = 16.sp)
                }

                Text("Estado del Suelo: ${sensorData.estadoSuelo}", fontSize = 16.sp)
                Text("Nivel de Agua: ${sensorData.nivelAgua} %", fontSize = 16.sp)

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Bomba: ${if (sensorData.bombaActiva) "ENCENDIDA" else "APAGADA"}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (sensorData.bombaActiva) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Ventilador: ${if (sensorData.ventiladorActivo) "ENCENDIDO" else "APAGADO"}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (sensorData.ventiladorActivo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}