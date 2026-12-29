package com.terrawatch.gateway;

import java.nio.charset.StandardCharsets;

import reactor.core.publisher.Mono;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import org.springframework.web.util.UriUtils;

/**
 * Refuses addresses such as {@code /api/../internal/sites}. For the routes, that is an
 * address below /api, but the service that receives it could read it as /internal/sites.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class PathCheck implements WebFilter {

	@Override
	public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
		if (isPlain(exchange.getRequest().getURI().getRawPath())) {
			return chain.filter(exchange);
		}
		exchange.getResponse().setStatusCode(HttpStatus.BAD_REQUEST);
		return exchange.getResponse().setComplete();
	}

	private static boolean isPlain(String rawPath) {
		String path;
		try {
			path = UriUtils.decode(rawPath, StandardCharsets.UTF_8);
		}
		catch (IllegalArgumentException ex) {
			return false;
		}
		// None of our addresses contains any of these, or an encoded slash or percent sign
		return !path.contains("..") && !path.contains("//") && !path.contains(";") && !path.contains("\\")
				&& !path.contains("%") && path.chars().filter((c) -> c == '/').count() == rawPath.chars()
					.filter((c) -> c == '/')
					.count();
	}

}
