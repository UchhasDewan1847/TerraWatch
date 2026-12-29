package com.terrawatch.identity;

import java.time.Clock;
import java.util.List;

import com.terrawatch.audit.Audited;
import com.terrawatch.security.Role;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class UserService {

	private final AppUserRepository users;

	private final CompanyRepository companies;

	private final PasswordEncoder passwordEncoder;

	private final Clock clock;

	UserService(AppUserRepository users, CompanyRepository companies, PasswordEncoder passwordEncoder, Clock clock) {
		this.users = users;
		this.companies = companies;
		this.passwordEncoder = passwordEncoder;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	List<UserSummary> findAll(long companyId) {
		return this.users.findAllByCompanyIdOrderByFullName(companyId).stream().map(AppUser::toSummary).toList();
	}

	@Transactional
	@Audited(action = "USER_CREATED", target = "#result.id()")
	UserSummary create(long companyId, String email, String fullName, String password, Role role) {
		return create(this.companies.getReferenceById(companyId), email, fullName, password, role).toSummary();
	}

	@Transactional
	AppUser create(Company company, String email, String fullName, String password, Role role) {
		if (this.users.existsByEmail(Emails.normalize(email))) {
			throw emailTaken();
		}
		try {
			return this.users.saveAndFlush(new AppUser(company, email, fullName, this.passwordEncoder.encode(password),
					role, this.clock.instant()));
		}
		catch (DataIntegrityViolationException ex) {
			// Someone else took the email between the check and the insert
			throw emailTaken();
		}
	}

	private static ResponseStatusException emailTaken() {
		return new ResponseStatusException(HttpStatus.CONFLICT, "This email is already in use");
	}

}
