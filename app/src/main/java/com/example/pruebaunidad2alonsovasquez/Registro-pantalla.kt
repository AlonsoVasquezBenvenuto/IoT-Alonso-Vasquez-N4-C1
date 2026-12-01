package com.example.pruebaunidad2alonsovasquez

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun RegisterScreen(onRegisterSuccess: () -> Unit) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }

    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf("") }

    val validacion = remember(password) { sessionManager.validarFortalezaPassword(password) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Registro de Usuario", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Las cuentas nuevas se crean con rol de Usuario estándar",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary
        )
        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = username,
            onValueChange = { username = it; errorMsg = "" },
            label = { Text("Nombre de Usuario") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it; errorMsg = "" },
            label = { Text("Contraseña Segura") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = confirmPassword,
            onValueChange = { confirmPassword = it; errorMsg = "" },
            label = { Text("Confirmar Contraseña") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Requisitos de contraseña:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                RequisitoTexto("Mínimo 8 caracteres", validacion.tieneLongitud)
                RequisitoTexto("Al menos una mayúscula (A-Z)", validacion.tieneMayuscula)
                RequisitoTexto("Al menos una minúscula (a-z)", validacion.tieneMinuscula)
                RequisitoTexto("Al menos un número (0-9)", validacion.tieneNumero)
                RequisitoTexto("Al menos un símbolo (@, #, $, %, !, etc.)", validacion.tieneEspecial)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                when {
                    username.isBlank() -> errorMsg = "Ingresa un nombre de usuario"
                    username.trim().equals(SessionManager.ADMIN_USER, ignoreCase = true) ->
                        errorMsg = "El nombre 'Admin' está reservado para el administrador del sistema"
                    sessionManager.existeUsuario(username) ->
                        errorMsg = "Ese usuario ya existe"
                    !validacion.esValida ->
                        errorMsg = "La contraseña no cumple los requisitos de seguridad"
                    password != confirmPassword ->
                        errorMsg = "Las contraseñas no coinciden"
                    else -> {
                        if (sessionManager.registrarUsuarioNormal(username, password)) {
                            onRegisterSuccess()
                        } else {
                            errorMsg = "No se pudo crear la cuenta de usuario"
                        }
                    }
                }
            },
            enabled = username.isNotBlank() && validacion.esValida && password == confirmPassword,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Crear Cuenta de Usuario")
        }

        if (errorMsg.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(errorMsg, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        }
    }
}

@Composable
private fun RequisitoTexto(texto: String, cumplido: Boolean) {
    Text(
        text = "${if (cumplido) "✓" else "✗"} $texto",
        fontSize = 12.sp,
        color = if (cumplido) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    )
}