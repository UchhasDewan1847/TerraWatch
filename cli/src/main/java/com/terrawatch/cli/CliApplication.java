package com.terrawatch.cli;

import java.util.Map;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.core.NestedExceptionUtils;

/** Without arguments this opens a shell. With arguments it runs one command and exits. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class CliApplication {

	public static void main(String[] args) {
		SpringApplication application = new SpringApplication(CliApplication.class);
		application.setDefaultProperties(Map.of("spring.shell.interactive.enabled", args.length == 0));
		try {
			application.run(args);
		}
		catch (RuntimeException ex) {
			// One clear line for people, and a failing exit code for scripts
			String reason = NestedExceptionUtils.getMostSpecificCause(ex).getMessage();
			System.err.println((reason != null) ? reason : "Unknown command. To see them all, run: help");
			System.exit(1);
		}
	}

}
