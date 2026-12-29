package com.terrawatch.live;

import com.terrawatch.security.CurrentUser;

import org.springframework.stereotype.Component;

/** The simple rules, which need no question to another service. */
@Component
class CompanyTopics implements LiveTopicRule {

	@Override
	public boolean allows(String topic, LiveUser user) {
		// Earthquakes are public. News about alerts is for everyone in the company
		return topic.equals("/topic/earthquakes") || (user != null && topic.equals(alertsOf(user.user())));
	}

	private static String alertsOf(CurrentUser user) {
		return "/topic/companies/" + user.companyId() + "/alerts";
	}

}
