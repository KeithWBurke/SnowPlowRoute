package ca.keithburke.snowplowroute.data.cloud

import ca.keithburke.snowplowroute.BuildConfig
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

class SupabaseHttp(
    private val baseUrl: String = BuildConfig.SUPABASE_URL.trimEnd('/'),
    private val anonKey: String = BuildConfig.SUPABASE_ANON_KEY,
) {
    fun request(
        method: String,
        path: String,
        body: String? = null,
        accessToken: String? = null,
        extraHeaders: Map<String, String> = emptyMap(),
    ): String {
        val connection = (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("apikey", anonKey)
            setRequestProperty("Authorization", "Bearer ${accessToken ?: anonKey}")
            setRequestProperty("Accept", "application/json")
            extraHeaders.forEach { (key, value) -> setRequestProperty(key, value) }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }
        try {
            if (body != null) {
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException(errorMessage(code, text))
            }
            return text
        } finally {
            connection.disconnect()
        }
    }

    private fun errorMessage(code: Int, body: String): String {
        val parsed = runCatching {
            val json = org.json.JSONObject(body)
            json.optString("msg").ifBlank {
                json.optString("error_description").ifBlank {
                    json.optString("message").ifBlank { json.optString("error") }
                }
            }
        }.getOrNull().orEmpty()
        return parsed.ifBlank { "Cloud request failed ($code)." }
    }
}
