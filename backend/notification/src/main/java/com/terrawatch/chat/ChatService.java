package com.terrawatch.chat;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

import com.terrawatch.coreapi.AlertView;
import com.terrawatch.coreclient.CoreClient;
import com.terrawatch.coreclient.CoreUnavailableException;
import com.terrawatch.limits.RateLimiter;
import com.terrawatch.live.LiveUser;
import com.terrawatch.messages.LiveUpdates;
import com.terrawatch.security.CurrentUser;
import com.terrawatch.security.UserToken;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class ChatService {

	private static final Logger log = LoggerFactory.getLogger(ChatService.class);

	private static final int PAGE_SIZE = 50;

	private static final int MESSAGES_PER_MINUTE = 30;

	private final ChatRepository messages;

	private final CoreClient core;

	private final LiveUpdates live;

	private final RateLimiter limiter;

	private final Clock clock;

	ChatService(ChatRepository messages, CoreClient core, LiveUpdates live,
			RateLimiter limiter, Clock clock) {
		this.messages = messages;
		this.core = core;
		this.live = live;
		this.limiter = limiter;
		this.clock = clock;
	}

	List<ChatResponse> find(UserToken token, long alertId, ObjectId before) {
		requireVisible(token, alertId);
		return this.messages.findBefore(alertId, before, PAGE_SIZE).stream().map(ChatResponse::from).toList();
	}

	ChatResponse post(CurrentUser user, UserToken token, long alertId, String clientId, String text) {
		AlertView alert = requireVisible(token, alertId);
		if (!alert.active()) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "This alert has closed, and so has its chat");
		}
		this.limiter.acquire("chat:" + user.id(), MESSAGES_PER_MINUTE, Duration.ofMinutes(1));
		ChatRepository.Saved saved = this.messages.save(new ChatMessage(null, alertId, user.id(), clientId,
				alert.userName(), text.strip(), this.clock.instant()));
		ChatResponse response = ChatResponse.from(saved.message());
		if (saved.added()) {
			this.live.send(ChatTopic.of(alertId), new Update(response, null));
		}
		return response;
	}

	/** Not stored: it only matters at this moment. For the same reason, failing is no problem. */
	void typing(LiveUser user, long alertId) {
		try {
			this.core.findAlert(user.token(), alertId)
				.filter(AlertView::active)
				.ifPresent((alert) -> this.live.send(ChatTopic.of(alertId),
						new Update(null, new Typing(user.user().id(), alert.userName()))));
		}
		catch (CoreUnavailableException ex) {
			log.debug("Core cannot be asked who is typing", ex);
		}
	}

	/** Core decides who may see an alert. If core cannot answer, nobody gets in. */
	private AlertView requireVisible(UserToken token, long alertId) {
		return this.core.findAlert(token, alertId)
			.orElseThrow(
					() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Alert " + alertId + " not found"));
	}

	/** What browsers receive: either a new message, or who is typing. */
	record Update(ChatResponse message, Typing typing) {
	}

	record Typing(long userId, String userName) {
	}

}
