#!/bin/sh
# Downloads the search model (125 MB, MIT license) into ./models, or into the given folder.
# The version is fixed and checked, so everyone gets exactly the same files.
set -eu
folder=${1:-models}
base=https://huggingface.co/Xenova/multilingual-e5-small/resolve/761b726dd34fb83930e26aab4e9ac3899aa1fa78
mkdir -p "$folder"
curl -fsSL -o "$folder/model.onnx" "$base/onnx/model_quantized.onnx"
curl -fsSL -o "$folder/sentencepiece.bpe.model" "$base/sentencepiece.bpe.model"
cd "$folder"
sha256sum -c <<SUMS
f80102d3f2a1229f387d3c81909990d8945513e347b0eab049f7de3c6f98c193  model.onnx
cfc8146abe2a0488e9e2a0c56de7952f7c11ab059eca145a0a727afce0db2865  sentencepiece.bpe.model
SUMS
