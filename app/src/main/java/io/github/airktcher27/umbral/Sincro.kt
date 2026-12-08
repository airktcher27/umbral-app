package io.github.airktcher27.umbral

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Sincronización con el PC por ntfy. Mismo formato que windows/umbral/sincro.py:
 * JSON cifrado con AES-256-GCM; llave = PBKDF2-SHA256(clave, «umbral-sync-v1», 100 000 vueltas);
 * texto publicado = base64(nonce de 12 bytes + cifrado + etiqueta).
 * Código de enlace: umbral1|<tema de ntfy>|<clave>.
 */
object Sincro {
    private const val SAL = "umbral-sync-v1"
    private const val PREFIJO = "umbral1"

    @Volatile var estado = "apagada"
    @Volatile var ultimo = 0L

    private var hilo: Thread? = null
    @Volatile private var generacion = 0
    private var llaveCache: Pair<String, SecretKeySpec>? = null
    private val principal = Handler(Looper.getMainLooper())

    // ---------- código y cifrado ----------

    fun leerCodigo(texto: String): Pair<String, String>? {
        val p = texto.trim().split("|")
        return if (p.size == 3 && p[0] == PREFIJO && p[1].isNotBlank() && p[2].isNotBlank()) p[1] to p[2] else null
    }

    fun codigo(tema: String, clave: String) = "$PREFIJO|$tema|$clave"

    fun nuevoCodigo(): Pair<String, String> {
        val alfabeto = "abcdefghijkmnpqrstuvwxyz23456789"
        val r = SecureRandom()
        fun azar(n: Int) = (1..n).map { alfabeto[r.nextInt(alfabeto.length)] }.joinToString("")
        return "umbral-" + azar(14) to azar(20)
    }

    @Synchronized
    private fun llave(clave: String): SecretKeySpec {
        llaveCache?.let { if (it.first == clave) return it.second }
        val f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val k = f.generateSecret(PBEKeySpec(clave.toCharArray(), SAL.toByteArray(), 100_000, 256)).encoded
        return SecretKeySpec(k, "AES").also { llaveCache = clave to it }
    }

    private fun cifrar(json: String, k: SecretKeySpec): String {
        val nonce = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, nonce))
        return Base64.encodeToString(nonce + c.doFinal(json.toByteArray()), Base64.NO_WRAP)
    }

    private fun descifrar(texto: String, k: SecretKeySpec): JSONObject? = runCatching {
        val crudo = Base64.decode(texto.trim(), Base64.DEFAULT)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, crudo, 0, 12))
        JSONObject(String(c.doFinal(crudo, 12, crudo.size - 12)))
    }.getOrNull()

    // ---------- identidad y último mensaje ----------

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("umbral_sincro", Context.MODE_PRIVATE)

    fun dispositivo(ctx: Context): String {
        val p = prefs(ctx)
        p.getString("dispositivo", null)?.let { return it }
        val id = "android-" + (1..8).map { "0123456789abcdef"[SecureRandom().nextInt(16)] }.joinToString("")
        p.edit().putString("dispositivo", id).apply()
        return id
    }

    fun olvidarUltimo(ctx: Context) = prefs(ctx).edit().remove("ultimo_id").apply()

    private fun lista(a: Ajustes) = a.sincro && a.tema.isNotBlank() && a.clave.isNotBlank()

    // ---------- publicar ----------

    fun publicar(ctx: Context, msg: JSONObject) {
        val a = Almacen.actual.ajustes
        if (!lista(a)) return
        msg.put("v", 1).put("de", dispositivo(ctx)).put("t", System.currentTimeMillis())
        Thread {
            repeat(3) {
                try {
                    val texto = cifrar(msg.toString(), llave(a.clave))
                    val con = URL("${a.servidor.trimEnd('/')}/${a.tema}").openConnection() as HttpURLConnection
                    con.requestMethod = "POST"
                    con.doOutput = true
                    con.connectTimeout = 10_000
                    con.readTimeout = 10_000
                    con.outputStream.use { it.write(texto.toByteArray()) }
                    val codigo = con.responseCode
                    con.disconnect()
                    if (codigo in 200..299) return@Thread
                } catch (_: Exception) {
                }
                Thread.sleep(3_000)
            }
        }.start()
    }

    // ---------- escuchar ----------

    /** Arranca (o reinicia) la escucha. `alRecibir` se llama en el hilo principal. */
    fun iniciar(ctx: Context, alRecibir: (JSONObject) -> Unit) {
        val gen = ++generacion
        val a = Almacen.actual.ajustes
        if (!lista(a)) {
            estado = "apagada"
            return
        }
        val app = ctx.applicationContext
        estado = "conectando…"
        hilo = Thread {
            var espera = 2_000L
            while (gen == generacion) {
                val aj = Almacen.actual.ajustes
                if (!lista(aj)) break
                val desde = prefs(app).getString("ultimo_id", null) ?: "12h"
                try {
                    val k = llave(aj.clave)
                    val con = URL("${aj.servidor.trimEnd('/')}/${aj.tema}/json?since=$desde").openConnection() as HttpURLConnection
                    con.connectTimeout = 10_000
                    con.readTimeout = 90_000 // ntfy manda un «keepalive» cada ~45 s
                    con.inputStream.bufferedReader().use { r ->
                        estado = "conectada"
                        espera = 2_000L
                        while (gen == generacion) {
                            val linea = r.readLine() ?: break
                            if (linea.isBlank()) continue
                            val ev = runCatching { JSONObject(linea) }.getOrNull() ?: continue
                            if (ev.optString("event") != "message") continue
                            prefs(app).edit().putString("ultimo_id", ev.optString("id")).apply()
                            val msg = descifrar(ev.optString("message"), k) ?: continue
                            ultimo = System.currentTimeMillis()
                            principal.post { alRecibir(msg) }
                        }
                    }
                    con.disconnect()
                } catch (e: Exception) {
                    estado = "sin conexión (${e.javaClass.simpleName})"
                }
                if (gen != generacion) break
                Thread.sleep(espera)
                espera = (espera * 2).coerceAtMost(60_000L)
            }
        }.also { it.isDaemon = true; it.start() }
    }

    fun detener() {
        generacion++
        hilo = null
        estado = "apagada"
    }
}
