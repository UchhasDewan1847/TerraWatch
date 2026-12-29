package com.terrawatch.assistant;

import jakarta.validation.constraints.Positive;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param dailyLimit requests to Claude in a day, for everyone together. This is what
 * keeps the bill small, whatever happens
 */
@Validated
@ConfigurationProperties("terrawatch.assistant")
record AssistantProperties(@Positive int dailyLimit, @Positive int questionsPerCompany,
		@Positive int questionsPerUser) {
}
