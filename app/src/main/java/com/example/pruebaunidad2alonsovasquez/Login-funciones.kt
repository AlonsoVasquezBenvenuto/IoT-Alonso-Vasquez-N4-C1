package com.example.pruebaunidad2alonsovasquez

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.gson.Gson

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

data class RespaldoSensores(
    val datos: SensorData,
    val timestampMillis: Long
)

sealed class ResultadoLogin {
    data class Exito(val username: String, val rol: RolUsuario) : ResultadoLogin()
    object UsuarioNoExiste : ResultadoLogin()
    object CuentaEliminada : ResultadoLogin()
    object CuentaBloqueada : ResultadoLogin()
    data class ClaveIncorrecta(val intentosRestantes: Int) : ResultadoLogin()
}

class SessionManager(context: Context) {
    private val appContext = context.applicationContext
    private val gson = Gson()

    private val masterKey = MasterKey.Builder(appContext)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs = EncryptedSharedPreferences.create(
        appContext,
        "secure_prefs_v2",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    companion object {
        const val MAX_INTENTOS = 3
        const val ADMIN_USER = "Admin"
        private const val ADMIN_PASS_INICIAL = "Admin@2026!"
        private const val SESSION_TIMEOUT_MS = 15 * 60 * 1000L // 15 minutos
        private const val KEY_BACKUP_SENSOR = "backup_sensor_json"
        private const val KEY_BACKUP_TIME = "backup_sensor_timestamp"
    }

    init {
        if (!existeUsuario(ADMIN_USER)) {
            val hashAdmin = PasswordHasher.hashPassword(ADMIN_PASS_INICIAL)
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

    fun registrarUsuarioNormal(username: String, password: String): Boolean {
        val userLimpio = username.trim()
        if (userLimpio.isEmpty()) return false
        if (userLimpio.equals(ADMIN_USER, ignoreCase = true)) return false
        if (existeUsuario(userLimpio)) return false
        if (!validarFortalezaPassword(password).esValida) return false

        val hashSeguro = PasswordHasher.hashPassword(password)
        val listaActual = obtenerNombresUsuariosNormales().toMutableSet()
        listaActual.add(userLimpio)

        prefs.edit()
            .putString("user_$userLimpio", hashSeguro)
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
        if (userLimpio.isEmpty() || obtenerRol(userLimpio) == RolUsuario.ADMIN) return false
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

        return if (PasswordHasher.verifyPassword(password, hashGuardado)) {
            prefs.edit()
                .putInt("intentos_$userLimpio", 0)
                .putString("sesion_usuario", userLimpio)
                .putString("sesion_rol", rol.name)
                .putLong("sesion_actividad", System.currentTimeMillis())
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

    /**
     * Verifica si la sesión activa sigue vigente y renueva el timestamp de actividad.
     */
    fun verificarYRenovarSesion(): Boolean {
        val usuario = prefs.getString("sesion_usuario", null) ?: return false
        if (estaBloqueado(usuario) || estaEliminado(usuario)) {
            cerrarSesion()
            return false
        }
        val ultimaActividad = prefs.getLong("sesion_actividad", 0L)
        if (System.currentTimeMillis() - ultimaActividad > SESSION_TIMEOUT_MS) {
            cerrarSesion()
            return false
        }
        prefs.edit().putLong("sesion_actividad", System.currentTimeMillis()).apply()
        return true
    }

    // --- RESPALDO LOCAL CIFRADO (MODO SIN CONEXIÓN) ---

    fun guardarRespaldoSensores(datos: SensorData) {
        if (!datos.esLecturaValida()) return
        val json = gson.toJson(datos)
        prefs.edit()
            .putString(KEY_BACKUP_SENSOR, json)
            .putLong(KEY_BACKUP_TIME, System.currentTimeMillis())
            .apply()
    }

    fun obtenerRespaldoSensores(): RespaldoSensores? {
        val json = prefs.getString(KEY_BACKUP_SENSOR, null) ?: return null
        val timestamp = prefs.getLong(KEY_BACKUP_TIME, 0L)
        return try {
            val datos = gson.fromJson(json, SensorData::class.java)
            if (datos != null && datos.esLecturaValida() && timestamp > 0L) {
                RespaldoSensores(datos, timestamp)
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    // --- GESTIÓN DE USUARIOS POR ADMINISTRADOR ---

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
        if (!verificarYRenovarSesion()) return false
        if (prefs.getString("sesion_rol", null) != RolUsuario.ADMIN.name) return false

        val userLimpio = usernameUsuario.trim()
        if (!existeUsuario(userLimpio)) return false

        prefs.edit()
            .putInt("intentos_$userLimpio", 0)
            .putBoolean("bloqueado_$userLimpio", false)
            .apply()
        return true
    }

    fun cambiarPasswordPorAdmin(usernameUsuario: String, nuevaPassword: String): Boolean {
        if (!verificarYRenovarSesion()) return false
        if (prefs.getString("sesion_rol", null) != RolUsuario.ADMIN.name) return false

        val userLimpio = usernameUsuario.trim()
        if (!existeUsuario(userLimpio) || obtenerRol(userLimpio) == RolUsuario.ADMIN) return false
        if (!validarFortalezaPassword(nuevaPassword).esValida) return false

        val nuevoHash = PasswordHasher.hashPassword(nuevaPassword)
        prefs.edit()
            .putString("user_$userLimpio", nuevoHash)
            .putInt("intentos_$userLimpio", 0)
            .putBoolean("bloqueado_$userLimpio", false)
            .apply()
        return true
    }

    fun cambiarPasswordAdmin(nuevaPassword: String): Boolean {
        if (!verificarYRenovarSesion()) return false
        if (prefs.getString("sesion_rol", null) != RolUsuario.ADMIN.name) return false
        if (!validarFortalezaPassword(nuevaPassword).esValida) return false

        val nuevoHash = PasswordHasher.hashPassword(nuevaPassword)
        prefs.edit()
            .putString("user_$ADMIN_USER", nuevoHash)
            .apply()
        return true
    }

    fun eliminacionLogicaUsuario(usernameUsuario: String): Boolean {
        if (!verificarYRenovarSesion()) return false
        if (prefs.getString("sesion_rol", null) != RolUsuario.ADMIN.name) return false

        val userLimpio = usernameUsuario.trim()
        if (!existeUsuario(userLimpio) || obtenerRol(userLimpio) == RolUsuario.ADMIN) return false

        prefs.edit()
            .putBoolean("eliminado_$userLimpio", true)
            .apply()
        return true
    }

    fun restaurarUsuarioComoAdmin(usernameUsuario: String): Boolean {
        if (!verificarYRenovarSesion()) return false
        if (prefs.getString("sesion_rol", null) != RolUsuario.ADMIN.name) return false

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
            .remove("sesion_actividad")
            .apply()
    }

    private fun obtenerNombresUsuariosNormales(): Set<String> {
        return prefs.getStringSet("lista_usuarios", emptySet()) ?: emptySet()
    }
}