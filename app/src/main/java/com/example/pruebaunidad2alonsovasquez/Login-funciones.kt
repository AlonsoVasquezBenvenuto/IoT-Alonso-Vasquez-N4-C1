package com.example.pruebaunidad2alonsovasquez

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

enum class RolUsuario {
    ADMIN,
    USUARIO
}

data class InfoUsuario(
    val username: String,
    val rol: RolUsuario,
    val bloqueado: Boolean,
    val intentosFallidos: Int,
    val eliminado: Boolean
)

data class ValidacionPassword(
    val tieneLongitud: Boolean,
    val tieneMayuscula: Boolean,
    val tieneMinuscula: Boolean,
    val tieneNumero: Boolean,
    val tieneEspecial: Boolean
) {
    val esValida: Boolean
        get() = tieneLongitud && tieneMayuscula && tieneMinuscula && tieneNumero && tieneEspecial
}

sealed class ResultadoLogin {
    data class Exito(val username: String, val rol: RolUsuario) : ResultadoLogin()
    object UsuarioNoExiste : ResultadoLogin()
    object CuentaEliminada : ResultadoLogin()
    object CuentaBloqueada : ResultadoLogin()
    data class ClaveIncorrecta(val intentosRestantes: Int) : ResultadoLogin()
}

class SessionManager(context: Context) {
    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        context,
        "secure_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    companion object {
        const val MAX_INTENTOS = 3
        const val ADMIN_USER = "Admin"
        const val ADMIN_PASS_DEFAULT = "Admin@2026!"
        private const val SALT = "SmartPlant_IoT_Salt_2026"
    }

    init {
        // Crea automáticamente la cuenta única de Administrador si no existe
        if (!existeUsuario(ADMIN_USER)) {
            val hashAdmin = (ADMIN_PASS_DEFAULT + SALT).sha256()
            prefs.edit()
                .putString("user_$ADMIN_USER", hashAdmin)
                .putString("rol_$ADMIN_USER", RolUsuario.ADMIN.name)
                .putInt("intentos_$ADMIN_USER", 0)
                .putBoolean("bloqueado_$ADMIN_USER", false)
                .putBoolean("eliminado_$ADMIN_USER", false)
                .apply()
        }
    }

    fun validarFortalezaPassword(password: String): ValidacionPassword {
        return ValidacionPassword(
            tieneLongitud = password.length >= 8,
            tieneMayuscula = password.any { it.isUpperCase() },
            tieneMinuscula = password.any { it.isLowerCase() },
            tieneNumero = password.any { it.isDigit() },
            tieneEspecial = password.any { !it.isLetterOrDigit() }
        )
    }

    // Solo crea cuentas con rol USUARIO
    fun registrarUsuarioNormal(username: String, password: String): Boolean {
        val userLimpio = username.trim()
        if (userLimpio.isEmpty()) return false
        if (userLimpio.equals(ADMIN_USER, ignoreCase = true)) return false
        if (existeUsuario(userLimpio)) return false
        if (!validarFortalezaPassword(password).esValida) return false

        val hashConSalt = (password + SALT).sha256()
        val listaActual = obtenerNombresUsuariosNormales().toMutableSet()
        listaActual.add(userLimpio)

        prefs.edit()
            .putString("user_$userLimpio", hashConSalt)
            .putString("rol_$userLimpio", RolUsuario.USUARIO.name)
            .putInt("intentos_$userLimpio", 0)
            .putBoolean("bloqueado_$userLimpio", false)
            .putBoolean("eliminado_$userLimpio", false)
            .putStringSet("lista_usuarios", listaActual)
            .apply()
        return true
    }

    fun existeUsuario(username: String): Boolean {
        return prefs.contains("user_${username.trim()}")
    }

    fun obtenerRol(username: String): RolUsuario {
        val rolStr = prefs.getString("rol_${username.trim()}", RolUsuario.USUARIO.name)
        return try {
            RolUsuario.valueOf(rolStr ?: RolUsuario.USUARIO.name)
        } catch (e: Exception) {
            RolUsuario.USUARIO
        }
    }

    fun estaBloqueado(username: String): Boolean {
        val userLimpio = username.trim()
        if (userLimpio.isEmpty()) return false
        if (obtenerRol(userLimpio) == RolUsuario.ADMIN) return false
        return prefs.getBoolean("bloqueado_$userLimpio", false)
    }

    fun estaEliminado(username: String): Boolean {
        val userLimpio = username.trim()
        if (userLimpio.isEmpty() || obtenerRol(userLimpio) == RolUsuario.ADMIN) return false
        return prefs.getBoolean("eliminado_$userLimpio", false)
    }

    fun autenticar(username: String, password: String): ResultadoLogin {
        val userLimpio = username.trim()
        val hashGuardado = prefs.getString("user_$userLimpio", null)
            ?: return ResultadoLogin.UsuarioNoExiste

        val rol = obtenerRol(userLimpio)

        if (rol == RolUsuario.USUARIO && estaEliminado(userLimpio)) {
            return ResultadoLogin.CuentaEliminada
        }

        if (rol == RolUsuario.USUARIO && estaBloqueado(userLimpio)) {
            return ResultadoLogin.CuentaBloqueada
        }

        val hashIngresado = (password + SALT).sha256()
        return if (hashGuardado == hashIngresado) {
            prefs.edit()
                .putInt("intentos_$userLimpio", 0)
                .putString("sesion_usuario", userLimpio)
                .putString("sesion_rol", rol.name)
                .apply()
            ResultadoLogin.Exito(userLimpio, rol)
        } else {
            if (rol == RolUsuario.ADMIN) {
                return ResultadoLogin.ClaveIncorrecta(MAX_INTENTOS)
            }

            val nuevosFallidos = prefs.getInt("intentos_$userLimpio", 0) + 1
            val bloquearAhora = nuevosFallidos >= MAX_INTENTOS
            prefs.edit()
                .putInt("intentos_$userLimpio", nuevosFallidos)
                .putBoolean("bloqueado_$userLimpio", bloquearAhora)
                .apply()

            if (bloquearAhora) {
                ResultadoLogin.CuentaBloqueada
            } else {
                ResultadoLogin.ClaveIncorrecta(MAX_INTENTOS - nuevosFallidos)
            }
        }
    }

    fun obtenerUsuariosNormales(): List<InfoUsuario> {
        return obtenerNombresUsuariosNormales().map { nombre ->
            InfoUsuario(
                username = nombre,
                rol = RolUsuario.USUARIO,
                bloqueado = prefs.getBoolean("bloqueado_$nombre", false),
                intentosFallidos = prefs.getInt("intentos_$nombre", 0),
                eliminado = prefs.getBoolean("eliminado_$nombre", false)
            )
        }.sortedBy { it.username.lowercase() }
    }

    fun desbloquearUsuarioComoAdmin(usernameUsuario: String): Boolean {
        val rolActual = prefs.getString("sesion_rol", null)
        if (rolActual != RolUsuario.ADMIN.name) return false

        val userLimpio = usernameUsuario.trim()
        if (!existeUsuario(userLimpio)) return false

        prefs.edit()
            .putInt("intentos_$userLimpio", 0)
            .putBoolean("bloqueado_$userLimpio", false)
            .apply()
        return true
    }

    fun cambiarPasswordPorAdmin(usernameUsuario: String, nuevaPassword: String): Boolean {
        val rolActual = prefs.getString("sesion_rol", null)
        if (rolActual != RolUsuario.ADMIN.name) return false

        val userLimpio = usernameUsuario.trim()
        if (!existeUsuario(userLimpio) || obtenerRol(userLimpio) == RolUsuario.ADMIN) return false
        if (!validarFortalezaPassword(nuevaPassword).esValida) return false

        val nuevoHash = (nuevaPassword + SALT).sha256()
        prefs.edit()
            .putString("user_$userLimpio", nuevoHash)
            .putInt("intentos_$userLimpio", 0)
            .putBoolean("bloqueado_$userLimpio", false)
            .apply()
        return true
    }

    fun cambiarPasswordAdmin(nuevaPassword: String): Boolean {
        val rolActual = prefs.getString("sesion_rol", null)
        if (rolActual != RolUsuario.ADMIN.name) return false
        if (!validarFortalezaPassword(nuevaPassword).esValida) return false

        val nuevoHash = (nuevaPassword + SALT).sha256()
        prefs.edit()
            .putString("user_$ADMIN_USER", nuevoHash)
            .apply()
        return true
    }

    // Eliminación LÓGICA: conserva el registro y credenciales, pero deshabilita el acceso
    fun eliminacionLogicaUsuario(usernameUsuario: String): Boolean {
        val rolActual = prefs.getString("sesion_rol", null)
        if (rolActual != RolUsuario.ADMIN.name) return false

        val userLimpio = usernameUsuario.trim()
        if (!existeUsuario(userLimpio) || obtenerRol(userLimpio) == RolUsuario.ADMIN) return false

        prefs.edit()
            .putBoolean("eliminado_$userLimpio", true)
            .apply()
        return true
    }

    // Reactivar cuenta dada de baja lógicamente
    fun restaurarUsuarioComoAdmin(usernameUsuario: String): Boolean {
        val rolActual = prefs.getString("sesion_rol", null)
        if (rolActual != RolUsuario.ADMIN.name) return false

        val userLimpio = usernameUsuario.trim()
        if (!existeUsuario(userLimpio)) return false

        prefs.edit()
            .putBoolean("eliminado_$userLimpio", false)
            .putBoolean("bloqueado_$userLimpio", false)
            .putInt("intentos_$userLimpio", 0)
            .apply()
        return true
    }

    fun cerrarSesion() {
        prefs.edit()
            .remove("sesion_usuario")
            .remove("sesion_rol")
            .apply()
    }

    fun saveToken(token: String) {
        prefs.edit().putString("auth_token", token).apply()
    }

    fun getToken(): String? = prefs.getString("auth_token", null)

    fun clear() = prefs.edit().clear().apply()

    private fun obtenerNombresUsuariosNormales(): Set<String> {
        return prefs.getStringSet("lista_usuarios", emptySet()) ?: emptySet()
    }
}