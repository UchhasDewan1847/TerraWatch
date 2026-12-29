package com.terrawatch.live;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

/** Live connections: STOMP messages over a WebSocket at /ws. */
@Configuration
@EnableWebSocketMessageBroker
class LiveConfig implements WebSocketMessageBrokerConfigurer {

	private static final int MAX_MESSAGE_BYTES = 8 * 1024;

	private static final int MAX_WAITING_BYTES = 256 * 1024;

	private static final int MAX_SEND_MS = 10_000;

	private final LiveProperties properties;

	private final LiveSecurity security;

	private final LiveSessions sessions;

	LiveConfig(LiveProperties properties, LiveSecurity security, LiveSessions sessions) {
		this.properties = properties;
		this.security = security;
		this.sessions = sessions;
	}

	@Override
	public void registerStompEndpoints(StompEndpointRegistry registry) {
		registry.addEndpoint("/ws").setAllowedOrigins(this.properties.origin().toString());
	}

	@Override
	public void configureMessageBroker(MessageBrokerRegistry registry) {
		registry.enableSimpleBroker("/topic");
		registry.setApplicationDestinationPrefixes("/app");
		registry.setPreservePublishOrder(true); // chat messages must not overtake each other
	}

	@Override
	public void configureClientInboundChannel(ChannelRegistration registration) {
		registration.interceptors(this.security);
	}

	/** A slow or hostile browser is disconnected instead of filling up the memory. */
	@Override
	public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
		registration.setMessageSizeLimit(MAX_MESSAGE_BYTES)
			.setSendBufferSizeLimit(MAX_WAITING_BYTES)
			.setSendTimeLimit(MAX_SEND_MS)
			.addDecoratorFactory(this.sessions);
	}

}
