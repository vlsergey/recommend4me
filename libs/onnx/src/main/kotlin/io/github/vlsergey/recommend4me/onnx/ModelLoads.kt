package io.github.vlsergey.recommend4me.onnx

/** File bytes read to open a named graph, including external weights. Supplied by the plugin. */
class OnnxModel(val name: String, val bytes: Long) {
    init {
        require(bytes >= 0)
    }
}

internal const val DEFAULT_UNLOCKED_BYTES = 16L shl 20

/** Serialize only large file loads. A temporary CPU session reads the same files as the kept session. */
internal class ModelLoads(private val unlockedBytes: Long) {
    init {
        require(unlockedBytes >= 0)
    }

    fun <T> open(model: OnnxModel, load: () -> T): T =
        if (model.bytes <= unlockedBytes) load() else synchronized(this, load)
}
