package com.terrawatch.live;

import java.util.List;

import com.terrawatch.security.AccessTokens;
import com.terrawatch.security.UserToken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

/** Checks everything a browser sends over a live connection. */
@Component
class LiveSecurity implements ChannelInterceptor {

	private static final Logger log = LoggerFactory.getLogger(LiveSecurity.class);

	private static final String BEARER = "Bearer ";

	private final AccessTokens tokens;

	private final List<LiveTopicRule> rules;

	private final LiveSessions sessions;

	LiveSecurity(AccessTokens tokens, List<LiveTopicRule> rules, LiveSessions sessions) {
		this.tokens = tokens;
		this.rules = rules;
		this.sessions = sessions;
	}

	@Override
	public Message<?> preSend(Message<?> message, MessageChannel channel) {
		StompHeaderAccessor frame = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
		if (frame == null || frame.getCommand() == null) {
			return message; // a heartbeat
		}
		if (frame.getCommand() == StompCommand.CONNECT || frame.getCommand() == StompCommand.STOMP) {
			signIn(frame);
			return message;
		}
		LiveUser user = (frame.getUser() instanceof LiveUser live) ? live : null;
		String destination = String.valueOf(frame.getDestination());
		boolean allowed = switch (frame.getCommand()) {
			case SUBSCRIBE -> this.rules.stream().anyMatch((rule) -> rule.allows(destination, user));
			// Only to our own code. Sending straight to a topic would let anyone fake news
			case SEND -> user != null && destination.startsWith("/app/");
			default -> true;
		};
		if (!allowed) {
			log.warn("Refused {} to {} for user {}", frame.getCommand(), destination.replaceAll("\\p{Cntrl}", " "),
					(user != null) ? user.getName() : "none");
			return null; // stops the message without ending the whole connection
		}
		return message;
	}

	/** Visitors may connect without a token, because the earthquake map is public. */
	private void signIn(StompHeaderAccessor frame) {
		String header = frame.getFirstNativeHeader("Authorization");
		if (header == null) {
			return;
		}
		UserToken token = new UserToken(header.startsWith(BEARER) ? header.substring(BEARER.length()) : header);
		AccessTokens.Verified verified = this.tokens.verify(token.value())
			.orElseThrow(() -> new MessageDeliveryException("The access token is not valid"));
		frame.setUser(new LiveUser(verified.user(), token));
		this.sessions.closeAt(frame.getSessionId(), verified.expiresAt());
	}

}
