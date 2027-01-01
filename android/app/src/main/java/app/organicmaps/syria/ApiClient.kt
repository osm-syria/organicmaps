package app.organicmaps.syria

import android.content.Context
import android.os.Build
import androidx.annotation.WorkerThread
import app.organicmaps.BuildConfig
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/** Error answered by the tracking API (HTTP status + server message). */
class ApiException(val status: Int, message: String) : IOException(message)

/** Blocking client for the Syria Organic Maps tracking API. Call from a worker thread. */
object ApiClient {
    private val JSON = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    val baseUrl: String
        get() = SyriaServer.apiUrl

    @JvmStatic
    fun deviceJson(context: Context): JSONObject = JSONObject()
        .put("id", SyriaPrefs.deviceId(context))
        .put("flavor", BuildConfig.FLAVOR)
        .put("model", Build.MODEL)
        .put("osVersion", Build.VERSION.RELEASE)
        .put("appVersion", BuildConfig.VERSION_NAME)

    /** Starts a Telegram sign-in: open `botUrl`, then call [pollTelegram] with `loginId` and `pollSecret`. */
    @WorkerThread
    fun startTelegram(): JSONObject = post("/auth/telegram/start", JSONObject(), null)

    /**
     * The signed-in user (`hasPin`, `phone`, ...) once the user shared their number with the bot, the session
     * is stored then; null while waiting.
     */
    @WorkerThread
    fun pollTelegram(context: Context, loginId: String, pollSecret: String): JSONObject? {
        val body = JSONObject()
            .put("loginId", loginId)
            .put("pollSecret", pollSecret)
            .put("device", deviceJson(context))
        val res = post("/auth/telegram/poll", body, null)
        if (res.optString("status") != "verified") return null
        storeSession(context, res, null)
        return res.getJSONObject("user")
    }

    /**
     * Phone number + 6-digit PIN. Registers a new number right away (`created` is true then), otherwise
     * checks the PIN. Throws ApiException 401 (wrong PIN), 409 (number without a PIN yet), 429 (locked).
     */
    @WorkerThread
    fun pinLogin(context: Context, phone: String, pin: String): JSONObject {
        val body = JSONObject().put("phone", phone).put("pin", pin).put("device", deviceJson(context))
        val res = post("/auth/pin/login", body, null)
        storeSession(context, res, phone)
        return res
    }

    /**
     * Anonymous recording: signs this install in without a phone number. Its recordings and live location
     * are kept under the device id; the same account comes back after signing out and in again.
     */
    @WorkerThread
    fun deviceLogin(context: Context): JSONObject {
        val body = JSONObject().put("secret", SyriaPrefs.deviceSecret(context)).put("device", deviceJson(context))
        val res = post("/auth/device", body, null)
        storeSession(context, res, null)
        return res
    }

    /** Sets or changes the PIN of the signed-in user. */
    @WorkerThread
    fun setPin(context: Context, pin: String): JSONObject = authed(context) { token ->
        put("/me/pin", JSONObject().put("pin", pin), token)
    }

    /** Deletes the signed-in account and all its data on the server, for good. */
    @WorkerThread
    fun deleteAccount(context: Context) {
        authed(context) { token -> execute(Request.Builder().url("$baseUrl/me").delete(), token) }
    }

    private fun storeSession(context: Context, res: JSONObject, fallbackPhone: String?) {
        val user = res.getJSONObject("user")
        val name = user.optString("displayName").takeIf { it.isNotEmpty() && it != "null" }
        val session = SyriaPrefs.Session(
            accessToken = res.getString("accessToken"),
            refreshToken = res.getString("refreshToken"),
            userId = user.getString("id"),
            phone = user.optString("phone").takeIf { it.isNotEmpty() && it != "null" } ?: fallbackPhone,
            displayName = name,
            anonymous = user.optBoolean("anonymous"),
        )
        SyriaPrefs.setSession(context, session)
    }

    /** Rotates the tokens. Returns false and clears the session when the refresh token was rejected. */
    @WorkerThread
    fun refresh(context: Context): Boolean {
        val refreshToken = SyriaPrefs.refreshToken(context) ?: return false
        return try {
            val res = post("/auth/refresh", JSONObject().put("refreshToken", refreshToken), null)
            SyriaPrefs.setTokens(context, res.getString("accessToken"), res.getString("refreshToken"))
            true
        } catch (e: ApiException) {
            if (e.status == 401 || e.status == 403) SyriaPrefs.clearSession(context)
            false
        }
    }

    /** Clears the local session first, so logging out works offline; the server call is best effort. */
    @WorkerThread
    fun logout(context: Context) {
        val refreshToken = SyriaPrefs.refreshToken(context)
        SyriaPrefs.clearSession(context)
        if (refreshToken != null) {
            runCatching { post("/auth/logout", JSONObject().put("refreshToken", refreshToken), null) }
        }
    }

