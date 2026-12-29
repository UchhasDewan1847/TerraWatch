package com.terrawatch.security;

/**
 * The access token of the signed-in user. Pass it on when another service must decide
 * what this user may see.
 */
public record UserToken(String value) {

	/** Tokens must not end up in log files. */
	@Override
	public String toString() {
		return "UserToken[hidden]";
	}

}
