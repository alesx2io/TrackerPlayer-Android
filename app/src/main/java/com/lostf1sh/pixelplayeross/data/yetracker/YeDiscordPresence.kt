package com.lostf1sh.pixelplayeross.data.yetracker

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

/**
 * Ye Player: "In ascolto su Ye Player" nello stato di Discord, con il metodo ufficiale del
 * Discord Social SDK (lo stesso di Metrolist).
 *
 * 1. Si apre il dialogo "Autorizza" nell'app di Discord (OAuth2 con PKCE, scope
 *    `openid sdk.social_layer_presence`), senza password e senza il token dell'account.
 * 2. Discord torna a `yeplayer-auth://discord/callback` con un codice, che si scambia con una
 *    chiave OAuth (access + refresh), salvata cifrata solo sul telefono.
 * 3. Ci si collega al gateway di Discord con `Bearer <chiave>` e si pubblica l'attività.
 */
object YeDiscordPresence {
    /** ID dell'applicazione "Ye Player" nel Discord Developer Portal (Social SDK attivo). */
    const val APP_ID = "1578392320989073469"

    private const val FILE = "ye_discord_secure"
    private const val GATEWAY = "wss://gateway.discord.gg/?v=10&encoding=json"
    private const val API = "https://discord.com/api/v10"
    private const val AUTHORIZE = "https://discord.com/oauth2/authorize"
    const val REDIRECT_URI = "yeplayer-auth://discord/callback"
    private const val SCOPES = "openid sdk.social_layer_presence"

    enum class State { OFF, DISCONNECTED, CONNECTING, CONNECTED, AUTHORIZING, EXPIRED, ERROR }

    data class Track(
        val id: String,
        val title: String,
        val artist: String,
        val album: String,
        val section: String = "",
        val coverUrl: String?,
        val durationMs: Long,
        val positionMs: Long,
        val playing: Boolean,
    )

