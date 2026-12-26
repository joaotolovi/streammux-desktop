package stream.streammux.app.title

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CoverScaleTest {
    @Test
    fun `the film inside its trailer covers any window`() {
        for ((width, height) in listOf(1600f to 900f, 960f to 420f, 3440f to 900f, 800f to 1200f)) for (shape in listOf(16f / 9f, 2.39f, 4f / 3f)) {
            val scale = coverScale(width, height, shape)
            val shown = minOf(width, height * shape) * scale
            assertTrue(shown >= width - 0.5f, "$width x $height, $shape: $shown wide")
            assertTrue(shown / maxOf(shape, 2.39f) >= height - 0.5f, "$width x $height, $shape: ${shown / shape} high")
        }
        assertEquals(1f, coverScale(0f, 0f, 1.78f))
    }

    @Test
    fun `a title's language is told in the reader's words`() {
        assertEquals("Dublado", spokenIn("Português", "pt-BR", null, "United States", "Dublado"))
        assertEquals("Português", spokenIn("Português", "pt-BR", null, "Brazil", "Dublado"))
        assertEquals("Inglês", spokenIn("English", "pt-BR", "en", null, "Dublado"))
    }
}
