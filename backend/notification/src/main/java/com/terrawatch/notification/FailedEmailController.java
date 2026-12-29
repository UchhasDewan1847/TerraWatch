package com.terrawatch.notification;

import java.time.Clock;
import java.util.List;

import com.terrawatch.messages.AuditEntry;
import com.terrawatch.messages.EventSender;
import com.terrawatch.messages.Events;
import com.terrawatch.security.CurrentUser;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** For platform admins only. Shows numbers, never what the emails say. */
@RestController
@RequestMapping("/api/v1/admin/failed-emails")
class FailedEmailController {

	private final FailedEmails emails;

	private final EventSender events;

	private final Clock clock;

	FailedEmailController(FailedEmails emails, EventSender events, Clock clock) {
		this.emails = emails;
		this.events = events;
		this.clock = clock;
	}

	@GetMapping
	Waiting waiting() {
		return new Waiting(this.emails.count());
	}

	@PostMapping("/replay")
	FailedEmails.Replay replay(CurrentUser user) {
		FailedEmails.Replay result = this.emails.replay();
		this.events.send(Events.AUDIT,
				List.of(new AuditEntry(user.id(), "EMAILS_REPLAYED", null, this.clock.instant())));
		return result;
	}

	record Waiting(long waiting) {
	}

}