    val isConfigured: Boolean get() = APP_ID.isNotBlank()

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()
    private val _username = MutableStateFlow<String?>(null)
    /** Nome dell'account collegato; null se non è collegato. */
    val username: StateFlow<String?> = _username.asStateFlow()
    private val _state = MutableStateFlow(State.OFF)
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .pingInterval(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private var prefs: SharedPreferences? = null
    private var socket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var idleJob: Job? = null
    private var lastSeq: Int? = null
    private var ready = false
    private var lastTrack: Track? = null
    private var lastStartMs = 0L
    private var userStatus = "online"
    private val coverCache = HashMap<String, String?>()

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        prefs = runCatching {
            val key = MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(
                app, FILE, key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.getOrNull()
        val p = prefs ?: return
        // Il vecchio metodo con il token dell'account non c'è più: si cancella se era rimasto.
        if (p.contains("token")) p.edit().remove("token").apply()
        _enabled.value = p.getBoolean("enabled", false)
        _username.value = p.getString("username", null)?.takeIf { refreshToken() != null }
        _state.value = if (_enabled.value && refreshToken() != null) State.DISCONNECTED else State.OFF
    }

    private fun accessToken(): String? = prefs?.getString("access", null)?.takeIf { it.isNotBlank() }
    private fun refreshToken(): String? = prefs?.getString("refresh", null)?.takeIf { it.isNotBlank() }

    // --- Autorizzazione (OAuth2 + PKCE) ----------------------------------------------------

    /** Apre il dialogo "Autorizza" nell'app di Discord (o nel browser se non è installata). */
    fun startLogin(context: Context) {
        init(context)
        if (!isConfigured) return
        val verifier = randomUrlSafe(64)
        val challenge = base64Url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        val stateValue = randomUrlSafe(16)
        prefs?.edit()?.putString("pkce_verifier", verifier)?.putString("pkce_state", stateValue)?.apply()
        val query = Uri.parse(AUTHORIZE).buildUpon()
            .appendQueryParameter("client_id", APP_ID)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("scope", SCOPES)
            .appendQueryParameter("state", stateValue)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", challenge)
            .build().toString()
        val inApp = Uri.parse(query.replace("https://discord.com", "discord://action"))
        _state.value = State.AUTHORIZING
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, inApp).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(query)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Ritorno da Discord: si controlla lo stato e si scambia il codice con la chiave. */
    fun handleCallback(context: Context, uri: Uri, onDone: (Boolean) -> Unit) {
        init(context)
        val p = prefs ?: return onDone(false)
        val expected = p.getString("pkce_state", null)
        val verifier = p.getString("pkce_verifier", null)
        p.edit().remove("pkce_state").remove("pkce_verifier").apply()
        val code = uri.getQueryParameter("code")
        if (expected == null || verifier == null || uri.getQueryParameter("state") != expected || code.isNullOrBlank()) {
            _state.value = if (refreshToken() != null) State.DISCONNECTED else State.OFF
            return onDone(false)
        }
        scope.launch {
            val ok = exchange(
                FormBody.Builder()
                    .add("client_id", APP_ID)
                    .add("grant_type", "authorization_code")
                    .add("code", code)
                    .add("redirect_uri", REDIRECT_URI)
                    .add("code_verifier", verifier)
                    .build()
            )
            if (ok) {
                p.edit().putBoolean("enabled", true).apply()
                _enabled.value = true
                _state.value = State.DISCONNECTED
                fetchUsername()
                lastTrack?.let { update(it) }
            } else {
                _state.value = State.ERROR
            }
            launch(Dispatchers.Main) { onDone(ok) }
        }
    }

    /** Scambio codice/refresh con la chiave OAuth; salva access, refresh e scadenza. */
    private fun exchange(form: FormBody): Boolean = runCatching {
        client.newCall(Request.Builder().url("$API/oauth2/token").post(form).build()).execute().use { response ->
            if (!response.isSuccessful) return@use false
            val json = JSONObject(response.body.string())
            val access = json.optString("access_token")
            if (access.isBlank()) return@use false
            prefs?.edit()
                ?.putString("access", access)
                ?.putString("refresh", json.optString("refresh_token").ifBlank { refreshToken().orEmpty() })
                ?.putLong("expires_at", System.currentTimeMillis() + json.optLong("expires_in", 604800L) * 1000L)
                ?.apply()
            true
        }
    }.getOrDefault(false)

    /** Rinnova la chiave se scade entro 10 minuti (dura circa una settimana). */
    private fun freshAccessToken(): String? {
        val expiresAt = prefs?.getLong("expires_at", 0L) ?: 0L
        if (accessToken() != null && System.currentTimeMillis() < expiresAt - 10 * 60_000L) return accessToken()
        val refresh = refreshToken() ?: return null
        val ok = exchange(
            FormBody.Builder()
                .add("client_id", APP_ID)
                .add("grant_type", "refresh_token")
                .add("refresh_token", refresh)
                .build()
        )
        if (!ok) {
            _state.value = State.EXPIRED
            return null
        }
        return accessToken()
    }

    fun logout() {
        prefs?.edit()?.remove("access")?.remove("refresh")?.remove("expires_at")?.remove("username")
            ?.putBoolean("enabled", false)?.apply()
        _username.value = null
        _enabled.value = false
        disconnect()
        _state.value = State.OFF
    }

    fun setEnabled(value: Boolean) {
        prefs?.edit()?.putBoolean("enabled", value)?.apply()
        _enabled.value = value
        if (!value) {
            clearActivity()
            disconnect()
            _state.value = State.OFF
        } else {
            _state.value = if (refreshToken() != null) State.DISCONNECTED else State.OFF
            lastTrack?.let { update(it) }
        }
    }

    /** Chiamato dal servizio di riproduzione a ogni cambio di brano, play/pausa o salto. */
    fun update(track: Track?) {
        lastTrack = track
        if (!isConfigured || !_enabled.value || refreshToken() == null) return
        scope.launch {
            if (track == null || !track.playing) {
                clearActivity()
                // Dopo qualche minuto di pausa ci si scollega dal gateway.
                idleJob?.cancel()
                idleJob = scope.launch { delay(5 * 60_000L); disconnect() }
                return@launch
            }
            idleJob?.cancel()
            ensureConnected()
            if (ready) sendPresence(track)
        }
    }

    // --- Gateway ---------------------------------------------------------------------------

    private fun ensureConnected() {
        synchronized(this) { if (socket != null) return }
        val token = freshAccessToken() ?: return
        synchronized(this) {
            if (socket != null) return
            _state.value = State.CONNECTING
            ready = false
            socket = client.newWebSocket(Request.Builder().url(GATEWAY).build(), object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) = handle(webSocket, token, text)
                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = onLost(webSocket, code)
                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = onLost(webSocket, -1)
            })
        }
    }

