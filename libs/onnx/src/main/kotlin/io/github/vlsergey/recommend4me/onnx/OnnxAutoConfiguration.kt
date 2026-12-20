package io.github.vlsergey.recommend4me.onnx

import io.github.vlsergey.recommend4me.matrix.CardSource
import io.github.vlsergey.recommend4me.matrix.Cublas
import java.nio.file.Path
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.annotation.Bean
import org.springframework.util.unit.DataSize

/**
 * The one ONNX runtime of the process, for every encoder plugin that brings this library: the graphs in
 * `<data-dir>/models`, the CUDA libraries in `<data-dir>/cuda`, the card used when `recommend4me.gpu` is on.
 */
@AutoConfiguration
class OnnxAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    fun onnx(
        @Value("\${recommend4me.models-dir:\${recommend4me.data-dir}/models}") modelsDir: String,
        @Value("\${recommend4me.gpu:false}") gpu: Boolean,
        @Value("\${recommend4me.cuda-dir:\${recommend4me.data-dir}/cuda}") cudaDir: String,
        @Value("\${recommend4me.onnx.profile:}") profile: String,
        @Value("\${recommend4me.onnx.unlocked-model-size:$DEFAULT_UNLOCKED_BYTES}") unlocked: String,
    ): Onnx =
        Onnx(
            Path.of(modelsDir),
            gpu,
            Path.of(cudaDir),
            profile.ifBlank { null },
            unlockedModelBytes = DataSize.parse(unlocked).toBytes(),
        )

    /** The products' library on the card, of the runtime's own CUDA libraries: none on the CPU. */
    @Bean
    @ConditionalOnMissingBean
    fun cardSource(onnx: Onnx): CardSource = CardSource { onnx.cudaLibraries()?.let(Cublas::open) }
}
