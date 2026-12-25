package com.moonswell.app

import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import okio.buffer
import okio.sink
import okio.source

/** Test-only HTTP/1.1 fixture. No external server, real API key, or system proxy is required. */
internal class LoopbackApi(private val respond: (Request) -> Reply) : Closeable {
    data class Request(val method: String, val path: String, val headers: Map<String, String>, val body: String)
    data class Reply(
        val text: String = "",
        val type: String = "application/json",
        val code: Int = 200,
        val headers: Map<String, String> = emptyMap(),
    )

    private val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
    val url = "http://127.0.0.1:${server.localPort}"
    val requests = CopyOnWriteArrayList<Request>()
    @Volatile private var problem: Throwable? = null

    private val worker = thread(isDaemon = true, name = "moonswell-fixture") {
        while (!server.isClosed) {
            val connection = try { server.accept() } catch (e: Exception) {
                if (!server.isClosed) problem = e
                break
            }
            try {
                connection.use { exchange(it) }
            } catch (e: Throwable) {
                problem = e
                break
            }
        }
    }

    private fun exchange(socket: Socket) {
        socket.soTimeout = 5000
        val input = socket.source().buffer()
        val (method, path) = input.readUtf8LineStrict().split(" ")
        val headers = mutableMapOf<String, String>()
        while (true) {
            val line = input.readUtf8LineStrict()
            if (line.isBlank()) break
            headers[line.substringBefore(':').lowercase()] = line.substringAfter(':').trim()
        }
        val length = headers["content-length"]?.toLong() ?: 0
        check(length in 0..4_000_000)
        val request = Request(method, path, headers, input.readUtf8(length))
        requests.add(request)
        val reply = respond(request)
        val bytes = reply.text.toByteArray()
        val output = socket.sink().buffer()
        output.writeUtf8("HTTP/1.1 ${reply.code} Fixture\r\nContent-Type: ${reply.type}\r\n")
        for ((name, value) in reply.headers) output.writeUtf8("$name: $value\r\n")
        output.writeUtf8("Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").write(bytes)
        output.flush()
    }

    override fun close() {
        server.close()
        worker.join(5500)
        check(!worker.isAlive)
        problem?.let { throw AssertionError("Fixture failed", it) }
    }
}
