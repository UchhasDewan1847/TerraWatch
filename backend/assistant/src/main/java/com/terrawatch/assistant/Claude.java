package com.terrawatch.assistant;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import com.terrawatch.limits.RateLimiter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.anthropic.Citation;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * The only class that talks to Claude. An answer is never guaranteed: there may be no
 * key, no budget or no connection. So it returns nothing instead of failing, and every
 * caller must have something else to show.
 */
@Component
class Claude {

	private static final Logger log = LoggerFactory.getLogger(Claude.class);

	private final AnthropicChatModel model;

	private final RateLimiter limiter;

	private final AssistantProperties properties;

	private final boolean enabled;

	private final MeterRegistry metrics;

	Claude(AnthropicChatModel model, RateLimiter limiter, AssistantProperties properties, MeterRegistry metrics,
			@Value("${spring.ai.anthropic.api-key}") String apiKey) {
		this.model = model;
		this.limiter = limiter;
		this.properties = properties;
		this.metrics = metrics;
		this.enabled = StringUtils.hasText(apiKey);
	}

	boolean isEnabled() {
		return this.enabled;
	}

	/**
	 * @param rules what we want. Text from users must never be part of this
	 * @param input what the rules apply to
	 */
	Optional<Reply> ask(String rules, String input, Consumer<AnthropicChatOptions.Builder> settings) {
		if (!this.enabled
				|| !this.limiter.isWithinBudget("claude", this.properties.dailyLimit(), Duration.ofDays(1))) {
			return Optional.empty();
		}
		AnthropicChatOptions.Builder options = this.model.getOptions().mutate();
		settings.accept(options);
		try {
			return read(this.model
				.call(new Prompt(List.of(new SystemMessage(rules), new UserMessage(input)), options.build())));
		}
		catch (RuntimeException ex) {
			log.warn("Claude did not answer: {}", ex.toString());
			return Optional.empty();
		}
	}

	private Optional<Reply> read(ChatResponse response) {
		Usage usage = response.getMetadata().getUsage();
		log.info("Claude used {} input and {} output tokens", usage.getPromptTokens(), usage.getCompletionTokens());
		this.metrics.counter("terrawatch.claude.tokens", "direction", "input").increment(usage.getPromptTokens());
		this.metrics.counter("terrawatch.claude.tokens", "direction", "output").increment(usage.getCompletionTokens());
		Generation result = response.getResult();
		// Anything else means cut off, refused or broken, so the text cannot be trusted
		if (result == null || !"end_turn".equals(result.getMetadata().getFinishReason())
				|| !StringUtils.hasText(result.getOutput().getText())) {
			log.warn("Claude stopped early: {}",
					(result != null) ? result.getMetadata().getFinishReason() : "no result");
			return Optional.empty();
		}
		List<Citation> citations = response.getMetadata().getOrDefault("citations", List.of());
		return Optional.of(new Reply(result.getOutput().getText().strip(), citations, response.getMetadata().getModel()));
	}

	/**
	 * @param citations the places in the given documents that support the text
	 */
	record Reply(String text, List<Citation> citations, String model) {
	}

}
