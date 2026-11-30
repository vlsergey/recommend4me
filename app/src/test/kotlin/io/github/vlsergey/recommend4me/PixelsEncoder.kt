package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.encoder.ImageEncoder
import io.github.vlsergey.recommend4me.encoder.PreparedPicture
import java.awt.image.BufferedImage
import kotlin.math.sqrt

/**
 * THE PICTURE ENCODER OF THE TESTS, as [SitePlugins.WordsEncoder] is their text encoder: a picture cut into a grid of
 * [GRID]×[GRID] cells, every cell's mean red, green and blue a number, the whole of unit length — two pictures of the
 * same colours in the same places alike, of others not. What the application does with a picture's vector — its
 * download, its analysis, the sets of a work's screenshots, the likeness to a marked one — is run on it in every
 * scenario of pictures, no model's file needed.
 */
class PixelsEncoder : ImageEncoder {
    override val id = "pixels"
    override val dim = GRID * GRID * CHANNELS

    override fun ready() = true

    /** The cells' colours of the picture, the costly part done off the encoder's thread. */
    private class Cells(val values: FloatArray) : PreparedPicture

    override fun prepare(image: BufferedImage): PreparedPicture {
        val sums = DoubleArray(dim)
        val counts = IntArray(GRID * GRID)
        for (y in 0 until image.height) for (x in 0 until image.width) {
            val cell = (y * GRID / image.height) * GRID + x * GRID / image.width
            val rgb = image.getRGB(x, y)
            sums[cell * CHANNELS] += (rgb shr RED and BYTE).toDouble()
            sums[cell * CHANNELS + 1] += (rgb shr GREEN and BYTE).toDouble()
            sums[cell * CHANNELS + 2] += (rgb and BYTE).toDouble()
            counts[cell]++
        }
        return Cells(FloatArray(dim) { k -> (sums[k] / counts[k / CHANNELS].coerceAtLeast(1) / BYTE).toFloat() })
    }

    override fun encode(pictures: List<PreparedPicture>): List<FloatArray> = pictures.map { p ->
        val v = (p as Cells).values
        val n = sqrt(v.sumOf { it.toDouble() * it }).toFloat().takeIf { it > 0f } ?: 1f
        FloatArray(dim) { v[it] / n }
    }

    private companion object {
        const val GRID = 8
        const val CHANNELS = 3
        const val RED = 16
        const val GREEN = 8
        const val BYTE = 0xFF
    }
}
