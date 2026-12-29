package com.terrawatch.assistant;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import com.terrawatch.ml.MlUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** The safety guidance in resources/guidance, searchable by meaning. */
@Component
class GuidanceLibrary {

	private static final Logger log = LoggerFactory.getLogger(GuidanceLibrary.class);

	/** Measured with ml/evals/search_quality.py: more sections find nothing more. */
	private static final int FOUND = 6;

	/** The search can miss an emergency, so what saves lives is always included. */
	private static final Set<String> ALWAYS = Set.of("How to recognise heat stroke", "What to do first");

	private final VectorStore store;

	private final JdbcClient jdbc;

	/** The id comes from the text, so a changed section gets a new one. */
	private final Map<UUID, Passage> passages = new LinkedHashMap<>();

	private volatile boolean indexed;

	GuidanceLibrary(VectorStore store, JdbcClient jdbc) throws IOException {
		this.store = store;
		this.jdbc = jdbc;
		for (Resource file : new PathMatchingResourcePatternResolver().getResources("classpath:guidance/*.md")) {
			for (Passage passage : split(file.getContentAsString(StandardCharsets.UTF_8))) {
				this.passages.put(UUID.nameUUIDFromBytes(passage.searchText().getBytes(StandardCharsets.UTF_8)),
						passage);
			}
		}
	}

	/** One piece per section: small enough to be about one thing, large enough to make sense. */
	static List<Passage> split(String file) {
		String[] parts = file.strip().split("\n## ");
		String title = parts[0].lines().findFirst().orElseThrow().replaceFirst("^# ", "");
		String url = parts[0].lines()
			.filter((line) -> line.startsWith("Source: "))
			.findFirst()
			.orElseThrow()
			.replaceFirst("^Source: ", "");
		List<Passage> result = new ArrayList<>();
		for (int i = 1; i < parts.length; i++) {
			String[] section = parts[i].split("\n", 2);
			result.add(new Passage(title, section[0].strip(), url, section[1].strip()));
		}
		return result;
	}

	/** Brings the database in line with the files. Tries again while the ML service is down. */
	@Scheduled(fixedDelay = 30, timeUnit = TimeUnit.SECONDS)
	void index() {
		if (this.indexed) {
			return;
		}
		Set<UUID> stored = new HashSet<>(this.jdbc.sql("select id from guidance_passage").query(UUID.class).list());
		List<Document> added = this.passages.entrySet()
			.stream()
			.filter((entry) -> !stored.contains(entry.getKey()))
			.map((entry) -> new Document(entry.getKey().toString(), entry.getValue().searchText(), Map.of()))
			.toList();
		List<String> removed = stored.stream()
			.filter((id) -> !this.passages.containsKey(id))
			.map(UUID::toString)
			.toList();
		try {
			if (!added.isEmpty()) {
				this.store.add(added);
			}
			if (!removed.isEmpty()) {
				this.store.delete(removed);
			}
			this.indexed = true;
			log.info("Guidance is searchable: {} sections, {} added, {} removed", this.passages.size(), added.size(),
					removed.size());
		}
		catch (MlUnavailableException ex) {
			log.warn("Guidance is not searchable yet. {}", ex.getMessage());
		}
	}

	/** The best matches first, then the sections that are always included. */
	List<Passage> search(String question) {
		Set<Passage> result = new LinkedHashSet<>();
		for (Document found : this.store
			.similaritySearch(SearchRequest.builder().query(question).topK(FOUND).similarityThresholdAll().build())) {
			Passage passage = this.passages.get(UUID.fromString(found.getId()));
			if (passage != null) {
				result.add(passage);
			}
		}
		this.passages.values().stream().filter((passage) -> ALWAYS.contains(passage.section())).forEach(result::add);
		return List.copyOf(result);
	}

}
