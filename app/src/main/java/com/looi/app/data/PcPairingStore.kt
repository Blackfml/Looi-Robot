package com.looi.app.data

import android.content.Context
import android.content.SharedPreferences
import com.looi.app.model.PcLocalFlags
import com.looi.app.model.PcMode
import com.looi.app.model.PcPairing
import org.json.JSONObject

class PcPairingStore(context: Context) {
    private val prefs: SharedPreferences = SecurePrefs.open(context, "looi_pc_pairing_secure").also { secure ->
        SecurePrefs.migrateLegacy(context, "looi_pc_pairing", "looi_pc_pairing_secure", secure, setOf("token"))
    }

    fun load(): PcPairing? {
        val host = prefs.getString("host", "") ?: ""
        val token = prefs.getString("token", "") ?: ""
        val tls = prefs.getBoolean("tls", true)
        val fp = prefs.getString("fingerprint", "") ?: ""
        if (host.isBlank() || token.isBlank() || !tls || fp.isBlank()) return null
        return PcPairing(
            name = prefs.getString("name", "PC") ?: "PC",
            host = host,
            port = prefs.getInt("port", 8765),
            tls = tls,
            fingerprint = fp,
            token = token
        )
    }

    fun save(p: PcPairing) {
        prefs.edit()
            .putString("name", p.name).putString("host", p.host).putInt("port", p.port)
            .putBoolean("tls", p.tls).putString("fingerprint", p.fingerprint)
            .putString("token", p.token).apply()
    }

    fun clear() {
        val flags = loadFlags()
        prefs.edit().clear().apply()
        saveFlags(flags)
    }

    fun loadFlags(): PcLocalFlags = PcLocalFlags(
        mediaControl = prefs.getBoolean("allow_media", false),
        clipboard = prefs.getBoolean("allow_clipboard", false),
        openUrl = prefs.getBoolean("allow_open_url", false),
        healthyPause = prefs.getBoolean("healthy_pause", true),
        mode = PcMode.entries.firstOrNull { it.name == prefs.getString("mode", null) } ?: PcMode.ON_DEMAND,
        watchIntervalSec = prefs.getInt("watch_interval", 60).coerceIn(30, 300)
    )

    fun saveFlags(f: PcLocalFlags) {
        prefs.edit()
            .putBoolean("allow_media", f.mediaControl).putBoolean("allow_clipboard", f.clipboard)
            .putBoolean("allow_open_url", f.openUrl).putBoolean("healthy_pause", f.healthyPause)
            .putString("mode", f.mode.name).putInt("watch_interval", f.watchIntervalSec.coerceIn(30, 300))
            .apply()
    }

    companion object {
        private val TOKEN_REGEX = Regex("[A-Za-z0-9_-]{43,}")

        fun validate(p: PcPairing): Result<PcPairing> {
            val host = p.host.trim()
            val token = p.token.trim()
            val fp = p.fingerprint.trim()
            val name = p.name.trim().ifBlank { "PC" }
            return when {
                host.isBlank() || host.contains("://") || host.any { it.isWhitespace() } ->
                    Result.failure(IllegalArgumentException("Endereço do PC inválido."))
                p.port !in 1..65535 -> Result.failure(IllegalArgumentException("Porta inválida."))
                !TOKEN_REGEX.matches(token) ->
                    Result.failure(IllegalArgumentException("Token do PC inválido: use o token seguro de 256 bits gerado pelo agente."))
                !p.tls -> Result.failure(IllegalArgumentException("O pareamento exige TLS (wss). Conexão sem TLS não é permitida."))
                fp.isBlank() -> Result.failure(IllegalArgumentException("Informe o fingerprint TLS do PC."))
                else -> Result.success(PcPairing(name, host, p.port, true, fp, token))
            }
        }

        fun manual(name: String, host: String, port: Int, token: String, fingerprint: String): Result<PcPairing> =
            validate(PcPairing(name = name, host = host, port = port, tls = true, fingerprint = fingerprint, token = token))

        fun parseQr(raw: String): Result<PcPairing> = try {
            val o = JSONObject(raw.trim())
            val v = o.optInt("v", -1)
            if (v != 1) {
                Result.failure(IllegalArgumentException("Versão do QR não suportada."))
            } else {
                validate(
                    PcPairing(
                        name = o.optString("name", "PC"),
                        host = o.optString("host", ""),
                        port = o.optInt("port", 8765),
                        tls = o.optBoolean("tls", true),
                        fingerprint = o.optString("fingerprint", ""),
                        token = o.optString("token", "")
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("QR Code não é um pareamento LOOI válido."))
        }
    }
}
