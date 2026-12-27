package com.x500x.cursimple.app.webdav

import com.x500x.cursimple.R
import com.x500x.cursimple.app.util.ScheduleImportLimits
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.URI
import java.time.Duration

class WebDavClient(private val httpClient: OkHttpClient? = null) {
    fun test(config: WebDavConfig) {
        webDavRequire(config.isComplete, R.string.webdav_config_incomplete)
        runWebDav {
            list(config, config.url.directoryUrl(), 0)
        }
    }

    fun uploadBackup(config: WebDavConfig, name: String, bytes: ByteArray): WebDavBackupFile {
        return inBackupDirectory(config) { backupDir ->
            val target = backupDir.resolveFile(name)
            request(config, target, "PUT", bytes.toRequestBody(BACKUP_MEDIA_TYPE.toMediaType())) {}
            WebDavBackupFile(name = name, href = target, size = bytes.size.toLong(), lastModified = null)
        }
    }

    fun listBackups(config: WebDavConfig): List<WebDavBackupFile> {
        return inBackupDirectory(config) { backupDir -> list(config, backupDir, 1) }
    }

    private fun list(config: WebDavConfig, directory: String, depth: Int): List<WebDavBackupFile> =
        request(config, directory, "PROPFIND", propertyRequest, depth) { response ->
            readBackupListing(response.body.byteStream(), directory)
        }

    fun download(config: WebDavConfig, href: String): ByteArray {
        webDavRequire(config.isComplete, R.string.webdav_config_incomplete)
        val baseUrl = config.url.directoryUrl()
        val url = requireSameWebDavOrigin(
            baseUrl = baseUrl,
            url = requireHttpsWebDavUrl(href.toAbsoluteAgainst(baseUrl)),
        )
        return runWebDav {
            request(config, url, "GET") { response ->
                ScheduleImportLimits.read(response.body.byteStream(), 50 * 1024 * 1024)
            }
        }
    }

    /** Remove one backup file; [href] must be inside the user's WebDAV directory. */
    fun delete(config: WebDavConfig, href: String) {
        webDavRequire(config.isComplete, R.string.webdav_config_incomplete)
        val baseUrl = config.url.directoryUrl()
        val url = requireSameWebDavOrigin(
            baseUrl = baseUrl,
            url = requireHttpsWebDavUrl(href.toAbsoluteAgainst(baseUrl)),
        )
        runWebDav { request(config, url, "DELETE") {} }
    }

    private fun <T> request(
        config: WebDavConfig,
        url: String,
        method: String,
        body: RequestBody? = null,
        depth: Int? = null,
        read: (Response) -> T,
    ): T {
        val request = Request.Builder().url(url).method(method, body)
            .header("Authorization", Credentials.basic(config.username, config.password, Charsets.UTF_8))
            .apply { if (depth != null) header("Depth", depth.toString()) }
            .build()
        return (httpClient ?: sharedClient).newCall(request).execute().use { response ->
            if (!response.isSuccessful && !(method == "MKCOL" && response.code == HTTP_METHOD_NOT_ALLOWED)) {
                throw HttpFailure(response.code, response.message)
            }
            read(response)
        }
    }

    private fun <T> inBackupDirectory(config: WebDavConfig, operation: (String) -> T): T = runWebDav {
        webDavRequire(config.isComplete, R.string.webdav_config_incomplete)
        val appDir = config.url.directoryUrl().resolveDirectory(APP_DIR)
        val backupDir = appDir.resolveDirectory(BACKUP_DIR)
        try {
            operation(backupDir)
        } catch (error: HttpFailure) {
            if (error.statusCode != HTTP_NOT_FOUND && error.statusCode != HTTP_CONFLICT) throw error
            request(config, appDir, "MKCOL") {}
            request(config, backupDir, "MKCOL") {}
            operation(backupDir)
        }
    }

    private inline fun <T> runWebDav(block: () -> T): T {
        return try {
            block()
        } catch (error: IOException) {
            throw error.toReadableException()
        }
    }

    private fun String.directoryUrl(): String = normalizeSecureWebDavDirectoryUrl(this)

    private fun String.resolveDirectory(child: String): String = directoryUrl() + child.toPathSegment() + "/"

    private fun String.resolveFile(child: String): String = directoryUrl() + child.toPathSegment()

