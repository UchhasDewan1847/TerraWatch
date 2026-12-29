package com.terrawatch.alerts;

/**
 * The live topic that tells everyone in a company that an alert has changed. The
 * notification service decides who may listen.
 */
final class AlertTopic {

	private AlertTopic() {
	}

	static String of(long companyId) {
		return "/topic/companies/" + companyId + "/alerts";
	}

}
