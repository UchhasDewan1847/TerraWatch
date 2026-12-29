package com.terrawatch.assistant;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Map;

import com.anthropic.models.messages.OutputConfig;
import com.terrawatch.messages.AlertFacts;
import com.terrawatch.messages.Events;
import com.terrawatch.messages.LiveUpdates;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.converter.BeanOutputConverter;

import org.springframework.amqp.rabbit.annotation.Exchange;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.QueueBinding;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Messages for the team, in English and Bangla. The fixed text is there at once. If
 * Claude writes a better one that passes the check, it takes over.
 */
@Service
class AlertMessages {

	private static final Logger log = LoggerFactory.getLogger(AlertMessages.class);

	private static final String RULES = """
			You write a short message that a supervisor reads out to workers before dangerous heat. \
			Write it twice: in simple English, and in simple spoken Bangla as used in Bangladesh.

			- Use short sentences and everyday words. Many listeners cannot read well.
			- First say when the heat comes, then how hot it feels. Copy the start, the end and the \
			temperature exactly as given for that language, always with the day and in the 24-hour form.
			- Then say what to do, fitting to the time of day, the length and the danger: stop heavy work, \
			drink, rest, watch each other, and get help at once if someone is confused or faints.
			- Use no other numbers, except that people should drink every 20 minutes.
			- At most 90 words in each language. No greeting, no title, no names, no links.""";

	private final Claude claude;

	private final LiveUpdates live;

	private final JdbcClient jdbc;

	private final Clock clock;

	private final BeanOutputConverter<Texts> converter = new BeanOutputConverter<>(Texts.class);

	AlertMessages(Claude claude, LiveUpdates live, JdbcClient jdbc, Clock clock) {
		this.claude = claude;
		this.live = live;
		this.jdbc = jdbc;
		this.clock = clock;
	}

	/** Uses the text from Claude only while it says the same as the alert. */
	AlertMessage find(AlertFacts alert) {
		return this.jdbc.sql("""
				select english, bangla from alert_message
				where alert_id = ? and level = ? and feels_like_c = ? and starts_at = ? and ends_at = ?
				""")
			.params(alert.id(), alert.level().name(), alert.feelsLikeC(), alert.startsAt().atOffset(ZoneOffset.UTC),
					alert.endsAt().atOffset(ZoneOffset.UTC))
			.query((row, number) -> new AlertMessage(row.getString("english"), row.getString("bangla"), true))
			.optional()
			.orElseGet(() -> FixedMessage.of(alert));
	}

	/**
	 * Core does not wait for this and does not even know about it. After an outage, old
	 * alerts may arrive here, and a message for them would only cost money.
	 */
	@RabbitListener(bindings = @QueueBinding(value = @Queue(name = "assistant.alert-changed", durable = "true"),
			exchange = @Exchange(name = Events.EXCHANGE, type = "topic"), key = Events.ALERT_CHANGED))
	void onAlertChanged(AlertFacts alert) {
		if (this.claude.isEnabled() && alert.endsAt().isAfter(this.clock.instant())) {
			write(alert);
		}
	}

	private void write(AlertFacts alert) {
		// Neither the company nor the site is mentioned: Claude does not need to know them
		AlertWords english = AlertWords.english(alert);
		AlertWords bangla = AlertWords.bangla(alert);
		String facts = """
				Danger: %s

				For the English text
				From: %s
				Until: %s
				Feels like: %s °C, in the shade

				For the Bangla text
				From: %s
				Until: %s
				Feels like: %s °C, in the shade""".formatted(alert.level().label(), english.from(), english.until(),
				english.feelsLike(), bangla.from(), bangla.until(), bangla.feelsLike());
		this.claude.ask(RULES, facts, (options) -> options.effort(OutputConfig.Effort.LOW)
			.outputSchema(this.converter.getJsonSchema())).ifPresent((reply) -> saveIfGood(alert, reply));
	}

	private void saveIfGood(AlertFacts alert, Claude.Reply reply) {
		Texts texts = this.converter.convert(reply.text());
		AlertMessage message = new AlertMessage(texts.english(), texts.bangla(), true);
		String problem = MessageCheck.findProblem(message, alert);
		if (problem != null) {
			log.warn("Alert {} keeps its fixed text. In the one from Claude, {}", alert.id(), problem);
			return;
		}
		this.jdbc.sql("""
				insert into alert_message (alert_id, level, feels_like_c, starts_at, ends_at, english, bangla, model,
				                           created_at)
				values (?, ?, ?, ?, ?, ?, ?, ?, ?)
				on conflict (alert_id) do update
				set level = excluded.level, feels_like_c = excluded.feels_like_c, starts_at = excluded.starts_at,
				    ends_at = excluded.ends_at, english = excluded.english, bangla = excluded.bangla,
				    model = excluded.model, created_at = excluded.created_at
				""")
			.params(alert.id(), alert.level().name(), alert.feelsLikeC(), alert.startsAt().atOffset(ZoneOffset.UTC),
					alert.endsAt().atOffset(ZoneOffset.UTC), message.english(), message.bangla(), reply.model(),
					this.clock.instant().atOffset(ZoneOffset.UTC))
			.update();
		// Open pages load the alert again, and with it the new text
		this.live.send("/topic/companies/" + alert.companyId() + "/alerts", Map.of("changed", true));
	}

	/** Claude's API makes sure that the answer has exactly this form. */
	record Texts(String english, String bangla) {
	}

}
