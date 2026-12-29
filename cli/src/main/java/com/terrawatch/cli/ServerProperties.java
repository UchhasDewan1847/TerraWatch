package com.terrawatch.cli;

import java.net.URI;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("terrawatch")
record ServerProperties(URI url, String email, String password) {

	private static final Set<String> THIS_COMPUTER = Set.of("localhost", "127.0.0.1", "[::1]");

	ServerProperties {
		if (!"https".equals(url.getScheme()) && !THIS_COMPUTER.contains(url.getHost())) {
			throw new IllegalArgumentException("Use https for " + url.getHost() + ", or the password can be read on the way");
		}
	}

}