    /**
     * Signs out right away, for a screen that goes on at once (the sign-in screen); the server is told in the
     * background. The refresh token is read before the session is cleared, so it is revoked for sure.
     */
    fun logoutInBackground(context: Context) {
        val refreshToken = SyriaPrefs.refreshToken(context)
        SyriaPrefs.clearSession(context)
        if (refreshToken == null) return
        Thread {
            runCatching { post("/auth/logout", JSONObject().put("refreshToken", refreshToken), null) }
        }.start()
    }

    /** Live location points (provider "live" on the server); not queued when this fails. */
    @WorkerThread
    fun sendLivePoints(context: Context, points: List<JSONObject>): JSONObject = authed(context) { token ->
        post("/live/points", JSONObject().put("points", JSONArray(points)), token)
    }

    @WorkerThread
    fun syncBatch(context: Context, batch: JSONObject): JSONObject = authed(context) { token ->
        post("/sync/batch", batch, token)
    }

    // ---- places between devices and lists kept on the server (phone accounts only, else ApiException 403)

    /** The devices signed in to this account (`devices`, the current one with `current` true). */
    @WorkerThread
    fun devices(context: Context): JSONObject = authed(context) { token ->
        val url = url("me/devices").addQueryParameter("deviceId", SyriaPrefs.deviceId(context)).build()
        execute(Request.Builder().url(url).get(), token)
    }

    /** Names a device of this account as the other devices show it; null goes back to the model. */
    @WorkerThread
    fun renameDevice(context: Context, deviceId: String, name: String?): JSONObject = authed(context) { token ->
        val body = JSONObject().put("name", name ?: JSONObject.NULL).toString().toRequestBody(JSON)
        execute(Request.Builder().url(url("me/devices").addPathSegment(deviceId).build()).patch(body), token)
    }

    /** Removes another device of this account: it is signed out and the places waiting for it are deleted. */
    @WorkerThread
    fun removeDevice(context: Context, deviceId: String): JSONObject = authed(context) { token ->
        val url = url("me/devices")
            .addPathSegment(deviceId)
            .addQueryParameter("deviceId", SyriaPrefs.deviceId(context))
            .build()
        execute(Request.Builder().url(url).delete(), token)
    }

    @WorkerThread
    fun sendPlace(context: Context, toDeviceIds: List<String>, place: JSONObject): JSONObject =
        authed(context) { token ->
            val body = JSONObject()
                .put("deviceId", SyriaPrefs.deviceId(context))
                .put("toDeviceIds", JSONArray(toDeviceIds))
                .put("place", place)
            post("/me/places/send", body, token)
        }

    /** Places sent to this device and not saved yet (`places`). */
    @WorkerThread
    fun incomingPlaces(context: Context): JSONObject = authed(context) { token ->
        val url = url("me/places/incoming").addQueryParameter("deviceId", SyriaPrefs.deviceId(context)).build()
        execute(Request.Builder().url(url).get(), token)
    }

    /** These places are saved here: the server deletes them. */
    @WorkerThread
    fun ackPlaces(context: Context, ids: List<String>): JSONObject = authed(context) { token ->
        val body = JSONObject().put("deviceId", SyriaPrefs.deviceId(context)).put("ids", JSONArray(ids))
        post("/me/places/incoming/ack", body, token)
    }

    /** The lists kept on the server, without their content (`lists`). */
    @WorkerThread
    fun lists(context: Context): JSONObject = authed(context) { token ->
        execute(Request.Builder().url(url("me/lists").build()).get(), token)
    }

    @WorkerThread
    fun listKml(context: Context, fileName: String): JSONObject = authed(context) { token ->
        execute(Request.Builder().url(url("me/lists").addPathSegment(fileName).build()).get(), token)
    }

    /** Stores the list; ApiException 409 when another device changed it since [baseVersion]. */
    @WorkerThread
    fun putList(context: Context, fileName: String, baseVersion: Int?, kml: String): JSONObject =
        authed(context) { token ->
            val body = JSONObject()
                .put("deviceId", SyriaPrefs.deviceId(context))
                .put("baseVersion", baseVersion ?: JSONObject.NULL)
                .put("kml", kml)
            val request = Request.Builder()
                .url(url("me/lists").addPathSegment(fileName).build())
                .put(body.toString().toRequestBody(JSON))
            execute(request, token)
        }

    @WorkerThread
    fun deleteList(context: Context, fileName: String, baseVersion: Int): JSONObject = authed(context) { token ->
        val url = url("me/lists")
            .addPathSegment(fileName)
            .addQueryParameter("deviceId", SyriaPrefs.deviceId(context))
            .addQueryParameter("baseVersion", baseVersion.toString())
            .build()
        execute(Request.Builder().url(url).delete(), token)
    }

