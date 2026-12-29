package com.terrawatch;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.springframework.web.util.UriComponentsBuilder;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * A small web server that behaves like the weather archive, so tests use real HTTP. Every
 * hour is 38 °C from 06:00 to 09:59 UTC and 20 °C otherwise, always with 50% humidity.
 */
@TestConfiguration(proxyBeanMethods = false)
public class FakeWeatherArchive {

	/** Requests so far, such as "24.0 2023-01-01". */
	public final List<String> requests = new CopyOnWriteArrayList<>();

	private volatile Predicate<String> broken = (request) -> false;

	public void reset() {
		this.requests.clear();
		this.broken = (request) -> false;
	}

	public void failWhen(Predicate<String> broken) {
		this.broken = broken;
	}

	@Bean(destroyMethod = "")
	HttpServer weatherArchiveServer() throws IOException {
		HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
		server.createContext("/archive", this::answer);
		server.start();
		return server;
	}

	@Bean
	DynamicPropertyRegistrar archiveProperties(HttpServer weatherArchiveServer) {
		return (registry) -> registry.add("terrawatch.history.url",
				() -> "http://localhost:" + weatherArchiveServer.getAddress().getPort() + "/archive");
	}

	private void answer(HttpExchange exchange) throws IOException {
		var query = UriComponentsBuilder.fromUri(exchange.getRequestURI()).build().getQueryParams();
		LocalDate from = LocalDate.parse(query.getFirst("start_date"));
		LocalDate to = LocalDate.parse(query.getFirst("end_date"));
		String request = query.getFirst("latitude") + " " + from;
		this.requests.add(request);
		if (this.broken.test(request)) {
			exchange.sendResponseHeaders(503, -1);
			exchange.close();
			return;
		}
		long first = from.atStartOfDay().toEpochSecond(ZoneOffset.UTC);
		long last = to.plusDays(1).atStartOfDay().toEpochSecond(ZoneOffset.UTC);
		List<Long> times = LongStream.iterate(first, (time) -> time < last, (time) -> time + 3600).boxed().toList();
		byte[] body = """
				{"hourly":{"time":%s,"temperature_2m":%s,"relative_humidity_2m":%s}}""".formatted(times,
				times.stream()
					.map((time) -> (time / 3600 % 24 >= 6 && time / 3600 % 24 < 10) ? "38" : "20")
					.collect(Collectors.joining(",", "[", "]")),
				times.stream().map((time) -> "50").collect(Collectors.joining(",", "[", "]")))
			.getBytes(UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(200, body.length);
		exchange.getResponseBody().write(body);
		exchange.close();
	}

}