    private fun String.toPathSegment(): String = trim('/').split('/')
        .filter(String::isNotBlank)
        .joinToString("/") { segment ->
            URI(null, null, segment, null).rawPath
        }

    private fun String.toAbsoluteAgainst(baseUrl: String): String {
        return runCatching { URI(baseUrl).resolve(this).toString() }.getOrDefault(this)
    }

    private class HttpFailure(val statusCode: Int, val responsePhrase: String) : IOException("$statusCode $responsePhrase")

    private fun IOException.toReadableException(): IOException {
        if (this is WebDavRequestException) return this
        if (this is HttpFailure) {
            val hintRes = when (statusCode) {
                HTTP_BAD_REQUEST -> R.string.webdav_hint_bad_request
                HTTP_UNAUTHORIZED -> R.string.webdav_hint_unauthorized
                HTTP_FORBIDDEN -> R.string.webdav_hint_forbidden
                HTTP_NOT_FOUND -> R.string.webdav_hint_not_found
                else -> null
            }
            val status = buildString {
                append(statusCode)
                responsePhrase.takeIf(String::isNotBlank)?.let { append(" ").append(it) }
            }
            return if (hintRes == null) {
                WebDavRequestException(R.string.webdav_request_failed_status, listOf(status), this)
            } else {
                WebDavRequestException(
                    messageRes = R.string.webdav_request_failed_status_hint,
                    formatArgs = listOf(status, WebDavTextArg(hintRes)),
                    cause = this,
                )
            }
        }
        return WebDavRequestException(
            messageRes = R.string.webdav_request_failed_reason,
            formatArgs = listOf(message ?: WebDavTextArg(R.string.webdav_generic_failure)),
            cause = this,
        )
    }

    private companion object {
        val sharedClient by lazy {
            OkHttpClient.Builder().callTimeout(Duration.ofSeconds(25)).followRedirects(false).build()
        }
        val propertyRequest by lazy {
            """<d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:getcontentlength/><d:getlastmodified/></d:prop></d:propfind>"""
                .toRequestBody("application/xml; charset=utf-8".toMediaType())
        }
        const val APP_DIR = "cursimple"
        const val BACKUP_DIR = "backups"
        const val BACKUP_MEDIA_TYPE = "application/vnd.cursimple.backup+json"
        const val HTTP_BAD_REQUEST = 400
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_FORBIDDEN = 403
        const val HTTP_NOT_FOUND = 404
        const val HTTP_METHOD_NOT_ALLOWED = 405
        const val HTTP_CONFLICT = 409
    }
}

internal fun normalizeSecureWebDavDirectoryUrl(rawUrl: String): String {
    val trimmedRaw = rawUrl.trim().ifBlank { webDavError(R.string.webdav_url_blank) }
    val url = requireHttpsWebDavUrl(
        if (trimmedRaw.contains("://")) trimmedRaw else "https://$trimmedRaw",
    )
    return if (url.endsWith("/")) url else "$url/"
}

// Restrict returned hrefs to the configured server before forwarding Basic credentials.
internal fun requireSameWebDavOrigin(baseUrl: String, url: String): String {
    val baseUri = runCatching { URI(baseUrl) }.getOrNull()
    val targetUri = runCatching { URI(url) }.getOrNull()
    val baseHost = baseUri?.host
    val targetHost = targetUri?.host
    webDavRequire(!baseHost.isNullOrBlank() && !targetHost.isNullOrBlank(), R.string.webdav_backup_url_unparseable)
    webDavRequire(
        targetHost.equals(baseHost, ignoreCase = true) && webDavPort(targetUri) == webDavPort(baseUri),
        R.string.webdav_backup_host_mismatch,
    )
    return url
}

private fun webDavPort(uri: URI?): Int {
    val port = uri?.port ?: -1
    return if (port != -1) port else DEFAULT_HTTPS_PORT
}

private const val DEFAULT_HTTPS_PORT = 443

internal fun requireHttpsWebDavUrl(url: String): String {
    val uri = runCatching { URI(url) }.getOrNull()
    webDavRequire(uri?.scheme.equals("https", ignoreCase = true), R.string.webdav_https_required)
    webDavRequire(uri?.host != null && uri.rawUserInfo == null && uri.rawFragment == null &&
        (uri.port == -1 || uri.port in 1..65535), R.string.webdav_backup_url_unparseable)
    return url
}
