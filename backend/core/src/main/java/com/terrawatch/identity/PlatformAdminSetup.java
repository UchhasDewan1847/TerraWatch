package com.terrawatch.identity;

import java.time.Clock;

import com.terrawatch.security.Role;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Creates the first platform admin from the settings. The account has its own, empty
 * company, so the rule "you only see your own company" also protects customers from it.
 */
@Component
class PlatformAdminSetup implements ApplicationRunner {

	private final AuthProperties.PlatformAdmin settings;

	private final AppUserRepository users;

	private final CompanyRepository companies;

	private final UserService service;

	private final Clock clock;

	PlatformAdminSetup(AuthProperties properties, AppUserRepository users, CompanyRepository companies,
			UserService service, Clock clock) {
		this.settings = properties.platformAdmin();
		this.users = users;
		this.companies = companies;
		this.service = service;
		this.clock = clock;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (!StringUtils.hasText(this.settings.email()) || !StringUtils.hasText(this.settings.password())
				|| this.users.existsByEmail(Emails.normalize(this.settings.email()))) {
			return;
		}
		if (!new ValidPassword.Validator().isValid(this.settings.password(), null)) {
			throw new IllegalStateException("The platform admin password must have 10 characters to 72 bytes");
		}
		Company company = this.companies.save(new Company("TerraWatch operations", "BD", this.clock.instant()));
		this.service.create(company, this.settings.email(), "Platform admin", this.settings.password(),
				Role.PLATFORM_ADMIN);
	}

}
