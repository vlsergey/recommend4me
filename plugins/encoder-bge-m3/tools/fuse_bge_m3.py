"""THE GRAPH OF bge-m3 FUSED, as the application reads it: the file published by Xenova/bge-m3 (README) is an
export of PyTorch node by node — 2482 of them, the attention of every layer a dozen reshapes, matrix products
and a softmax, every layer norm a mean, a power and a division. ONNX Runtime's own fusions at a session's
start leave it so; its offline optimizer makes of them the operators the CUDA provider has kernels of:
24 Attention, 48 SkipLayerNormalization, 24 BiasGelu, 207 nodes in all. Measured on an RTX 5080, a batch of
64 windows of 256 pieces: 146 ms before, 116 ms after — a quarter of the time of every chapter encoded.

The vectors move in their last digits alone (the cosine of a window's vector with its own before: 0.99996 at
worst of 64 windows of random pieces), as the half precision of the graph moves them anyway: the windows
already kept are not made again.

Run it once after fetching the model, and again whenever the model file is fetched anew (idempotent — a graph
already fused is left alone):

    python plugins/encoder-bge-m3/tools/fuse_bge_m3.py            # data/models/bge-m3-fp16.onnx in place
    python plugins/encoder-bge-m3/tools/fuse_bge_m3.py --model <file>

It needs onnxruntime and sympy (`pip install onnxruntime sympy`), of the runtime's own version where it can
be had: the fusions are the runtime's, and what a run of the fused graph takes of the card is measured of it
(`gradlew test --tests "*BgeM3RunMemory*" -PallTests`, the record beside the plugin's tests).
"""

import argparse
import os
import sys
from pathlib import Path

# XLM-RoBERTa large, as bge-m3 is: the heads and the width the fusions are made of
HEADS = 16
WIDTH = 1024
FUSED = "Attention"


def main() -> int:
    parser = argparse.ArgumentParser(description="The graph of bge-m3 fused for the CUDA provider")
    parser.add_argument(
        "--model",
        type=Path,
        default=Path("data/models/bge-m3-fp16.onnx"),
        help="The model file, fused in place (data/models/bge-m3-fp16.onnx)",
    )
    model = parser.parse_args().model
    if not model.is_file():
        print(f"No model file {model}: fetch it as the README says", file=sys.stderr)
        return 1

    import onnx
    from onnxruntime.transformers.optimizer import optimize_model

    graph = onnx.load(str(model), load_external_data=False).graph
    if any(node.op_type == FUSED for node in graph.node):
        print(f"{model} is fused already: {len(graph.node)} nodes")
        return 0

    print(f"{model}: {len(graph.node)} nodes, fusing")
    fused = optimize_model(
        str(model),
        model_type="bert",
        num_heads=HEADS,
        hidden_size=WIDTH,
        use_gpu=True,
        opt_level=0,
    )
    print(fused.get_fused_operator_statistics())
    # Written beside the model and moved onto it: a half-written graph never takes the place of a whole one
    beside = model.with_suffix(".fusing")
    fused.save_model_to_file(str(beside))
    os.replace(beside, model)
    print(f"{model}: {len(fused.model.graph.node)} nodes")
    return 0


if __name__ == "__main__":
    sys.exit(main())
