package com.terrawatch.limits;

import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

/**
 * Counts how often something happens in a fixed time window. The counters live in Redis,
 * so all copies of the application count together.
 */
@Service
public class RateLimiter {

	private static final Logger log = LoggerFactory.getLogger(RateLimiter.class);

	private static final String PREFIX = "terrawatch:limit:";

	/**
	 * Redis runs a script without interruption. With two separate commands, a crash in
	 * between could leave a counter that never expires.
	 */
	@SuppressWarnings("rawtypes")
	private static final RedisScript<List> COUNT = RedisScript.of("""
			local count = redis.call('INCR', KEYS[1])
			if count == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end
			return { count, redis.call('PTTL', KEYS[1]) }
			""", List.class);

	private final StringRedisTemplate redis;

	RateLimiter(StringRedisTemplate redis) {
		this.redis = redis;
	}

	/**
	 * Counts one more attempt.
	 * @throws TooManyRequestsException if there were too many
	 */
	public void acquire(String key, int limit, Duration window) {
		List<?> result;
		try {
			result = count(key, window);
		}
		catch (DataAccessException ex) {
			// A choice: people must be able to confirm an alert while Redis is down
			log.warn("Rate limits are off, because Redis cannot be reached: {}", ex.getMessage());
			return;
		}
		if (((Number) result.get(0)).longValue() > limit) {
			long wait = Math.max(1000, ((Number) result.get(1)).longValue());
			throw new TooManyRequestsException(Duration.ofMillis(wait));
		}
	}

	/**
	 * For things that cost money. Here the choice is the opposite: without Redis nobody
	 * counts, so the answer is no.
	 * @return whether one more is allowed
	 */
	public boolean isWithinBudget(String key, int limit, Duration window) {
		try {
			return ((Number) count(key, window).get(0)).longValue() <= limit;
		}
		catch (DataAccessException ex) {
			log.warn("Not spending any money, because Redis cannot be reached: {}", ex.getMessage());
			return false;
		}
	}

	private List<?> count(String key, Duration window) {
		return this.redis.execute(COUNT, List.of(PREFIX + key), String.valueOf(window.toMillis()));
	}

	public void reset(String key) {
		try {
			this.redis.delete(PREFIX + key);
		}
		catch (DataAccessException ex) {
			log.warn("Could not reset a rate limit: {}", ex.getMessage());
		}
	}

}
