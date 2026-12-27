package com.x500x.cursimple.app.mcp

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.seconds

internal const val SCHEDULE_MCP_PORT = 8765
internal fun newScheduleMcpToken(): String =
    ByteArray(32).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }

internal data class ScheduleMcpConnection(val port: Int, val token: String) {
    val url: String get() = "http://127.0.0.1:$port/mcp"
    override fun toString() = "ScheduleMcpConnection(port=$port)"
}

internal class ScheduleMcpServer(
    private val scope: CoroutineScope,
    version: String,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    call: suspend (String, JsonObject, () -> Boolean) -> JsonObject,
) {
    private val protocol = ScheduleMcpProtocol(version, call)
    private val state = MutableStateFlow<ScheduleMcpConnection?>(null)
    val connection = state.asStateFlow()
    private val writeState = MutableStateFlow(false)
    val allowsWrites = writeState.asStateFlow()
    private var active: Running? = null
    private var serviceSession: Any? = null
    private var writeGrant: Any? = null

    @Synchronized
    fun setServiceActive(enabled: Boolean) {
        if (enabled) {
            if (serviceSession == null) serviceSession = Any()
        } else {
            serviceSession = null
            stop()
        }
    }

    suspend fun start(port: Int = SCHEDULE_MCP_PORT, token: String = newScheduleMcpToken()) {
        require(token.isNotBlank() && token.none(Char::isISOControl))
        val session = synchronized(this) { serviceSession } ?: return
        withContext(ioDispatcher) { startForSession(session, port, token) }
    }

    @Synchronized
    private fun startForSession(session: Any, port: Int, token: String) {
        if (serviceSession !== session || active != null) return
        val server = ServerSocket()
        try {
            server.reuseAddress = true
            server.bind(InetSocketAddress("127.0.0.1", port), 8)
        } catch (failure: IOException) {
            server.close()
            throw failure
        }
        val running = Running(server)
        active = running
        state.value = ScheduleMcpConnection(server.localPort, token)
        val workers = CoroutineScope(scope.coroutineContext + running.job + Dispatchers.IO)
        scope.launch(Dispatchers.IO) {
            try {
                while (isActive) {
                    val socket = server.accept()
                    if (!running.add(socket)) socket.close()
                    else workers.launch {
                        try {
                            socket.use { serve(it, token, running) }
                        } catch (_: IOException) {
                            // The peer timed out or disconnected.
                        } finally {
                            running.sockets.remove(socket)
                        }
                    }
                }
            } catch (_: IOException) {
                // Closing the listener releases accept().
            } finally {
                stopIfCurrent(running)
            }
        }
    }

    @Synchronized
    fun setAllowWrites(value: Boolean) {
        if (value && active != null) {
            if (writeGrant == null) writeGrant = Any()
        } else writeGrant = null
        writeState.value = writeGrant != null
    }

    @Synchronized
    fun stop() {
        val running = active ?: return
        active = null
        setAllowWrites(false)
        state.value = null
        running.close()
    }

    @Synchronized
    private fun authorizationFor(session: Running): () -> Boolean {
        val grant = writeGrant.takeIf { active === session } ?: return { false }
        return { synchronized(this) { active === session && writeGrant === grant } }
    }

    @Synchronized
    private fun stopIfCurrent(running: Running) {
        if (active === running) stop()
    }

    private suspend fun serve(socket: Socket, token: String, session: Running) {
        socket.soTimeout = 5_000
        val input = BufferedInputStream(socket.getInputStream())
        val response = try {
            val (method, path, headers) = readRequest(input)
            val host = headers["host"]?.lowercase()
            val port = socket.localPort
            val hosts = setOf("127.0.0.1", "localhost", "127.0.0.1:$port", "localhost:$port")
            when {
                host !in hosts || headers.containsKey("origin") -> HttpReply(403)
                path != "/mcp" -> HttpReply(404)
                !authorized(headers["authorization"], token) -> HttpReply(401)
                method != "POST" -> HttpReply(405)
                headers["mcp-protocol-version"]?.let { it !in MCP_VERSIONS } == true -> HttpReply(400)
                headers["content-type"]?.substringBefore(';')?.trim()?.equals("application/json", true) != true -> HttpReply(415)
                else -> {
                    val writeAllowed = authorizationFor(session)
                    val body = readBody(input, headers)
                    val sizeSafe = withTimeoutOrNull(30.seconds) {
                        val reply = protocol.handle(body, writeAllowed)
                        if (reply == null) HttpReply(202) else HttpReply(200, reply.toString())
                    }
                    sizeSafe ?: HttpReply(503)
                }
            }
        } catch (failure: HttpFailure) {
            HttpReply(failure.status)
        }
        response.send(socket)
    }

    private class Running(val server: ServerSocket) {
        val job = Job()
        val sockets: MutableSet<Socket> = ConcurrentHashMap.newKeySet()
        private var closed = false

        @Synchronized
        fun add(socket: Socket): Boolean = !closed && sockets.size < 8 && sockets.add(socket)

        @Synchronized
        fun close() {
            closed = true
            runCatching { server.close() }
            sockets.forEach { runCatching { it.close() } }
            job.cancel()
        }
    }
}

