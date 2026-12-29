package com.terrawatch.gateway;

import java.time.Duration;

import io.lettuce.core.ClientOptions.DisconnectedBehavior;
import reactor.core.publisher.Mono;

import org.springframework.boot.data.redis.autoconfigure.LettuceClientOptionsBuilderCustomizer;
import org.springframework.cloud.gateway.config.HttpClientCustomizer;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class GatewayConfig {

	/** The request limit counts for each address. */
	@Bean
	KeyResolver addressKey() {
		return (exchange) -> Mono.justOrEmpty(exchange.getRequest().getRemoteAddress())
			.map((address) -> address.getHostString());
	}

	/** Without Redis there is no limit, and nobody should wait for that to become clear. */
	@Bean
	LettuceClientOptionsBuilderCustomizer failFastWithoutRedis() {
		return (options) -> options.disconnectedBehavior(DisconnectedBehavior.REJECT_COMMANDS);
	}

	/**
	 * A service that starts again often gets a new address. Docker claims that the old one
	 * is good for ten minutes, and without this we would keep calling it that long.
	 */
	@Bean
	HttpClientCustomizer forgetAddressesSoon() {
		return (client) -> client.resolver((names) -> names.cacheMaxTimeToLive(Duration.ofSeconds(5)));
	}

}
