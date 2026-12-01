package com.example.pruebaunidad2alonsovasquez

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
fun LoginScreen(
    onLoginSuccess: (RolUsuario) -> Unit,
    onNavigateToRegister: () -> Unit
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }

    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf("") }

    val cuentaBloqueada = remember(username, errorMsg) {
        sessionManager.estaBloqueado(username)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Iniciar Sesión", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = username,
            onValueChange = { username = it; errorMsg = "" },
            label = { Text("Usuario") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it; errorMsg = "" },
            label = { Text("Contraseña") },
            visualTransformation = PasswordVisualTransformation(),
            enabled = !cuentaBloqueada,
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                if (username.isBlank() || password.isBlank()) {
                    errorMsg = "Llena todos los campos"
                    return@Button
                }

                when (val resultado = sessionManager.autenticar(username, password)) {
                    is ResultadoLogin.Exito -> {
                        errorMsg = ""
                        onLoginSuccess(resultado.rol)
                    }
                    is ResultadoLogin.UsuarioNoExiste -> {
                        errorMsg = "El usuario no existe."
                    }
                    is ResultadoLogin.CuentaEliminada -> {
                        password = ""
                        errorMsg = "Esta cuenta fue dada de baja por un administrador."
                    }
                    is ResultadoLogin.ClaveIncorrecta -> {
                        errorMsg = if (sessionManager.obtenerRol(username) == RolUsuario.ADMIN) {
                            "Contraseña de administrador incorrecta."
                        } else {
                            "Contraseña incorrecta. Intentos restantes: ${resultado.intentosRestantes} de ${SessionManager.MAX_INTENTOS}"
                        }
                    }
                    is ResultadoLogin.CuentaBloqueada -> {
                        password = ""
                        errorMsg = "CUENTA BLOQUEADA tras 3 intentos fallidos. Inicia sesión como Admin para desbloquearla."
                    }
                }
            },
            enabled = !cuentaBloqueada,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (cuentaBloqueada) "Cuenta Bloqueada" else "Entrar")
        }

        Spacer(modifier = Modifier.height(8.dp))

        TextButton(onClick = { onNavigateToRegister() }) {
            Text("Crear cuenta nueva")
        }

        if (errorMsg.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = errorMsg,
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
fun AdminScreen(onLogout: () -> Unit) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }

    var usuarios by remember { mutableStateOf(sessionManager.obtenerUsuariosNormales()) }
    var mensaje by remember { mutableStateOf("") }

    // Estados para diálogo de cambio de contraseña (usuario o Admin)
    var usuarioCambioClave by remember { mutableStateOf<String?>(null) }
    var esCambioClaveAdmin by remember { mutableStateOf(false) }
    var nuevaClave by remember { mutableStateOf("") }
    var confirmarClave by remember { mutableStateOf("") }
    var errorDialogoClave by remember { mutableStateOf("") }

    // Estado para diálogo de baja lógica
    var usuarioAEliminar by remember { mutableStateOf<String?>(null) }

    val validacionNuevaClave = remember(nuevaClave) {
        sessionManager.validarFortalezaPassword(nuevaClave)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Panel de Administrador", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Gestión de usuarios, claves y bloqueos", style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(onClick = {
                sessionManager.cerrarSesion()
                onLogout()
            }) {
                Text("Salir")
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = {
                esCambioClaveAdmin = true
                usuarioCambioClave = SessionManager.ADMIN_USER
                nuevaClave = ""
                confirmarClave = ""
                errorDialogoClave = ""
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Cambiar mi contraseña de Administrador", fontSize = 13.sp)
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (mensaje.isNotEmpty()) {
            Text(
                text = mensaje,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (usuarios.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Aún no hay cuentas de usuario registradas.")
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(usuarios) { user ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(user.username, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(
                                    text = when {
                                        user.eliminado -> "ELIMINADO (Baja lógica)"
                                        user.bloqueado -> "BLOQUEADO (3/3)"
                                        else -> "Activo (${user.intentosFallidos}/3 fallos)"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        user.eliminado || user.bloqueado -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.primary
                                    }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (user.eliminado) {
                                    Button(
                                        onClick = {
                                            if (sessionManager.restaurarUsuarioComoAdmin(user.username)) {
                                                usuarios = sessionManager.obtenerUsuariosNormales()
                                                mensaje = "Cuenta '${user.username}' reactivada."
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                                    ) {
                                        Text("Reactivar Cuenta", fontSize = 12.sp)
                                    }
                                } else {
                                    if (user.bloqueado) {
                                        Button(
                                            onClick = {
                                                if (sessionManager.desbloquearUsuarioComoAdmin(user.username)) {
                                                    usuarios = sessionManager.obtenerUsuariosNormales()
                                                    mensaje = "Cuenta '${user.username}' desbloqueada."
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                                        ) {
                                            Text("Desbloquear", fontSize = 12.sp)
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            esCambioClaveAdmin = false
                                            usuarioCambioClave = user.username
                                            nuevaClave = ""
                                            confirmarClave = ""
                                            errorDialogoClave = ""
                                        },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                                    ) {
                                        Text("Cambiar Clave", fontSize = 12.sp)
                                    }

                                    OutlinedButton(
                                        onClick = { usuarioAEliminar = user.username },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("Dar de Baja", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Diálogo para cambiar contraseña (a un usuario o al Admin)
    if (usuarioCambioClave != null) {
        AlertDialog(
            onDismissRequest = { usuarioCambioClave = null },
            title = {
                Text(
                    if (esCambioClaveAdmin) "Nueva clave de Administrador"
                    else "Cambiar clave de '${usuarioCambioClave}'"
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nuevaClave,
                        onValueChange = { nuevaClave = it; errorDialogoClave = "" },
                        label = { Text("Nueva contraseña segura") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmarClave,
                        onValueChange = { confirmarClave = it; errorDialogoClave = "" },
                        label = { Text("Confirmar nueva contraseña") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = if (validacionNuevaClave.esValida) "✓ Cumple todos los requisitos de seguridad"
                        else "✗ Requiere: 8+ caracteres, mayúscula, minúscula, número y símbolo",
                        fontSize = 11.sp,
                        color = if (validacionNuevaClave.esValida) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )

                    if (!esCambioClaveAdmin) {
                        Text(
                            "Al guardar, la cuenta quedará desbloqueada automáticamente.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    if (errorDialogoClave.isNotEmpty()) {
                        Text(errorDialogoClave, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            !validacionNuevaClave.esValida ->
                                errorDialogoClave = "La contraseña no es lo suficientemente segura."
                            nuevaClave != confirmarClave ->
                                errorDialogoClave = "Las contraseñas no coinciden."
                            esCambioClaveAdmin -> {
                                if (sessionManager.cambiarPasswordAdmin(nuevaClave)) {
                                    mensaje = "Contraseña de Administrador actualizada."
                                    usuarioCambioClave = null
                                } else {
                                    errorDialogoClave = "No se pudo actualizar la clave."
                                }
                            }
                            else -> {
                                val target = usuarioCambioClave!!
                                if (sessionManager.cambiarPasswordPorAdmin(target, nuevaClave)) {
                                    usuarios = sessionManager.obtenerUsuariosNormales()
                                    mensaje = "Clave de '$target' actualizada y cuenta desbloqueada."
                                    usuarioCambioClave = null
                                } else {
                                    errorDialogoClave = "No se pudo cambiar la contraseña."
                                }
                            }
                        }
                    },
                    enabled = validacionNuevaClave.esValida && nuevaClave == confirmarClave
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { usuarioCambioClave = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Diálogo de confirmación para baja lógica
    if (usuarioAEliminar != null) {
        AlertDialog(
            onDismissRequest = { usuarioAEliminar = null },
            title = { Text("Baja lógica de cuenta") },
            text = {
                Text("¿Seguro que deseas dar de baja al usuario '${usuarioAEliminar}'? Sus datos se conservarán en el historial, pero no podrá iniciar sesión hasta que un administrador lo reactive.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = usuarioAEliminar!!
                        if (sessionManager.eliminacionLogicaUsuario(target)) {
                            usuarios = sessionManager.obtenerUsuariosNormales()
                            mensaje = "Usuario '$target' dado de baja lógicamente."
                        }
                        usuarioAEliminar = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Confirmar Baja")
                }
            },
            dismissButton = {
                TextButton(onClick = { usuarioAEliminar = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}