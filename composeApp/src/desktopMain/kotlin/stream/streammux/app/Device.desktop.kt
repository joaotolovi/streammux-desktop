package stream.streammux.app

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.features.addons.desktopHttpClient
import com.nuvio.app.features.player.desktop.DesktopHostOs
import java.awt.GraphicsEnvironment
import java.io.IOException
import java.net.NetworkInterface
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

internal actual fun systemName(): String = when (DesktopHostOs.current) {
    DesktopHostOs.WINDOWS -> "Windows"
    DesktopHostOs.MACOS -> "macOS"
    else -> "Linux"
}

internal actual fun measuredPlayback(): Map<String, Boolean?> = linkedMapOf(
    // Its player decodes every format; 4K is only worth its weight on a screen that shows more than Full HD.
    "4k" to widestScreen()?.let { it > 2000 },
    "dv" to false,
    "hevc" to true, "av1" to true, "dd" to true, "ddp" to true, "truehd" to true, "dts" to true,
)

/** In real pixels, whatever the system's scale. */
private fun widestScreen(): Int? = runCatching {
    GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.maxOf { it.displayMode.width }
}.getOrNull()

/** Gives StreamMux its time to prepare a title; every other server keeps upstream's limits. */
internal val streamMuxPatience = Interceptor { chain ->
    val request = chain.request()
    if (!StreamMux.serves(request.url.toString())) chain.proceed(request)
    else chain.withReadTimeout(StreamMux.START_WAIT_MS.toInt(), TimeUnit.MILLISECONDS).proceed(request)
}

private val notes by lazy { DesktopStorage.store("streammux_device") }

internal actual fun kept(name: String): String? = notes.getString(name)

internal actual fun keep(name: String, value: String) = notes.putString(name, value)

/** Java does not say what a network costs or is called: the addresses it gave this computer tell them apart. */
internal actual fun network(): Net? = runCatching {
    NetworkInterface.getNetworkInterfaces().asSequence()
        .filter { it.isUp && !it.isLoopback && !it.isVirtual && !it.isPointToPoint }
        .filter { BRIDGES.none(it.name::startsWith) }
        .flatMap { card -> card.interfaceAddresses.map { card.name + "/" + it.address.hostAddress } }
        .filter { ':' !in it }.sorted().toList()
}.getOrNull()?.takeIf { it.isNotEmpty() }?.let { Net("computer", it.joinToString(","), metered = false) }

/** Networks inside the computer, which say nothing of the way out. */
private val BRIDGES = listOf("docker", "veth", "br-", "virbr", "podman", "vmnet", "vboxnet")

internal actual fun onNetworkChange(changed: () -> Unit) {
    thread(name = "streammux-network", isDaemon = true) {
        var last = network()
        while (true) {
            Thread.sleep(10_000L)
            val now = network()
            if (now != last && now != null) changed()
            last = now
        }
    }
}

/** Null when nothing answered. */
private suspend fun <T> ask(request: Request.Builder, waitMs: Long, headers: Map<String, String>, read: (Response) -> T): T? =
    suspendCancellableCoroutine { waits ->
        headers.forEach { (name, value) -> request.header(name, value) }
        val call = desktopHttpClient.newBuilder().apply { interceptors().remove(streamMuxPatience) }
            .readTimeout(waitMs, TimeUnit.MILLISECONDS).callTimeout(waitMs, TimeUnit.MILLISECONDS).build().newCall(request.build())
        waits.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = waits.resume(null)
            override fun onResponse(call: Call, response: Response) = waits.resume(runCatching { response.use(read) }.getOrNull()).also { call.cancel() }
        })
    }

internal actual suspend fun post(url: String, headers: Map<String, String>, waitMs: Long): Answer =
    ask(Request.Builder().url(url).post(ByteArray(0).toRequestBody()), waitMs, headers) { Answer(it.code, it.body?.string().orEmpty()) } ?: Answer(0, "")

internal actual suspend fun receive(url: String, headers: Map<String, String>, meter: RateMeter) {
    ask(Request.Builder().url(url).header("Cache-Control", "no-store"), 20_000L, headers) { answer ->
        val from = answer.body?.byteStream()?.takeIf { answer.isSuccessful } ?: return@ask
        val block = ByteArray(64 * 1024)
        while (true) {
            val read = from.read(block)
            if (read < 0 || !meter.took(read, clockMs())) break
        }
    }
}

/**
 * How mpv's own reader treats a play of ours. Left alone it skips every piece of film that does not
 * come, and the picture runs ahead; so it asks for the same piece again, for three minutes, while
 * [FilmKeeper] finds another source. Null for any other link.
 */
internal fun readerOptions(link: String): String? = if (!PlayLinks.isPlay(link)) null else
    "reconnect=1,reconnect_on_network_error=1,reconnect_on_http_error=%27%404,408,429,500,502,503,504,reconnect_delay_max=3,seg_max_retry=45"

/** Keeps what mpv said of an error for [FilmKeeper]; the player's screen only hears its message. */
internal fun noteFilmError(link: String, code: Int, logLine: String?, status: Int?) {
    val network = listOf("timed out", "Connection", "Network", "resolve", "Input/output error", "tls", "TLS")
    val kind = FilmErrors.kindOf(status) ?: when {
        logLine != null && network.any { it in logLine } -> Retries.Kind.NETWORK
        // -13 is mpv's "loading failed": the link did not open.
        code == -13 -> Retries.Kind.NETWORK
        else -> Retries.Kind.FORMAT
    }
    FilmErrors.note(link, kind, status)
}
