package com.maloxx.android.data.netease

import com.maloxx.android.data.model.RawErrorResponse
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Low-level NetEase Cloud Music HTTP client.
 *
 * Ports MeloX/Core/Networking/NeteaseDirectClient.swift. The EAPI transport
 * wraps every request in an AES-128-ECB envelope; the WEAPI transport is
 * retained for completeness but the iOS app drives all routes through EAPI,
 * so this port does the same.
 */
internal class NeteaseDirectClient(
    private val cookieProvider: () -> String,
    private val client: OkHttpClient
) {
    private val syntheticDeviceID: String =
        Crypto.randomString(52, "0123456789ABCDEF")
    private val syntheticWNMCID: String =
        "${Crypto.randomString(6, "abcdefghijklmnopqrstuvwxyz")}.${Crypto.timestampMilliseconds()}.01.0"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    /** EAPI-encrypted POST. Mirrors `NeteaseDirectClient.eapi`. */
    suspend fun <T> eapi(
        uri: String,
        data: Map<String, Any?> = emptyMap(),
        requiresCheckToken: Boolean = false,
        authenticated: Boolean = false,
        serializer: KSerializer<T>
    ): T {
        val header = eapiHeader(requiresCheckToken, authenticated)
        val requestPayload = LinkedHashMap(data)
        requestPayload["header"] = header
        requestPayload["e_r"] = false

        val jsonBody = sortedJson(requestPayload)
        val message = "nobody${uri}use${jsonBody}md5forencrypt"
        val digest = md5Hex(message)
        val payload = "${uri}-36cd479b6b5-${jsonBody}-36cd479b6b5-${digest}"
        val params = Crypto.aesEcbHex(payload, "e82ckenh8dichen8")

        val path = uri.replace("/api/", "/eapi/")
        val url = "https://interface.music.163.com$path"

        val userAgent = if (authenticated) {
            "NeteaseMusic 9.0.90/5038 (iPhone; iOS 16.2; zh_CN)"
        } else {
            "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148"
        }
        val cookieHeader = if (authenticated) encodedCookieHeader(header) else null

        return send(
            url = url,
            form = mapOf("params" to params),
            userAgent = userAgent,
            cookieHeaderOverride = cookieHeader,
            serializer = serializer
        )
    }

    /** WEAPI-encrypted POST. Retained for parity; the iOS app routes everything through EAPI. */
    suspend fun <T> weapi(
        uri: String,
        data: Map<String, Any?> = emptyMap(),
        serializer: KSerializer<T>
    ): T {
        val path = uri.replace("/api/", "/weapi/")
        val url = "https://music.163.com$path"
        var lastEmptyStatus = 0

        for (attempt in 0 until 3) {
            val requestPayload = LinkedHashMap(data)
            requestPayload["csrf_token"] = csrfToken
            val jsonBody = sortedJson(requestPayload)
            val secretKey = Crypto.makeWeapiSecretKey()
            val firstPass = Crypto.aesCbcBase64(jsonBody, "0CoJUm6Qyw8W8jud")
            val params = Crypto.aesCbcBase64(firstPass, secretKey)
            val encSecKey = Crypto.rsaEncryptWeapiSecret(secretKey)

            try {
                return send(
                    url = url,
                    form = mapOf("params" to params, "encSecKey" to encSecKey),
                    userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36 Edg/124.0.0.0",
                    referer = "https://music.163.com",
                    cookieHeaderOverride = processedWeapiCookieHeader(uri),
                    serializer = serializer
                )
            } catch (e: APIException.Empty) {
                lastEmptyStatus = e.statusCode
                if (attempt >= 2) break
                kotlinx.coroutines.delay(180L * (attempt + 1))
            }
        }
        throw APIException.Empty(lastEmptyStatus)
    }

    private suspend fun <T> send(
        url: String,
        form: Map<String, String>,
        userAgent: String = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148",
        referer: String? = null,
        cookieHeaderOverride: String? = null,
        serializer: KSerializer<T>
    ): T {
        val formBody = FormBody.Builder()
        form.forEach { (k, v) -> formBody.add(k, v) }

        val request = Request.Builder()
            .url(url)
            .post(formBody.build())
            .header("User-Agent", userAgent)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .apply {
                referer?.let { header("Referer", it) }
                header("Cookie", cookieHeaderOverride ?: cookieHeader("ios", "9.0.90"))
            }
            .build()

        val response = try {
            client.newCall(request).execute()
        } catch (e: Exception) {
            throw APIException.Invalid("网络请求失败：${e.message ?: e.javaClass.simpleName}")
        }

        response.use { resp ->
            val body = resp.body?.bytes() ?: ByteArray(0)
            val statusCode = resp.code

            if (statusCode !in 200..299) {
                val message = extractMessage(body) ?: resp.message
                throw APIException.Server(statusCode, message)
            }
            if (body.isEmpty()) {
                throw APIException.Empty(statusCode)
            }

            val bodyText = body.toString(Charsets.UTF_8)
            return try {
                json.decodeFromString(serializer, bodyText)
            } catch (e: Exception) {
                val raw = runCatching {
                    json.decodeFromString(RawErrorResponse.serializer(), bodyText)
                }.getOrNull()
                val code = raw?.code ?: statusCode
                val message = raw?.message ?: raw?.msg ?: describeDecodeFailure(body, e)
                throw APIException.Server(code, message)
            }
        }
    }

    private fun extractMessage(body: ByteArray): String? {
        return runCatching {
            json.decodeFromString(RawErrorResponse.serializer(), body.toString(Charsets.UTF_8))
        }.getOrNull()?.let { it.message ?: it.msg }
    }

    private fun describeDecodeFailure(body: ByteArray, error: Exception): String {
        val text = runCatching { body.toString(Charsets.UTF_8) }.getOrNull()
            ?: ("0x" + body.take(32).joinToString("") { "%02X".format(it) })
        val compact = text.replace("\n", " ")
        val preview = if (compact.length > 180) compact.substring(0, 180) else compact
        return "数据解析失败（${body.size} 字节）：$preview；${error.message ?: error.javaClass.simpleName}"
    }

    private val csrfToken: String
        get() = cookieValues["__csrf"] ?: ""

    private fun cookieHeader(os: String, appVersion: String): String {
        val values = LinkedHashMap(cookieValues)
        values.putIfAbsent("os", os)
        values.putIfAbsent("appver", appVersion)
        values["__remember_me"] = "true"
        return values.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun processedWeapiCookieHeader(uri: String): String {
        val values = LinkedHashMap(cookieValues)
        val profile = weapiCookieProfile(values["os"])
        val generatedNuid = Crypto.randomHex(32)

        values["__remember_me"] = "true"
        values["ntes_kaola_ad"] = "1"
        values.putIfAbsent("_ntes_nuid", generatedNuid)
        values.putIfAbsent("_ntes_nnid", "$generatedNuid,${Crypto.timestampMilliseconds()}")
        values.putIfAbsent("WNMCID", syntheticWNMCID)
        values.putIfAbsent("WEVNSM", "1.0.0")
        values.putIfAbsent("osver", profile.osVersion)
        values.putIfAbsent("deviceId", syntheticDeviceID)
        values.putIfAbsent("os", profile.os)
        values.putIfAbsent("channel", profile.channel)
        values.putIfAbsent("appver", profile.appVersion)

        if (!uri.contains("login")) {
            values["NMTID"] = Crypto.randomHex(16)
        }

        return values.keys.sorted().joinToString("; ") { key ->
            "${encodeURIComponent(key)}=${encodeURIComponent(values[key] ?: "")}"
        }
    }

    private val cookieValues: Map<String, String>
        get() {
            val raw = cookieProvider().trim()
            if (raw.isEmpty()) return emptyMap()
            if (!raw.contains("=")) return mapOf("MUSIC_U" to raw)
            return raw.split(";").mapNotNull { pair ->
                val parts = pair.split("=", limit = 2)
                if (parts.size == 2) parts[0].trim() to parts[1].trim() else null
            }.toMap()
        }

    private fun eapiHeader(
        requiresCheckToken: Boolean,
        authenticated: Boolean
    ): Map<String, String> {
        val values = cookieValues
        val profile = weapiCookieProfile(values["os"])
        val header = LinkedHashMap<String, String>()

        if (authenticated) {
            header["osver"] = values["osver"]?.takeIf { it.isNotEmpty() } ?: profile.osVersion
            header["deviceId"] = values["deviceId"]?.takeIf { it.isNotEmpty() } ?: syntheticDeviceID
            header["os"] = values["os"]?.takeIf { it.isNotEmpty() } ?: profile.os
            header["appver"] = values["appver"]?.takeIf { it.isNotEmpty() } ?: profile.appVersion
            header["versioncode"] = values["versioncode"]?.takeIf { it.isNotEmpty() } ?: "140"
            header["mobilename"] = values["mobilename"] ?: ""
            header["buildver"] = values["buildver"]?.takeIf { it.isNotEmpty() }
                ?: Crypto.timestampMilliseconds().toString()
            header["resolution"] = values["resolution"]?.takeIf { it.isNotEmpty() } ?: "1920x1080"
            header["__csrf"] = csrfToken
            header["channel"] = values["channel"]?.takeIf { it.isNotEmpty() } ?: profile.channel
            header["requestId"] = "${Crypto.timestampMilliseconds()}_${Crypto.randomDigits(4)}"
        } else {
            header["os"] = "ios"
            header["appver"] = "9.0.90"
            header["osver"] = "18.0"
            header["buildver"] = (Crypto.timestampMilliseconds() / 1000L).toString()
            header["channel"] = "distribution"
            header["requestId"] = "${Crypto.timestampMilliseconds()}_0000"
            header["__csrf"] = csrfToken
        }

        cookieValues["MUSIC_U"]?.let { header["MUSIC_U"] = it }
        if (requiresCheckToken) {
            header["X-antiCheatToken"] = CHECK_TOKEN
        }
        return header
    }

    private fun encodedCookieHeader(values: Map<String, String>): String =
        values.keys.sorted().joinToString("; ") { key ->
            "${encodeURIComponent(key)}=${encodeURIComponent(values[key] ?: "")}"
        }

    private fun weapiCookieProfile(os: String?): WeapiCookieProfile = when (os) {
        "linux" -> WeapiCookieProfile("linux", "1.2.1.0428", "Deepin 20.9", "netease")
        "android" -> WeapiCookieProfile("android", "8.20.20.231215173437", "14", "xiaomi")
        "iphone" -> WeapiCookieProfile("iPhone OS", "9.0.90", "16.2", "distribution")
        else -> WeapiCookieProfile(
            "pc",
            "3.1.17.204416",
            "Microsoft-Windows-10-Professional-build-19045-64bit",
            "netease"
        )
    }

    private data class WeapiCookieProfile(
        val os: String,
        val appVersion: String,
        val osVersion: String,
        val channel: String
    )

    companion object {
        const val CHECK_TOKEN =
            "9ca17ae2e6ffcda170e2e6ee8af14fbabdb988f225b3868eb2c15a879b9a83d274a790ac8ff54a97b889d5d42af0feaec3b92af58cff99c470a7eafd88f75e839a9ea7c14e909da883e83fb692a3abdb6b92adee9e"
    }
}

/** NetEase API error taxonomy. Ported from `APIError` in NeteaseAPI.swift. */
sealed class APIException(message: String) : Exception(message) {
    class Invalid(message: String) : APIException(message)
    class Empty(val statusCode: Int) : APIException("音乐服务返回了空响应（$statusCode）。")
    class Server(val statusCode: Int, val serverMessage: String) :
        APIException("请求失败（$statusCode）：$serverMessage")
    object NoPlayableSource : APIException("当前歌曲没有可用的播放地址。")
    object TrialSourceOnly : APIException("当前歌曲仅提供试听片段，已跳过播放。")
    object NotLoggedIn : APIException("请先登录网易云音乐。")
    object RequestEncoding : APIException("无法生成网易云音乐请求。")
}

/** Stable, sorted-key JSON encoder for the EAPI/WEAPI payloads. */
internal fun sortedJson(value: Any?): String = when (value) {
    null -> "null"
    is String -> jsonString(value)
    is Number -> value.toString()
    is Boolean -> value.toString()
    is Map<*, *> -> {
        val entries = value.entries
            .mapNotNull { (k, v) -> (k as? String)?.let { it to v } }
            .sortedBy { it.first }
        "{" + entries.joinToString(",") { (k, v) -> "${jsonString(k)}:${sortedJson(v)}" } + "}"
    }
    is List<*> -> "[" + value.joinToString(",") { sortedJson(it) } + "]"
    is Array<*> -> "[" + value.joinToString(",") { sortedJson(it) } + "]"
    else -> jsonString(value.toString())
}

private fun jsonString(s: String): String {
    val sb = StringBuilder(s.length + 2)
    sb.append('"')
    for (c in s) when (c) {
        '"' -> sb.append("\\\"")
        '\\' -> sb.append("\\\\")
        '\n' -> sb.append("\\n")
        '\r' -> sb.append("\\r")
        '\t' -> sb.append("\\t")
        '\b' -> sb.append("\\b")
        '\u000C' -> sb.append("\\f")
        else -> if (c.code < 0x20) {
            sb.append("\\u%04x".format(c.code))
        } else {
            sb.append(c)
        }
    }
    sb.append('"')
    return sb.toString()
}

private fun md5Hex(input: String): String {
    val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

private fun encodeURIComponent(value: String): String =
    URLEncoder.encode(value, "UTF-8")
        .replace("+", "%20")
        .replace("*", "%2A")
        .replace("%7E", "~")
