package com.terrawatch;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.springframework.web.util.UriComponentsBuilder;

import static java.nio.charset.StandardCharsets.UTF_8;

/** Behaves like the weather service. Every place has two hours with 38 °C. */
@TestConfiguration(proxyBeanMethods = false)
public class FakeSources {

	/** The latitudes that were asked for, such as "24.0,37.0". */
	public final List<String> requests = new CopyOnWriteArrayList<>();

	private volatile boolean broken;

	public void setBroken(boolean broken) {
		this.broken = broken;
	}

	@Bean(destroyMethod = "")
	HttpServer weatherServer() throws IOException {
		HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		server.createContext("/forecast", this::answer);
		server.start();
		return server;
	}

	@Bean
	DynamicPropertyRegistrar weatherProperties(HttpServer weatherServer) {
		return (registry) -> registry.add("terrawatch.weather.url",
				() -> "http://localhost:" + weatherServer.getAddress().getPort() + "/forecast");
	}

	private void answer(HttpExchange exchange) throws IOException {
		String latitudes = UriComponentsBuilder.fromUri(exchange.getRequestURI())
			.build()
			.getQueryParams()
			.getFirst("latitude");
		this.requests.add(latitudes);
		String place = """
				{"hourly":{"time":[3600,7200],"temperature_2m":[38,38],"relative_humidity_2m":[50,50]}}""";
		int places = latitudes.split(",").length;
		byte[] body = ((places == 1) ? place : "[" + String.join(",", java.util.Collections.nCopies(places, place)) + "]")
			.getBytes(UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(this.broken ? 503 : 200, body.length);
		exchange.getResponseBody().write(body);
		exchange.close();
	}

}
