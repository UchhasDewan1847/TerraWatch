package com.terrawatch.web;

import io.lettuce.core.ClientOptions.DisconnectedBehavior;

import org.springframework.boot.data.redis.autoconfigure.LettuceClientOptionsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class RedisConfig {

	/**
	 * Normally, commands wait for a lost connection to return. One request can use Redis
	 * several times, so during an outage people would wait for seconds. Now they fail at
	 * once, and the callers continue without Redis.
	 */
	@Bean
	LettuceClientOptionsBuilderCustomizer failFastWithoutRedis() {
		return (options) -> options.disconnectedBehavior(DisconnectedBehavior.REJECT_COMMANDS);
	}

}