    private fun handle(ws: WebSocket, token: String, text: String) {
        val msg = runCatching { JSONObject(text) }.getOrNull() ?: return
        if (!msg.isNull("s")) lastSeq = msg.optInt("s")
        when (msg.optInt("op")) {
            10 -> { // Hello: si avvia il battito e ci si identifica con la chiave OAuth.
                val interval = msg.getJSONObject("d").optLong("heartbeat_interval", 41_250L)
                heartbeatJob?.cancel()
                heartbeatJob = scope.launch {
                    delay((interval * Math.random()).toLong())
                    while (isActive) {
                        ws.send(JSONObject().put("op", 1).put("d", lastSeq ?: JSONObject.NULL).toString())
                        delay(interval)
                    }
                }
                val identify = JSONObject()
                    .put("op", 2)
                    .put("d", JSONObject()
                        .put("token", "Bearer $token")
                        .put("intents", 0)
                        .put("compress", false)
                        .put("properties", JSONObject()
                            .put("os", "Android")
                            .put("browser", "Discord Android")
                            .put("device", APP_ID)))
                ws.send(identify.toString())
            }
            0 -> if (msg.optString("t") == "READY") {
                val d = msg.optJSONObject("d")
                d?.optJSONObject("user")?.let { saveUser(it) }
                userStatus = d?.optJSONArray("sessions")?.let { sessions ->
                    (0 until sessions.length()).map { sessions.getJSONObject(it).optString("status") }
                        .firstOrNull { it in setOf("online", "idle", "dnd") }
                } ?: "online"
                ready = true
                _state.value = State.CONNECTED
                lastTrack?.takeIf { it.playing }?.let { scope.launch { sendPresence(it) } }
            }
            7 -> ws.close(4000, "reconnect")
            9 -> ws.close(4000, "invalid session")
        }
    }

    private fun onLost(ws: WebSocket, code: Int) {
        synchronized(this) { if (socket === ws) socket = null }
        heartbeatJob?.cancel()
        ready = false
        if (code == 4004) {
            // Chiave non più valida: la prossima volta si prova a rinnovarla.
            prefs?.edit()?.putLong("expires_at", 0L)?.apply()
        }
        if (!_enabled.value) return
        if (_state.value != State.EXPIRED) _state.value = State.DISCONNECTED
        if (lastTrack?.playing == true) scope.launch { delay(5_000); lastTrack?.let { update(it) } }
    }

    private fun disconnect() {
        heartbeatJob?.cancel()
        synchronized(this) {
            socket?.close(1000, null)
            socket = null
        }
        ready = false
        if (_state.value == State.CONNECTED || _state.value == State.CONNECTING) _state.value = State.DISCONNECTED
    }

    private fun clearActivity() {
        if (!ready) return
        socket?.send(presencePayload(JSONArray()).toString())
    }

    private fun presencePayload(activities: JSONArray) = JSONObject()
        .put("op", 3)
        .put("d", JSONObject()
            .put("since", 0)
            .put("activities", activities)
            .put("status", userStatus)
            .put("afk", false))

