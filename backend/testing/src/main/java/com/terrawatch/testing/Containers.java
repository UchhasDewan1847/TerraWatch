package com.terrawatch.testing;

import java.nio.file.Path;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.ImageFromDockerfile;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/** The real databases and brokers for tests. Every service picks the ones it uses. */
public final class Containers {

	private Containers() {
	}

	@TestConfiguration(proxyBeanMethods = false)
	public static class Postgres {

		@Bean
		@ServiceConnection
		PostgreSQLContainer postgresContainer() {
			// The same image as in compose.yaml. Docker builds it once and then remembers it
			String image = new ImageFromDockerfile("terrawatch-postgres-test", false)
				.withFileFromPath(".", Path.of("../../infra/postgres"))
				.get();
			return new PostgreSQLContainer(DockerImageName.parse(image).asCompatibleSubstituteFor("postgres"));
		}

	}

	@TestConfiguration(proxyBeanMethods = false)
	public static class Rabbit {

		@Bean
		@ServiceConnection
		RabbitMQContainer rabbitContainer() {
			return new RabbitMQContainer("rabbitmq:4-management-alpine");
		}

	}

	@TestConfiguration(proxyBeanMethods = false)
	public static class Kafka {

		@Bean
		@ServiceConnection
		KafkaContainer kafkaContainer() {
			return new KafkaContainer("apache/kafka-native:4.4.0").withEnv("KAFKA_GROUP_INITIAL_REBALANCE_DELAY_MS",
					"0");
		}

	}

	@TestConfiguration(proxyBeanMethods = false)
	public static class Mongo {

		@Bean
		@ServiceConnection
		MongoDBContainer mongoContainer() {
			return new MongoDBContainer("mongo:8.0").withCommand("--wiredTigerCacheSizeGB", "0.25");
		}

	}

	@TestConfiguration(proxyBeanMethods = false)
	public static class Redis {

		@Bean
		@ServiceConnection(name = "redis")
		GenericContainer<?> redisContainer() {
			return new GenericContainer<>("redis:8-alpine").withExposedPorts(6379);
		}

	}

	@TestConfiguration(proxyBeanMethods = false)
	public static class Mail {

		@Bean
		GenericContainer<?> mailpitContainer() {
			return new GenericContainer<>("axllent/mailpit:v1.35.1").withExposedPorts(1025, 8025)
				.waitingFor(Wait.forHttp("/readyz").forPort(8025));
		}

		@Bean
		DynamicPropertyRegistrar mailProperties(GenericContainer<?> mailpitContainer) {
			return (registry) -> {
				registry.add("spring.mail.host", mailpitContainer::getHost);
				registry.add("spring.mail.port", () -> mailpitContainer.getMappedPort(1025));
				registry.add("test.mailpit-url", () -> "http://%s:%d".formatted(mailpitContainer.getHost(),
						mailpitContainer.getMappedPort(8025)));
			};
		}

	}

}
