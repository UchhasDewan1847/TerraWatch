package com.terrawatch.identity;

import java.time.Instant;

import com.terrawatch.security.Role;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

@Entity
class AppUser {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	private Company company;

	private String email;

	private String fullName;

	private String passwordHash;

	@Enumerated(EnumType.STRING)
	private Role role;

	private Instant createdAt;

	protected AppUser() {
		// required by JPA
	}

	AppUser(Company company, String email, String fullName, String passwordHash, Role role, Instant createdAt) {
		this.company = company;
		this.email = Emails.normalize(email);
		this.fullName = fullName.strip();
		this.passwordHash = passwordHash;
		this.role = role;
		this.createdAt = createdAt;
	}

	UserSummary toSummary() {
		return new UserSummary(this.id, this.fullName, this.email, this.role);
	}

	Long getId() {
		return this.id;
	}

	Company getCompany() {
		return this.company;
	}

	String getPasswordHash() {
		return this.passwordHash;
	}

	Role getRole() {
		return this.role;
	}

}