    private fun sendPresence(track: Track) {
        val style = YeDiscordStylePrefs.style.value
        // Sezioni scelte come "private": niente stato mentre si ascoltano.
        // Un brano può stare in più sezioni ("Unreleased; Best Of"): basta che una sia privata.
        val sections = com.lostf1sh.pixelplayeross.utils.GenreParser.split(track.section)
        if (sections.any { section -> style.hiddenSections.any { it.equals(section, ignoreCase = true) } }) {
            clearActivity()
            return
        }
        val start = System.currentTimeMillis() - track.positionMs
        lastStartMs = start
        val activity = JSONObject()
            .put("name", "Ye Player")
            .put("type", 2) // "In ascolto"
            .put("application_id", APP_ID)
            .put("created_at", System.currentTimeMillis())
        style.render(style.line1, track).take(128).takeIf { it.length >= 2 }?.let { activity.put("details", it) }
        style.render(style.line2, track).take(128).takeIf { it.length >= 2 }?.let { activity.put("state", it) }
        val assets = JSONObject()
        if (style.showCover) coverAsset(track.coverUrl)?.let { assets.put("large_image", it) }
        style.render(style.coverText, track).take(128).takeIf { it.length >= 2 }?.let { assets.put("large_text", it) }
        if (assets.length() > 0) activity.put("assets", assets)
        if (style.showTime && track.durationMs > 0) {
            activity.put("timestamps", JSONObject().put("start", start).put("end", start + track.durationMs))
        }
        val buttons = style.buttons()
        if (buttons.isNotEmpty()) {
            activity.put("buttons", JSONArray(buttons.map { it.first }))
            activity.put("metadata", JSONObject().put("button_urls", JSONArray(buttons.map { it.second })))
        }
        socket?.send(presencePayload(JSONArray().put(activity)).toString())
    }

    /** Il brano in riproduzione (per l'anteprima nelle impostazioni). */
    fun currentTrack(): Track? = lastTrack

    private var resendJob: Job? = null

    /**
     * Rimanda lo stato attuale dopo un cambio di stile, con un attimo di attesa: scrivendo nei
     * campi non parte un aggiornamento a ogni lettera (Discord limita la frequenza).
     */
    fun resend() {
        resendJob?.cancel()
        resendJob = scope.launch {
            delay(1_500)
            val track = lastTrack ?: return@launch
            if (!ready || !track.playing) return@launch
            val position = if (lastStartMs > 0) System.currentTimeMillis() - lastStartMs else track.positionMs
            sendPresence(track.copy(positionMs = position))
        }
    }

    /** La copertina passa dal proxy di Discord ("mp:external/..."). */
    private fun coverAsset(url: String?): String? {
        if (url.isNullOrBlank() || !url.startsWith("http")) return null
        coverCache[url]?.let { return it }
        val token = accessToken() ?: return null
        val result = runCatching {
            val body = JSONObject().put("urls", JSONArray().put(url)).toString()
                .toRequestBody("application/json".toMediaType())
            client.newCall(
                Request.Builder().url("https://discord.com/api/v9/applications/$APP_ID/external-assets")
                    .header("Authorization", "Bearer $token")
                    .post(body).build()
            ).execute().use { response ->
                if (!response.isSuccessful) return@use null
                JSONArray(response.body.string()).optJSONObject(0)
                    ?.optString("external_asset_path")?.takeIf { it.isNotBlank() }?.let { "mp:$it" }
            }
        }.getOrNull()
        coverCache[url] = result
        return result
    }

    private fun fetchUsername() {
        val token = accessToken() ?: return
        runCatching {
            client.newCall(Request.Builder().url("$API/users/@me").header("Authorization", "Bearer $token").build())
                .execute().use { response ->
                    if (response.isSuccessful) saveUser(JSONObject(response.body.string()))
                }
        }
    }

    private fun saveUser(user: JSONObject) {
        val name = user.optString("global_name").takeIf { it.isNotBlank() && it != "null" }
            ?: user.optString("username").takeIf { it.isNotBlank() } ?: return
        _username.value = name
        prefs?.edit()?.putString("username", name)?.apply()
    }

    private fun randomUrlSafe(bytes: Int): String = base64Url(ByteArray(bytes).also { SecureRandom().nextBytes(it) })

    private fun base64Url(data: ByteArray): String =
        Base64.encodeToString(data, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
}
