package com.terrawatch.sites;

import java.util.List;

import com.terrawatch.identity.UserDirectory;
import com.terrawatch.messages.HeatLevel;
import com.terrawatch.security.CurrentUser;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Demo sites for local development. Runs after the demo users are created. */
@Component
@Profile("local")
@Order(2)
class DemoSites implements ApplicationRunner {

	private final SiteRepository sites;

	private final SiteService service;

	private final UserDirectory users;

	DemoSites(SiteRepository sites, SiteService service, UserDirectory users) {
		this.sites = sites;
		this.service = service;
		this.users = users;
	}

	@Override
	public void run(ApplicationArguments args) {
		CurrentUser admin = this.users.findByEmail("admin@demo.test").orElseThrow();
		if (this.sites.existsByCompanyId(admin.companyId())) {
			return;
		}
		long manager = this.users.findByEmail("manager@demo.test").orElseThrow().id();
		long supervisor = this.users.findByEmail("supervisor@demo.test").orElseThrow().id();
		this.service.create(admin,
				new SiteRequest("Gazipur Factory", 24.0, 90.42, "Asia/Dhaka", HeatLevel.DANGER,
						List.of(supervisor, manager)));
		this.service.create(admin,
				new SiteRequest("Chattogram Warehouse", 22.33, 91.8, "Asia/Dhaka", HeatLevel.DANGER, List.of(manager)));
		this.service.create(admin,
				new SiteRequest("Seville Construction Site", 37.39, -5.98, "Europe/Madrid",
						HeatLevel.EXTREME_CAUTION, List.of(manager)));
	}

}
