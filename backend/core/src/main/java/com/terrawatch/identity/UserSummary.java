package com.terrawatch.identity;

import com.terrawatch.security.Role;

public record UserSummary(long id, String fullName, String email, Role role) {
}
