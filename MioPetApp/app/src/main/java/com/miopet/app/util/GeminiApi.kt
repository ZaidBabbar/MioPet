package com.miopet.app.util

import android.content.Context
import com.miopet.app.BuildConfig
import com.miopet.app.core.AiPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/** Calls the Google Gemini REST API (free tier, key from local.properties). No extra library needed. */
object GeminiApi {

    enum class Kind { NO_KEY, BAD_KEY, OFFLINE, LIMIT, BLOCKED, ERROR }

    sealed class Result {
        data class Ok(val text: String) : Result()
        data class Fail(val kind: Kind, val code: Int = 0, val detail: String = "") : Result()
    }

    val available: Boolean get() = BuildConfig.GEMINI_API_KEY.isNotBlank()

    private const val BASE = "https://generativelanguage.googleapis.com/v1beta/models/"

    /** history = earlier turns (fromUser, text), oldest first, WITHOUT the new question. */
    suspend fun ask(system: String, history: List<Pair<Boolean, String>>, question: String): Result =
        withContext(Dispatchers.IO) {
            val key = BuildConfig.GEMINI_API_KEY
            if (key.isBlank()) return@withContext Result.Fail(Kind.NO_KEY)

            val hist = AiPolicy.trimHistory(history)
            // Google retires old models for new keys (2.5 now answers "no longer available"), so try several current ones.
            val models = (listOf(BuildConfig.GEMINI_MODEL).filter { it.isNotBlank() && !it.contains("2.5") } +
                listOf("gemini-3.5-flash-lite", "gemini-3.5-flash", "gemini-flash-latest")).distinct()
            var last: Result = Result.Fail(Kind.ERROR)
            for (m in models) {
                val r = call(m, key, requestBody(system, hist, question, m))
                if (r is Result.Ok) return@withContext r
                last = r
                val kind = (r as Result.Fail).kind
                // a wrong key or no internet will not be fixed by another model
                if (kind == Kind.BAD_KEY || kind == Kind.OFFLINE || kind == Kind.BLOCKED) break
            }
            last
        }

    private fun requestBody(system: String, history: List<Pair<Boolean, String>>, question: String, model: String): String {
        fun turn(role: String, text: String) = JSONObject()
            .put("role", role)
            .put("parts", JSONArray().put(JSONObject().put("text", text)))

        val contents = JSONArray()
        history.forEach { (fromUser, text) -> contents.put(turn(if (fromUser) "user" else "model", text.take(AiPolicy.MAX_ANSWER_CHARS))) }
        contents.put(turn("user", question.take(AiPolicy.MAX_QUESTION_CHARS)))

        val gen = JSONObject().put("temperature", 0.4).put("maxOutputTokens", 2048).put("topP", 0.9)
        // 2.5 models "think" first and the thinking uses up the answer space: switch it off for short chat answers
        if (model.contains("2.5")) gen.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))

        return JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("contents", contents)
            .put("generationConfig", gen)
            .toString()
    }

    private fun call(model: String, key: String, body: String): Result {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("$BASE$model:generateContent").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 30_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-goog-api-key", key)
            }
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val d = errorText(text)
            when {
                code in 200..299 -> parse(text)
                code == 429 -> Result.Fail(Kind.LIMIT, code, d)
                code == 401 || code == 403 -> Result.Fail(Kind.BAD_KEY, code, d)
                code == 400 && text.contains("API key", ignoreCase = true) -> Result.Fail(Kind.BAD_KEY, code, d)
                else -> Result.Fail(Kind.ERROR, code, d.ifBlank { "HTTP $code" })
            }
        } catch (e: IOException) {
            Result.Fail(Kind.OFFLINE)
        } catch (e: Exception) {
            Result.Fail(Kind.ERROR)
        } finally {
            conn?.disconnect()
        }
    }

    /** Short, key-free reason from a Google error body, for the chat message. */
    private fun errorText(body: String): String = try {
        JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
            .replace(Regex("AIza[0-9A-Za-z_-]+|AQ\\.[0-9A-Za-z_.-]+"), "KEY").take(140)
    } catch (e: Exception) { "" }

    private fun parse(json: String): Result = try {
        val root = JSONObject(json)
        val blocked = root.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
        val cand = root.optJSONArray("candidates")?.optJSONObject(0)
        if (blocked.isNotBlank() && cand == null) {
            Result.Fail(Kind.BLOCKED)
        } else {
            val parts = cand?.optJSONObject("content")?.optJSONArray("parts")
            val sb = StringBuilder()
            if (parts != null) for (i in 0 until parts.length()) sb.append(parts.optJSONObject(i)?.optString("text").orEmpty())
            val out = sb.toString().trim()
            when {
                out.isNotEmpty() -> Result.Ok(out)
                cand?.optString("finishReason") == "SAFETY" -> Result.Fail(Kind.BLOCKED)
                else -> Result.Fail(Kind.ERROR, 200, "empty answer (" + cand?.optString("finishReason").orEmpty().ifBlank { "no candidate" } + ")")
            }
        }
    } catch (e: Exception) {
        Result.Fail(Kind.ERROR)
    }
}

/** Small per-phone counter so one person cannot use up the free quota that every user shares. */
object AiQuota {
    private const val PREFS = "miopet_ai"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun usedToday(ctx: Context): Int {
        val p = prefs(ctx)
        return if (p.getString("day", "") == LocalDate.now().toString()) p.getInt("count", 0) else 0
    }

    fun canAsk(ctx: Context): Boolean = usedToday(ctx) < AiPolicy.DAILY_LIMIT

    fun record(ctx: Context) {
        val today = LocalDate.now().toString()
        val p = prefs(ctx)
        val n = if (p.getString("day", "") == today) p.getInt("count", 0) else 0
        p.edit().putString("day", today).putInt("count", n + 1).putLong("last", System.currentTimeMillis()).apply()
    }

    fun lastAskMs(ctx: Context): Long = prefs(ctx).getLong("last", 0L)
}
