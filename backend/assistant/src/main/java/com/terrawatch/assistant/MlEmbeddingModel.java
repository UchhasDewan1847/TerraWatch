package com.terrawatch.assistant;

import java.util.ArrayList;
import java.util.List;

import com.terrawatch.ml.MlClient.TextKind;
import com.terrawatch.ml.MlClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

import org.springframework.stereotype.Component;

/** Connects Spring AI's vector store with our own Python service. */
@Component
class MlEmbeddingModel implements EmbeddingModel {

	private static final int DIMENSIONS = 384;

	private static final int TEXTS_PER_REQUEST = 32;

	private final MlClient ml;

	MlEmbeddingModel(MlClient ml) {
		this.ml = ml;
	}

	/** The vector store uses this for texts that it saves. */
	@Override
	public EmbeddingResponse call(EmbeddingRequest request) {
		List<String> texts = request.getInstructions();
		List<Embedding> result = new ArrayList<>();
		for (int i = 0; i < texts.size(); i += TEXTS_PER_REQUEST) {
			List<String> some = texts.subList(i, Math.min(i + TEXTS_PER_REQUEST, texts.size()));
			for (float[] vector : this.ml.embed(TextKind.PASSAGE, some)) {
				result.add(new Embedding(vector, result.size()));
			}
		}
		return new EmbeddingResponse(result);
	}

	/** The vector store uses this for questions. */
	@Override
	public float[] embed(String question) {
		return this.ml.embed(TextKind.QUERY, List.of(question)).getFirst();
	}

	@Override
	public float[] embed(Document document) {
		return this.ml.embed(TextKind.PASSAGE, List.of(getEmbeddingContent(document))).getFirst();
	}

	@Override
	public int dimensions() {
		return DIMENSIONS;
	}

}
