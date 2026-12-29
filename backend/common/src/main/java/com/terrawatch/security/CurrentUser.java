package com.terrawatch.security;

/**
 * The signed-in user. Add it as a controller method parameter to receive it. Always use
 * {@link #companyId()} from here, never a company id sent by the client.
 */
public record CurrentUser(long id, long companyId, Role role) {
}
