package com.terrawatch.web;

import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Switches on what every service needs. The services find this class by themselves,
 * because their application class is in the package above.
 */
@Configuration
@ConfigurationPropertiesScan("com.terrawatch")
@EnableScheduling
@EnableAsync
class CommonConfig {

}
