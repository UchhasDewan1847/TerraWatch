package com.terrawatch.live;

import java.net.URI;

import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param origin the website that may open live connections. Browsers do not protect
 * WebSockets from other websites, so the server has to check this
 */
@Validated
@ConfigurationProperties("terrawatch.live")
record LiveProperties(@NotNull URI origin) {
}