private const val MAX_BODY = 128 * 1024

private fun authorized(authorization: String?, token: String): Boolean {
    val value = authorization ?: return false
    if (!value.substringBefore(' ').equals("Bearer", ignoreCase = true)) return false
    val presented = value.substringAfter(' ', missingDelimiterValue = "").trimStart(' ')
    return MessageDigest.isEqual(presented.encodeToByteArray(), token.encodeToByteArray())
}

private data class HttpRequest(val method: String, val path: String, val headers: Map<String, String>)

private fun readRequest(input: BufferedInputStream): HttpRequest {
    val line = input.readLine(4096)
    val parts = line.split(' ')
    if (parts.size != 3 || parts[2] != "HTTP/1.1") throw HttpFailure(400)
    val headers = linkedMapOf<String, String>()
    var remaining = 12_288
    while (true) {
        val header = input.readLine(remaining)
        if (header.isEmpty()) break
        remaining -= header.length + 2
        val colon = header.indexOf(':')
        if (colon <= 0) throw HttpFailure(400)
        val name = header.substring(0, colon).lowercase()
        if (name.any { !it.isLetterOrDigit() && it != '-' }) throw HttpFailure(400)
        if (headers.put(name, header.substring(colon + 1).trim()) != null) throw HttpFailure(400)
    }
    return HttpRequest(parts[0], parts[1], headers)
}

private fun readBody(input: BufferedInputStream, headers: Map<String, String>): String {
    val transfer = headers["transfer-encoding"]
    if (transfer == null) {
        val length = headers["content-length"]?.toIntOrNull() ?: throw HttpFailure(411)
        if (length !in 1..MAX_BODY) throw HttpFailure(413)
        return input.readExactly(length).toString(StandardCharsets.UTF_8)
    }
    if (!transfer.equals("chunked", true) || headers.containsKey("content-length")) throw HttpFailure(400)
    val body = ByteArrayOutputStream()
    repeat(4096) {
        val size = input.readLine(128).substringBefore(';').toIntOrNull(16) ?: throw HttpFailure(400)
        if (size !in 0..(MAX_BODY - body.size())) throw HttpFailure(413)
        if (size == 0) {
            if (input.readLine(4096).isNotEmpty()) throw HttpFailure(400)
            return body.toString(StandardCharsets.UTF_8.name())
        }
        body.write(input.readExactly(size))
        if (input.readLine(2).isNotEmpty()) throw HttpFailure(400)
    }
    throw HttpFailure(413)
}

private fun BufferedInputStream.readLine(limit: Int): String {
    val line = ByteArrayOutputStream()
    while (line.size() <= limit) {
        when (val next = read()) {
            -1 -> throw EOFException()
            '\r'.code -> {
                if (read() != '\n'.code) throw HttpFailure(400)
                return line.toString(StandardCharsets.US_ASCII.name())
            }
            '\n'.code -> throw HttpFailure(400)
            else -> line.write(next)
        }
    }
    throw HttpFailure(413)
}

private fun BufferedInputStream.readExactly(length: Int): ByteArray {
    val bytes = ByteArray(length)
    var offset = 0
    while (offset < length) {
        val count = read(bytes, offset, length - offset)
        if (count < 0) throw EOFException()
        offset += count
    }
    return bytes
}

private class HttpFailure(val status: Int) : IOException()

private data class HttpReply(val status: Int, val body: String = "") {
    fun send(socket: Socket) {
        val reason = when (status) {
            200 -> "OK"
            202 -> "Accepted"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            403 -> "Forbidden"
            404 -> "Not Found"
            405 -> "Method Not Allowed"
            411 -> "Length Required"
            413 -> "Content Too Large"
            415 -> "Unsupported Media Type"
            else -> "Service Unavailable"
        }
        val bytes = body.encodeToByteArray()
        val head = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Connection: close\r\nCache-Control: no-store\r\n")
            if (status == 405) append("Allow: POST\r\n")
            if (status == 401) append("WWW-Authenticate: Bearer\r\n")
            if (bytes.isNotEmpty()) append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n\r\n")
        }
        socket.getOutputStream().apply { write(head.encodeToByteArray()); write(bytes); flush() }
    }
}
