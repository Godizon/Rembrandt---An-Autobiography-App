package com.example.system

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.text.Html
import com.example.data.local.GmailMessageEntity
import com.example.domain.EmailCategorizer
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

object GmailSyncClient {

    const val GMAIL_READONLY_SCOPE = "https://www.googleapis.com/auth/gmail.readonly"
    const val CLOUD_PROJECT_ID = "ai-studio-applet-webapp-126b9"

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun buildAuthorizationRequest(): AuthorizationRequest {
        return AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(GMAIL_READONLY_SCOPE)))
            .build()
    }

    suspend fun clearCachedToken(context: Context, accessToken: String) = withContext(Dispatchers.IO) {
        if (accessToken.isBlank()) return@withContext
        try {
            GoogleAuthUtil.clearToken(context.applicationContext, accessToken)
        } catch (_: Exception) {
        }
    }

    fun getAppSigningSha1(context: Context): String {
        return try {
            val pm = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                val signingInfo = info.signingInfo
                if (signingInfo?.hasMultipleSigners() == true) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo?.signingCertificateHistory
                }
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
            }
            val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return "Unavailable"
            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }
        } catch (_: Exception) {
            "Unavailable"
        }
    }

    fun describeAuthorizationFailure(
        context: Context,
        resultCode: Int,
        data: Intent?
    ): String {
        if (data != null) {
            try {
                Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
            } catch (apiEx: ApiException) {
                return when (apiEx.statusCode) {
                    CommonStatusCodes.DEVELOPER_ERROR ->
                        "Google OAuth rejected this app (code 10: Android OAuth Client ID or SHA-1 missing in Cloud Console)."
                    CommonStatusCodes.NETWORK_ERROR ->
                        "Network error while authorizing Gmail (code 7). Check internet connection."
                    CommonStatusCodes.CANCELED ->
                        "Authorization was cancelled after account selection. Ensure an Android OAuth Client ID (with this app's package & SHA-1), Gmail API, and your account as a Test User are configured in Google Cloud Console."
                    12500 ->
                        "Google Sign-In failed (code 12500). Verify OAuth Consent Screen & Test Users in Google Cloud Console."
                    12501 ->
                        "Authorization cancelled (code 12501). If you selected an account and it closed immediately, add an Android OAuth Client ID + Test User in Google Cloud Console."
                    else ->
                        "Gmail authorization error (code ${apiEx.statusCode}: ${CommonStatusCodes.getStatusCodeString(apiEx.statusCode)})."
                }
            } catch (e: Exception) {
                return "Gmail authorization failed: ${e.localizedMessage ?: "unknown error"}"
            }
        }
        return if (resultCode == Activity.RESULT_CANCELED) {
            "Authorization cancelled after selecting your account. Google Play Services requires an Android OAuth Client ID matching this app's package name & SHA-1 (plus Gmail API enabled and your email added as a Test User)."
        } else {
            "Gmail authorization did not complete (result code $resultCode)."
        }
    }

    enum class GmailSyncRange(val label: String, val maxResults: Int, val query: String?) {
        RECENT_40("Latest 40", 40, null),
        TODAY("Today", 100, "newer_than:1d"),
        LAST_7_DAYS("7 Days", 150, "newer_than:7d"),
        LAST_30_DAYS("30 Days", 250, "newer_than:30d")
    }

    suspend fun fetchRecentMessages(
        accessToken: String,
        range: GmailSyncRange = GmailSyncRange.RECENT_40,
        alreadySyncedIds: Set<String> = emptySet()
    ): Result<List<GmailMessageEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            val messageIds = mutableListOf<String>()
            var pageToken: String? = null

            do {
                val batchLimit = (range.maxResults - messageIds.size).coerceIn(1, 100)
                val urlBuilder = StringBuilder(
                    "https://gmail.googleapis.com/gmail/v1/users/me/messages?maxResults=$batchLimit"
                )
                range.query?.let { q ->
                    urlBuilder.append("&q=").append(java.net.URLEncoder.encode(q, "UTF-8"))
                }
                pageToken?.let { token ->
                    urlBuilder.append("&pageToken=").append(java.net.URLEncoder.encode(token, "UTF-8"))
                }

                val listReq = Request.Builder()
                    .url(urlBuilder.toString())
                    .header("Authorization", "Bearer $accessToken")
                    .build()

                val listBody = client.newCall(listReq).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Gmail API error (${resp.code}): ${extractApiMessage(text)}")
                    }
                    text
                }

                val listJson = JSONObject(listBody)
                val messagesArr = listJson.optJSONArray("messages")
                if (messagesArr != null) {
                    for (i in 0 until messagesArr.length()) {
                        messagesArr.optJSONObject(i)?.optString("id")
                            ?.takeIf { it.isNotBlank() }
                            ?.let { messageIds.add(it) }
                    }
                }
                pageToken = listJson.optString("nextPageToken").takeIf { it.isNotBlank() }
            } while (pageToken != null && messageIds.size < range.maxResults)

            val idsToFetch = messageIds.distinct().filter { it !in alreadySyncedIds }
            if (idsToFetch.isEmpty()) return@runCatching emptyList()

            // Fetch full messages in bounded chunks for fast, responsive sync
            val results = mutableListOf<GmailMessageEntity>()
            for (chunk in idsToFetch.chunked(10)) {
                val chunkItems = coroutineScope {
                    chunk.map { id ->
                        async { fetchMessageMetadata(accessToken, id) }
                    }.mapNotNull { it.await() }
                }
                results.addAll(chunkItems)
            }
            results.sortedByDescending { it.timestamp }
        }
    }

    private fun fetchMessageMetadata(accessToken: String, messageId: String): GmailMessageEntity? {
        val url = "https://gmail.googleapis.com/gmail/v1/users/me/messages/$messageId?format=full"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .build()

        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val raw = resp.body?.string() ?: return@use null
            val json = JSONObject(raw)

            val labelIds = mutableListOf<String>()
            json.optJSONArray("labelIds")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let { labelIds.add(it) }
                }
            }

            val payload = json.optJSONObject("payload")
            val headersMap = mutableMapOf<String, String>()
            payload?.optJSONArray("headers")?.let { headers ->
                for (i in 0 until headers.length()) {
                    val h = headers.optJSONObject(i) ?: continue
                    val name = h.optString("name").lowercase(Locale.ROOT)
                    val value = h.optString("value")
                    if (name.isNotBlank()) headersMap[name] = value
                }
            }

            val rawFrom = headersMap["from"].orEmpty()
            val subject = decodeHtmlEntities(headersMap["subject"].orEmpty())
            val snippet = decodeHtmlEntities(json.optString("snippet").orEmpty())
            val bodyText = extractReadableBody(payload).ifBlank { snippet }
            val hasUnsub = headersMap.containsKey("list-unsubscribe")
            val internalDate = json.optString("internalDate").toLongOrNull()
                ?: parseRfcDate(headersMap["date"])
                ?: System.currentTimeMillis()

            EmailCategorizer.classify(
                id = messageId,
                rawFrom = rawFrom,
                subject = subject,
                snippet = snippet,
                bodyText = bodyText,
                labelIds = labelIds,
                hasListUnsubscribe = hasUnsub,
                timestamp = internalDate,
                sourceType = "API",
                threadId = json.optString("threadId").takeIf { it.isNotBlank() }
            )
        }
    }

    private fun extractReadableBody(payload: JSONObject?): String {
        if (payload == null) return ""
        val plainParts = mutableListOf<String>()
        val htmlParts = mutableListOf<String>()

        fun walk(part: JSONObject?) {
            if (part == null) return
            val mime = part.optString("mimeType").lowercase(Locale.ROOT)
            val data = part.optJSONObject("body")?.optString("data").orEmpty()
            if (data.isNotBlank()) {
                val decoded = decodeBase64Url(data)
                if (mime == "text/plain") {
                    plainParts.add(cleanEmailText(decoded))
                } else if (mime == "text/html") {
                    htmlParts.add(cleanEmailText(decoded))
                }
            }
            val subParts = part.optJSONArray("parts") ?: return
            for (i in 0 until subParts.length()) {
                walk(subParts.optJSONObject(i))
            }
        }

        walk(payload)
        return when {
            plainParts.isNotEmpty() -> plainParts.joinToString("\n\n").trim()
            htmlParts.isNotEmpty() -> htmlParts.joinToString("\n\n").trim()
            else -> ""
        }
    }

    private fun decodeBase64Url(encoded: String): String {
        return try {
            val bytes = android.util.Base64.decode(
                encoded,
                android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
            )
            String(bytes, Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    private fun decodeHtmlEntities(input: String): String = cleanEmailText(input)

    private fun cleanEmailText(input: String): String {
        if (input.isBlank()) return ""
        val cleaned = input
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), " ")
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), " ")
            .replace(Regex("(?is)<!--.*?-->"), " ")
            // CSS is removed with the complete style block above. Avoid parsing
            // CSS fragments as standalone regexes; malformed email CSS caused sync failures.
            .replace(Regex("(?is)<(br|/p|/div|/tr|/li|/h[1-6])\\s*/?>"), "\n")
        return Html.fromHtml(cleaned, Html.FROM_HTML_MODE_LEGACY).toString()
            .replace(Regex("[\\t ]+"), " ")
            .replace(Regex(" *\\n *"), "\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private fun parseRfcDate(dateHeader: String?): Long? {
        if (dateHeader.isNullOrBlank()) return null
        val formats = listOf(
            "EEE, d MMM yyyy HH:mm:ss Z",
            "d MMM yyyy HH:mm:ss Z"
        )
        for (pattern in formats) {
            try {
                return SimpleDateFormat(pattern, Locale.US).parse(dateHeader.trim())?.time
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun extractApiMessage(rawJson: String): String {
        return try {
            JSONObject(rawJson).optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() } ?: rawJson.take(120)
        } catch (_: Exception) {
            rawJson.take(120)
        }
    }
}
