package com.terrawatch.security;

public enum Role {

	SUPERVISOR, SAFETY_MANAGER, COMPANY_ADMIN,

	/** Runs the platform itself. Cannot see any company's data. */
	PLATFORM_ADMIN

}
