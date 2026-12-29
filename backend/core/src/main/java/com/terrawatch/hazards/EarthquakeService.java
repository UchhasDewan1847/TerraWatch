package com.terrawatch.hazards;

import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.terrawatch.messages.LiveUpdates;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EarthquakeService {

	/** Older earthquakes also arrive, for example after an outage, but are not news. */
	private static final Duration NEWS = Duration.ofHours(1);

	private final EarthquakeRepository repository;

	private final LiveUpdates live;

	private final Clock clock;

	EarthquakeService(EarthquakeRepository repository, LiveUpdates live, Clock clock) {
		this.repository = repository;
		this.live = live;
		this.clock = clock;
	}

	/**
	 * Saves new earthquakes and refreshes ones the source has revised. Calling it again
	 * with the same reports changes nothing.
	 */
	@Transactional
	public RecordResult recordAll(List<EarthquakeReport> reports) {
		Map<String, Earthquake> known = findKnown(reports);
		int inserted = 0;
		int updated = 0;
		int unchanged = 0;
		for (EarthquakeReport report : reports) {
			Earthquake existing = known.get(report.sourceId());
			if (existing == null) {
				// Remember it, in case the same earthquake appears twice in one list
				Earthquake added = this.repository.save(new Earthquake(report));
				known.put(report.sourceId(), added);
				announce(added, report.occurredAt().isAfter(this.clock.instant().minus(NEWS)));
				inserted++;
			}
			else if (report.sourceUpdatedAt().isAfter(existing.getSourceUpdatedAt())) {
				// No save needed: Hibernate writes changes to loaded entities at commit
				existing.apply(report);
				announce(existing, false);
				updated++;
			}
			else {
				unchanged++;
			}
		}
		return new RecordResult(inserted, updated, unchanged);
	}

	private void announce(Earthquake quake, boolean news) {
		this.live.send(EarthquakeTopic.NAME, new EarthquakeTopic.Update(EarthquakeResponse.from(quake), news));
	}

	/** Loads every earthquake we already have with a single query. */
	private Map<String, Earthquake> findKnown(List<EarthquakeReport> reports) {
		List<String> sourceIds = reports.stream().map(EarthquakeReport::sourceId).toList();
		Map<String, Earthquake> known = new HashMap<>();
		for (Earthquake earthquake : this.repository.findAllBySourceIdIn(sourceIds)) {
			known.put(earthquake.getSourceId(), earthquake);
		}
		return known;
	}

	@Transactional(readOnly = true)
	Page<Earthquake> search(EarthquakeSearch search, Pageable pageable) {
		return this.repository.findAll(EarthquakeSpecifications.matching(search), pageable);
	}

	@Transactional(readOnly = true)
	Optional<Earthquake> findById(long id) {
		return this.repository.findById(id);
	}

}
