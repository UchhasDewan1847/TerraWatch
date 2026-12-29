package com.terrawatch.risk;

import java.time.Duration;
import java.util.List;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

@Configuration
@EnableCaching
class CacheConfig implements CachingConfigurer {

	static final String OUTLOOK = "outlook";

	/** A safety net. Normally a new forecast removes the old value at once. */
	private static final Duration TIME_TO_LIVE = Duration.ofMinutes(5);

	@Bean
	RedisCacheManager cacheManager(RedisConnectionFactory redis, JsonMapper json) {
		JavaType hours = json.getTypeFactory().constructCollectionType(List.class, HourlyRisk.class);
		return RedisCacheManager.builder(redis)
			.withCacheConfiguration(OUTLOOK, RedisCacheConfiguration.defaultCacheConfig()
				.prefixCacheNameWith("terrawatch:cache:")
				.entryTtl(TIME_TO_LIVE)
				.serializeValuesWith(SerializationPair.fromSerializer(new JacksonJsonRedisSerializer<>(json, hours))))
			// Waits for the commit. Otherwise another request could store the old value
			// again, just before the new one becomes visible.
			.transactionAware()
			.disableCreateOnMissingCache()
			.build();
	}

	/** Without Redis, the application is slower but still works. */
	@Override
	public CacheErrorHandler errorHandler() {
		return new LoggingCacheErrorHandler();
	}

}
