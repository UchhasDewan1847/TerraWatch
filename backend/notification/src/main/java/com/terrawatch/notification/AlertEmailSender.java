package com.terrawatch.notification;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.terrawatch.messages.AlertNotification;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class AlertEmailSender {

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("EEEE d MMMM, HH:mm", Locale.ENGLISH);

	private final MailSender mail;

	private final NotificationProperties properties;

	private final JdbcClient jdbc;

	private final Clock clock;

	private final Counter sent;

	AlertEmailSender(MailSender mail, NotificationProperties properties, JdbcClient jdbc, Clock clock,
			MeterRegistry metrics) {
		this.mail = mail;
		this.properties = properties;
		this.jdbc = jdbc;
		this.clock = clock;
		this.sent = metrics.counter("terrawatch.emails.sent");
	}

	/**
	 * Sends the email unless this message was handled before. If sending fails, the
	 * transaction rolls back and the message can be tried again.
	 */
	@Transactional
	public void send(AlertNotification alert, String messageId) {
		int added = this.jdbc
			.sql("insert into sent_notification (message_id, sent_at) values (?, ?) on conflict do nothing")
			.params(messageId, this.clock.instant().atOffset(ZoneOffset.UTC))
			.update();
		if (added == 1) {
			this.mail.send(compose(alert));
			this.sent.increment();
		}
	}

	private SimpleMailMessage compose(AlertNotification alert) {
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(this.properties.from());
		message.setTo(alert.recipientEmail());
		// Line breaks in a subject could be used to add fake email headers
		message.setSubject("%sHeat alert for %s: %s".formatted(alert.escalated() ? "Escalated: " : "",
				alert.siteName().replaceAll("\\p{Cntrl}", " "), alert.level().label().toLowerCase(Locale.ROOT)));
		message.setText("""
				Hello %s,

				%sDangerous heat is expected at %s.

				Level: %s, feels like up to %.0f °C in the shade
				From:  %s
				Until: %s
				Times are local to the site (%s).

				What to do:
				- Move heavy work outside these hours
				- Provide water, shade and regular breaks
				- Watch each other for dizziness, confusion or fainting, and call for help at once

				Please confirm that you have seen this:
				%s/alerts

				TerraWatch estimates risk from weather forecasts. It is not an official warning service.
				""".formatted(alert.recipientName(),
				alert.escalated() ? "Nobody has confirmed this alert yet, so it has been passed to you. " : "",
				alert.siteName(), alert.level().label(), alert.peakHeatIndexC(),
				local(alert.startsAt(), alert.timezone()), local(alert.endsAt(), alert.timezone()), alert.timezone(),
				this.properties.webUrl()));
		return message;
	}

	private static String local(Instant time, String timezone) {
		return TIME.format(time.atZone(ZoneId.of(timezone)));
	}

}