    /**
     * The admins' messages for this install (`notifications`): with the account when signed in, for everyone
     * otherwise.
     */
    @WorkerThread
    fun notifications(context: Context): JSONObject {
        val request = { token: String? -> execute(Request.Builder().url(url("notifications").build()).get(), token) }
        return if (SyriaPrefs.isLoggedIn(context)) authed(context) { request(it) } else request(null)
    }

    /** Counts of what this install did with the messages; the device only for a signed-in install. */
    @WorkerThread
    fun notificationEvents(context: Context, events: JSONArray) {
        val body = JSONObject().put("events", events)
        if (SyriaPrefs.isLoggedIn(context)) {
            body.put("deviceId", SyriaPrefs.deviceId(context))
            authed(context) { token -> post("/notifications/events", body, token) }
        } else {
            post("/notifications/events", body, null)
        }
    }

    // ---- feedback chat with the team (phone accounts only, else ApiException 403)

    /** Sends a message of the user (`media` in base64); the same id twice is stored once. */
    @WorkerThread
    fun sendFeedback(context: Context, message: JSONObject): JSONObject = authed(context) { token ->
        post("/me/feedback", message, token)
    }

    /** The conversation after the message [after] (`messages`), and the replies not read (`unread`). */
    @WorkerThread
    fun feedback(context: Context, after: Int): JSONObject = authed(context) { token ->
        val url = url("me/feedback").addQueryParameter("after", after.toString()).build()
        execute(Request.Builder().url(url).get(), token)
    }

    /** The replies up to [upTo] were read. */
    @WorkerThread
    fun feedbackRead(context: Context, upTo: Int): JSONObject = authed(context) { token ->
        post("/me/feedback/read", JSONObject().put("upTo", upTo), token)
    }

    /** A voice note or photo of the chat. */
    @WorkerThread
    fun feedbackMedia(context: Context, messageId: String): ByteArray = authed(context) { token ->
        val request = Request.Builder()
            .url(url("feedback/media").addPathSegment(messageId).build())
            .header("Authorization", "Bearer $token")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw ApiException(response.code, response.message)
            response.body.bytes()
        }
    }

    // ---- road reports (any account, anonymous too)

    /** Sends a report; the same id twice is stored once. Answers `status`: active, merged or late. */
    @WorkerThread
    fun sendRoadReport(context: Context, report: JSONObject): JSONObject = authed(context) { token ->
        post("/road-reports", report, token)
    }

    /** The active reports in a box (`reports`), never with who sent them. */
    @WorkerThread
    fun roadReports(context: Context, minLat: Double, minLon: Double, maxLat: Double, maxLon: Double): JSONObject =
        authed(context) { token ->
            val url = url("road-reports")
                .addQueryParameter("minLat", minLat.toString())
                .addQueryParameter("minLon", minLon.toString())
                .addQueryParameter("maxLat", maxLat.toString())
                .addQueryParameter("maxLon", maxLon.toString())
                .build()
            execute(Request.Builder().url(url).get(), token)
        }

    /** A driver who passed the report: is it still there? */
    @WorkerThread
    fun answerRoadReport(context: Context, id: String, answer: JSONObject): JSONObject = authed(context) { token ->
        post("/road-reports/$id/answers", answer, token)
    }

    /** A URL under the API, with [segments] ("me/lists") added and escaped. */
    private fun url(segments: String): HttpUrl.Builder = baseUrl.toHttpUrl().newBuilder().addPathSegments(segments)

    private fun <T> authed(context: Context, call: (String) -> T): T {
        val token = SyriaPrefs.accessToken(context) ?: throw ApiException(401, "Not logged in")
        return try {
            call(token)
        } catch (e: ApiException) {
            // One transparent retry with a refreshed access token on 401.
            val fresh = if (e.status == 401 && refresh(context)) SyriaPrefs.accessToken(context) else null
            call(fresh ?: throw e)
        }
    }

    private fun put(path: String, body: JSONObject, token: String?): JSONObject {
        val builder = Request.Builder().url(baseUrl + path).put(body.toString().toRequestBody(JSON))
        return execute(builder, token)
    }

    private fun post(path: String, body: JSONObject, token: String?): JSONObject {
        val builder = Request.Builder().url(baseUrl + path).post(body.toString().toRequestBody(JSON))
        return execute(builder, token)
    }

    private fun execute(builder: Request.Builder, token: String?): JSONObject {
        token?.let { builder.header("Authorization", "Bearer $it") }
        client.newCall(builder.build()).execute().use { response ->
            val text = response.body.string()
            if (!response.isSuccessful) {
                val message = runCatching { JSONObject(text).getJSONObject("error").getString("message") }
                    .getOrDefault(response.message.ifEmpty { "HTTP ${response.code}" })
                throw ApiException(response.code, message)
            }
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        }
    }
}
