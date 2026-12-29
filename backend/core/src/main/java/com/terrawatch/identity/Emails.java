package com.terrawatch.identity;

import java.util.Locale;

final class Emails {

	private Emails() {
	}

	static String normalize(String email) {
		return email.strip().toLowerCase(Locale.ROOT);
	}

}
