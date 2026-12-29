package com.terrawatch.chat;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.terrawatch.coreclient.CoreClient;
import com.terrawatch.live.LiveTopicRule;
import com.terrawatch.live.LiveUser;

import org.springframework.stereotype.Component;

/** Whoever may see an alert may follow its chat. Core knows who that is. */
@Component
class ChatTopic implements LiveTopicRule {

	private static final Pattern NAME = Pattern.compile("/topic/alerts/(\\d{1,18})/chat");

	private final CoreClient core;

	ChatTopic(CoreClient core) {
		this.core = core;
	}

	static String of(long alertId) {
		return "/topic/alerts/" + alertId + "/chat";
	}

	@Override
	public boolean allows(String topic, LiveUser user) {
		Matcher name = NAME.matcher(topic);
		return user != null && name.matches()
				&& this.core.findAlert(user.token(), Long.parseLong(name.group(1))).isPresent();
	}

}
