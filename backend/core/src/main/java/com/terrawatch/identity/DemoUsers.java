package com.terrawatch.identity;

import com.terrawatch.security.Role;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Demo accounts for local development. Never runs on a server. */
@Component
@Profile("local")
@Order(1)
class DemoUsers implements ApplicationRunner {

	private static final String PASSWORD = "terrawatch-demo";

	private final AppUserRepository users;

	private final AuthService auth;

	private final UserService userService;

	DemoUsers(AppUserRepository users, AuthService auth, UserService userService) {
		this.users = users;
		this.auth = auth;
		this.userService = userService;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (this.users.existsByEmail("admin@demo.test")) {
			return;
		}
		this.auth.register("Padma Textiles (demo)", "BD", "Demo Admin", "admin@demo.test", PASSWORD);
		Company company = this.users.findByEmail("admin@demo.test").orElseThrow().getCompany();
		this.userService.create(company, "manager@demo.test", "Demo Manager", PASSWORD, Role.SAFETY_MANAGER);
		this.userService.create(company, "supervisor@demo.test", "Demo Supervisor", PASSWORD, Role.SUPERVISOR);
	}

}
