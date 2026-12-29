package com.terrawatch;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import com.terrawatch.testing.Containers;
import com.terrawatch.testing.FakeCore;
import com.terrawatch.testing.TestTime;

import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/**
 * Starts the whole service for a test. Using this everywhere gives every test the same
 * setup, so Spring starts the service and its containers only once.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import({ Containers.Postgres.class, Containers.Rabbit.class, Containers.Mongo.class, Containers.Redis.class,
		Containers.Mail.class, TestTime.class, FakeCore.class })
public @interface IntegrationTest {

}
