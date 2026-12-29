"""Turns text into vectors, so that texts with a similar meaning are close together.

The model is multilingual-e5-small. It understands about 100 languages, so a question in
Bangla can find guidance written in English.
"""

import os
from pathlib import Path
from typing import Literal

import numpy as np
import onnxruntime
from sentencepiece import SentencePieceProcessor

onnxruntime.disable_telemetry_events()  # it would send usage data to Microsoft

MAX_TOKENS = 512
BEGIN, PADDING, END, UNKNOWN = 0, 1, 2, 3  # special tokens of this model
FOLDER = Path(os.environ.get("MODEL_DIR", "models"))


class Embedder:
    def __init__(self, folder: Path = FOLDER):
        self.words = SentencePieceProcessor(model_file=str(folder / "sentencepiece.bpe.model"))
        options = onnxruntime.SessionOptions()
        options.intra_op_num_threads = 2
        options.enable_cpu_mem_arena = False  # slower, but gives memory back after a request
        self.session = onnxruntime.InferenceSession(
            str(folder / "model.onnx"), options, providers=["CPUExecutionProvider"]
        )
        self.inputs = {i.name for i in self.session.get_inputs()}

    def embed(self, texts: list[str], kind: Literal["query", "passage"]) -> np.ndarray:
        # This model was trained with these prefixes and works worse without them
        encoded = [self._tokens(f"{kind}: {text}") for text in texts]
        # Shorter texts are filled up, and the mask says which tokens are real
        ids = np.full((len(texts), max(map(len, encoded))), PADDING, dtype=np.int64)
        mask = np.zeros_like(ids)
        for row, tokens in enumerate(encoded):
            ids[row, : len(tokens)] = tokens
            mask[row, : len(tokens)] = 1
        feed = {"input_ids": ids, "attention_mask": mask, "token_type_ids": np.zeros_like(ids)}
        output = self.session.run(None, {k: v for k, v in feed.items() if k in self.inputs})[0]
        # The average of all real tokens, scaled to length 1
        weights = mask[:, :, None]
        vectors = (output * weights).sum(axis=1) / weights.sum(axis=1)
        return vectors / np.linalg.norm(vectors, axis=1, keepdims=True)

    def _tokens(self, text: str) -> list[int]:
        """The model numbers its vocabulary one higher than the word list does, after its own special tokens.

        The well-known "tokenizers" library knows this rule, but needs 300 MB for the same vocabulary.
        """
        words = [word + 1 if word else UNKNOWN for word in self.words.encode(text)]
        return [BEGIN, *words[: MAX_TOKENS - 2], END]
