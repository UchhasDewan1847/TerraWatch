package com.terrawatch.ingestion;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Remembers in Redis which revision of each earthquake was sent last. This only saves
 * work: if the memory is lost, everything is sent again and the readers ignore repeats.
 */
@Component
class SeenRevisions {

	private static final Logger log = LoggerFactory.getLogger(SeenRevisions.class);

	private static final String PREFIX = "terrawatch:usgs:";

	/** The download covers one day, so an entry is not needed for longer than two. */
	private static final Duration KEPT = Duration.ofDays(2);

	private final StringRedisTemplate redis;

	SeenRevisions(StringRedisTemplate redis) {
		this.redis = redis;
	}

	List<UsgsFeature> withoutSeen(List<UsgsFeature> features) {
		if (features.isEmpty()) {
			return features;
		}
		try {
			List<String> known = this.redis.opsForValue()
				.multiGet(features.stream().map((feature) -> PREFIX + feature.id()).toList());
			List<UsgsFeature> unseen = new ArrayList<>();
			for (int i = 0; i < features.size(); i++) {
				if (!String.valueOf(features.get(i).updated()).equals(known.get(i))) {
					unseen.add(features.get(i));
				}
			}
			return unseen;
		}
		catch (DataAccessException ex) {
			log.warn("Redis cannot be reached, so all earthquakes are sent again: {}", ex.getMessage());
			return features;
		}
	}

	void remember(List<UsgsFeature> features) {
		try {
			// One round trip for all of them
			this.redis.executePipelined((RedisCallback<Object>) (connection) -> {
				for (UsgsFeature feature : features) {
					connection.stringCommands()
						.setEx((PREFIX + feature.id()).getBytes(), KEPT.toSeconds(),
								String.valueOf(feature.updated()).getBytes());
				}
				return null;
			});
		}
		catch (DataAccessException ex) {
			log.warn("Could not remember which earthquakes were sent: {}", ex.getMessage());
		}
	}

}
