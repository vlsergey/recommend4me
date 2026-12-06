package io.github.vlsergey.recommend4me.scenario.picture

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/**
 * The host of the pictures of the sites of the tests, one of the sites of the tests (`FakeSites`): the pictures it
 * gives are made here, each of a colour with a stripe of its own across it, which the encoder of the tests reads
 * (`PixelsEncoder`) — two of one colour alike, of others not.
 */
object HostedPictures {
    /** The address of the host. */
    const val BASE = "https://pictures.example"

    /** The rows of a picture's stripe. */
    private val STRIPE = 12..19

    private const val WIDTH = 64
    private const val HEIGHT = 32
    private const val STRIPE_MASK = 0x202020

    /** A picture of 64×32 of the colour [rgb] with a stripe of its own across it, as a PNG. */
    fun picture(rgb: Int): ByteArray {
        val image = BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until HEIGHT) for (x in 0 until WIDTH) image.setRGB(
            x,
            y,
            if (y in STRIPE) rgb xor STRIPE_MASK else rgb,
        )
        return ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()
    }

    /** The name of a picture of the colour [rgb] on the host: `pic-<rgb in hex>.png`. */
    fun pictureOf(rgb: Int) = "pic-%06x.png".format(rgb)
}
