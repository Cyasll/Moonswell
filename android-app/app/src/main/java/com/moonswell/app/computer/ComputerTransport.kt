package com.moonswell.app.computer

import com.moonswell.app.BuildConfig
import java.io.Closeable
import java.net.Proxy
import java.security.KeyStore
import java.security.cert.CertificateException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.serialization.json.*
import okhttp3.*
import okio.ByteString

internal interface ComputerChannel : Closeable {
    val generation: String
    val disconnected: Deferred<Unit>
    suspend fun request(method: String, params: JsonObject, timeout: Long = 15_000L): JsonObject
    fun notify(method: String, params: JsonObject): Boolean
    suspend fun next(): JsonObject
}

internal fun failureOf(error: Throwable) = when (error) {
    is LinkError -> error
    is SSLException, is CertificateException -> LinkError(LinkProblem.CERTIFICATE)
    is SecurityException -> LinkError(LinkProblem.DENIED)
    else -> LinkError(LinkProblem.NETWORK)
}

/**
 * A fresh authenticated WSS connection for each generation. The QR certificate is this
 * connection's trust anchor. Platform hostname validation AND a public key pin still apply.
 * No token in a URL, HTTP header, untrusted exception message or log.
 */
internal class ComputerSocket private constructor() : ComputerChannel, WebSocketListener() {
    companion object {
        private val base by lazy {
            OkHttpClient.Builder().connectTimeout(8,TimeUnit.SECONDS)
                .writeTimeout(15,TimeUnit.SECONDS).readTimeout(0,TimeUnit.SECONDS)
                .pingInterval(18,TimeUnit.SECONDS).retryOnConnectionFailure(false)
                .proxy(Proxy.NO_PROXY).followRedirects(false).followSslRedirects(false).build()
        }

        suspend fun connect(endpoint: ComputerAddress): ComputerChannel = withContext(Dispatchers.IO) {
            ensure(BuildConfig.COMPUTER_PREVIEW,LinkProblem.UNSUPPORTED)
            val uri = endpoint.validate(BuildConfig.DEBUG)
            val certificate = endpoint.identity()
            val anchor = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
                load(null, null)
                setCertificateEntry("paired-bridge",certificate)
            }
            val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
                init(anchor)
            }
            val trust = factory.trustManagers.filterIsInstance<X509TrustManager>().single()
            val tls = SSLContext.getInstance("TLS").apply { init(null,arrayOf(trust),null) }
            val client = base.newBuilder()
                .sslSocketFactory(tls.socketFactory,trust)
                .certificatePinner(CertificatePinner.Builder().add(uri.host,CertificatePinner.pin(certificate)).build())
                .build()
            val channel = ComputerSocket()
            try {
                val request = Request.Builder().url(uri.toASCIIString()).build()
                channel.socket = client.newWebSocket(request,channel)
                withTimeoutOrNull(12_000L) { channel.opened.await() } ?: throw LinkError(LinkProblem.NETWORK)
                channel
            } catch (e: Throwable) {
                channel.close()
                if (e is CancellationException) throw e
                throw failureOf(e)
            }
        }
    }
    override val generation = newId()
    private val waiting = ConcurrentHashMap<String,CompletableDeferred<JsonObject>>()
    private val counter = AtomicLong()
    private val ended = AtomicBoolean()
    private val opened = CompletableDeferred<Unit>()
    override val disconnected = CompletableDeferred<Unit>()
    private val inbox = Channel<JsonObject>(128)
    private val queued = AtomicLong()
    @Volatile private var socket: WebSocket? = null
    @Volatile private var failure = LinkError(LinkProblem.OFFLINE)

    override fun onOpen(webSocket: WebSocket, response: Response) {
        if (ended.get()) webSocket.cancel() else opened.complete(Unit)
    }

    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = finish(failureOf(t))
    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = finish(LinkError(LinkProblem.OFFLINE))
    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
        webSocket.close(1000,null)
        finish(LinkError(LinkProblem.OFFLINE))
    }

    override fun onMessage(webSocket: WebSocket, bytes: ByteString) = finish(LinkError(LinkProblem.PROTOCOL))

    override fun onMessage(webSocket: WebSocket, text: String) {
        if (ended.get()) return
        try {
            ensure(text.length <= 1_048_576,LinkProblem.TOO_LARGE)
            val frame = codec.parseToJsonElement(text).jsonObject
            ensure(frame.str("jsonrpc") == "2.0")
            val id = frame.str("id")
            if (id != null) {
                ensure("method" !in frame)
                waiting.remove(id)?.complete(frame)
            } else {
                val params = frame["params"] as? JsonObject ?: throw LinkError(LinkProblem.PROTOCOL)
                when (frame.str("method")) {
                    "turn.event" -> {
                        ensure(queued.addAndGet(params.toString().length.toLong()) <= 4_194_304L,LinkProblem.TOO_LARGE)
                        ensure(inbox.trySend(params).isSuccess,LinkProblem.TOO_LARGE)
                    }
                    "ping" -> notify("pong",buildJsonObject { put("generation",generation) })
                    "device.revoked" -> finish(LinkError(LinkProblem.REVOKED))
                    else -> throw LinkError(LinkProblem.PROTOCOL)
                }
            }
        } catch (e: Exception) {
            finish(e as? LinkError ?: LinkError(LinkProblem.PROTOCOL))
        }
    }

    private fun send(method: String, params: JsonObject, id: String?): Boolean {
        if (ended.get()) return false
        val payload = buildJsonObject {
            put("jsonrpc","2.0")
            if (id != null) put("id",id)
            put("method",method)
            put("params",params)
        }.toString()
        ensure(payload.length <= 12_000_000,LinkProblem.TOO_LARGE)
        return socket?.send(payload) == true
    }

    override fun notify(method: String, params: JsonObject) = send(method,params,null)

    override suspend fun request(method: String, params: JsonObject, timeout: Long): JsonObject {
        currentCoroutineContext().ensureActive()
        val id = "$generation-${counter.incrementAndGet()}"
        val value = CompletableDeferred<JsonObject>()
        waiting[id] = value
        try {
            if (!send(method,params,id)) throw failure
            val response = withTimeoutOrNull(timeout) { value.await() } ?: throw LinkError(LinkProblem.NETWORK)
            if ("error" in response) {
                val code = (response["error"] as? JsonObject)?.str("reason")
                throw LinkError(LinkProblem.entries.find { it.name == code } ?: LinkProblem.PROTOCOL)
            }
            return response["result"] as? JsonObject ?: throw LinkError(LinkProblem.PROTOCOL)
        } finally {
            waiting.remove(id)
            value.cancel()
        }
    }

    override suspend fun next(): JsonObject {
        val frame = inbox.receiveCatching().getOrNull() ?: throw failure
        queued.addAndGet(-frame.toString().length.toLong())
        return frame
    }

    private fun finish(reason: LinkError) {
        if (!ended.compareAndSet(false,true)) return
        failure = reason
        opened.completeExceptionally(reason)
        disconnected.complete(Unit)
        waiting.values.forEach { it.completeExceptionally(reason) }
        waiting.clear()
        inbox.cancel()
        socket?.cancel()
    }
    override fun close() = finish(LinkError(LinkProblem.OFFLINE))
}
