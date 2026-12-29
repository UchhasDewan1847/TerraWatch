package com.terrawatch.ingestion;

import java.net.URI;
import java.time.Duration;

import org.junit.jupiter.api.Test;

import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class UsgsClientTests {

	@Test
	void leavesOutBrokenEntries() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		server.expect(requestTo("https://usgs.test/feed")).andRespond(withSuccess("""
				{"type":"FeatureCollection","features":[
				 {"id":"a1","properties":{"mag":4.2,"place":"Near Dhaka","time":1000,"updated":2000,"extra":1},
				  "geometry":{"type":"Point","coordinates":[90.4,23.8,10.5]}},
				 {"id":"broken","properties":{}},
				 {"id":"a2","properties":{"mag":null,"place":null,"time":3000,"updated":4000},
				  "geometry":{"type":"Point","coordinates":[1.0,2.0,null]}}]}
				""", MediaType.APPLICATION_JSON));
		UsgsClient client = new UsgsClient(builder,
				new UsgsProperties(true, URI.create("https://usgs.test/feed"), Duration.ofMinutes(1)));

		assertThat(client.fetchLatest()).extracting(UsgsFeature::id, UsgsFeature::updated)
			.containsExactly(tuple("a1", 2000L), tuple("a2", 4000L));
	}

}
