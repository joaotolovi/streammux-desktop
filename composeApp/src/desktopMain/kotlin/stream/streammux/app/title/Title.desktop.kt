package stream.streammux.app.title

import com.nuvio.app.features.addons.desktopHttpClient

internal actual suspend fun listen(url: String, headers: Map<String, String>, heard: (event: String, data: String) -> Boolean) =
    listenWith(desktopHttpClient, url, headers, heard)

/** Nothing here decodes a sound on its own, so a dub keeps the picture it came with. */
internal actual val comparesSounds = false

internal actual suspend fun soundSwells(data: ByteArray): FloatArray? = null

/** The widest a film usually is. Its trailer comes in a 16:9 picture with a black bar above and one below. */
private const val WIDEST = 2.39f

/** How much a picture of [shape], width by height, grows from fitting a box to its film covering that box. */
internal fun coverScale(width: Float, height: Float, shape: Float): Float {
    if (width <= 0f || height <= 0f || shape <= 0f) return 1f
    val shown = minOf(width, height * shape)
    return maxOf(width / shown, height * maxOf(shape, WIDEST) / shown)
}
