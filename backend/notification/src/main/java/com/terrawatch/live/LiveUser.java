package com.terrawatch.live;

import java.security.Principal;

import com.terrawatch.security.CurrentUser;
import com.terrawatch.security.UserToken;

/**
 * The signed-in user of a live connection.
 * @param token to ask core what this user may see
 */
public record LiveUser(CurrentUser user, UserToken token) implements Principal {

	@Override
	public String getName() {
		return String.valueOf(this.user.id());
	}

}
