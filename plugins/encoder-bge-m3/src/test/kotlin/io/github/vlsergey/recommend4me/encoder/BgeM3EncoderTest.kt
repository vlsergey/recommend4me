package io.github.vlsergey.recommend4me.encoder

import io.github.vlsergey.recommend4me.onnx.Onnx
import io.github.vlsergey.recommend4me.onnx.defaultModelsDir
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Tag

/**
 * The real model's work, where its files are: what it says of texts — a query in Russian finding the English text about
 * the same — besides the encoder's own work ([BgeM3Mechanics]), which a model of a few words checks in every build
 * ([BgeM3TinyModelTest]).
 */
// More than a few seconds: in CI alone — the local build's tests take a minute at most together (user, 2026-11-18)
@Tag("ci")
class BgeM3EncoderTest : BgeM3Mechanics() {

    override val onnx = Onnx(defaultModelsDir())

    @Test
    fun `a Russian query finds the English text about the same`() {
        assumeTrue(encoder.ready(), "bge-m3 files are not in the models folder")
        val (dragons, college) =
            encoder
                .encode(
                    listOf(
                        "An epic fantasy adventure: you ride dragons, fight knights and explore a magic kingdom.",
                        "A romance at college: you date your classmates, attend lectures and go to parties.",
                    )
                )
                .map { it!! }
        val dragonsQuery = encoder.encode(listOf("фэнтези с драконами"), TextKind.QUERY).single()!!
        val collegeQuery = encoder.encode(listOf("студенческая жизнь в университете"), TextKind.QUERY).single()!!
        assertEquals(BgeM3Encoder.DIM, dragons.size)
        assertTrue(cos(dragonsQuery, dragons) > cos(dragonsQuery, college))
        assertTrue(cos(collegeQuery, college) > cos(collegeQuery, dragons))
    }

    @Test
    fun `a detective in Victorian London is not a Victor in London`() {
        assumeTrue(encoder.ready(), "bge-m3 files are not in the models folder")
        val (holmes, victor) =
            encoder
                .encode(
                    listOf(
                        "Шерлок Холмс расследует загадочное убийство в туманном Лондоне конца девятнадцатого века.",
                        "Виктор переезжает в Лондон и открывает кофейню на окраине.",
                    )
                )
                .map { it!! }
        val q = encoder.encode(listOf("детектив в викторианском Лондоне"), TextKind.QUERY).single()!!
        assertTrue(cos(q, holmes) > cos(q, victor), "${cos(q, holmes)} vs ${cos(q, victor)}")
    }
}
