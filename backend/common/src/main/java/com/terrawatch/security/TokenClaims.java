package com.terrawatch.security;

import org.springframework.security.oauth2.jwt.Jwt;

/** What our access tokens contain. The core service writes them and everyone reads them. */
public final class TokenClaims {

	public static final String ISSUER = "terrawatch";

	public static final String ROLE = "role";

	public static final String COMPANY = "company_id";

	private TokenClaims() {
	}

	static CurrentUser toCurrentUser(Jwt jwt) {
		Number companyId = jwt.getClaim(COMPANY);
		return new CurrentUser(Long.parseLong(jwt.getSubject()), companyId.longValue(),
				Role.valueOf(jwt.getClaimAsString(ROLE)));
	}

}
