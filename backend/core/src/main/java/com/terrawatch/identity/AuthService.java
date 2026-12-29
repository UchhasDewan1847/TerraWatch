package com.terrawatch.identity;

import java.time.Clock;
import java.util.Optional;

import com.terrawatch.security.Role;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class AuthService {

	private final CompanyRepository companies;

	private final AppUserRepository users;

	private final UserService userService;

	private final TokenService tokens;

	private final PasswordEncoder passwordEncoder;

	private final Clock clock;

	private final String unknownUserHash;

	AuthService(CompanyRepository companies, AppUserRepository users, UserService userService, TokenService tokens,
			PasswordEncoder passwordEncoder, Clock clock) {
		this.companies = companies;
		this.users = users;
		this.userService = userService;
		this.tokens = tokens;
		this.passwordEncoder = passwordEncoder;
		this.clock = clock;
		this.unknownUserHash = passwordEncoder.encode("not a real password");
	}

	/** Creates a company together with its first administrator. */
	@Transactional
	Session register(String companyName, String country, String fullName, String email, String password) {
		Company company = this.companies.save(new Company(companyName.strip(), country, this.clock.instant()));
		return startSession(this.userService.create(company, email, fullName, password, Role.COMPANY_ADMIN));
	}

	@Transactional
	Session login(String email, String password) {
		Optional<AppUser> user = this.users.findByEmail(Emails.normalize(email));
		// Always check a hash, so response time does not reveal which emails exist
		String hash = user.map(AppUser::getPasswordHash).orElse(this.unknownUserHash);
		boolean matches = this.passwordEncoder.matches(password, hash);
		return user.filter((found) -> matches)
			.map(this::startSession)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong email or password"));
	}

	@Transactional
	Optional<Session> refresh(String refreshToken) {
		return this.tokens.consumeRefreshToken(refreshToken).map(this::startSession);
	}

	@Transactional
	void logout(String refreshToken) {
		this.tokens.consumeRefreshToken(refreshToken);
	}

	private Session startSession(AppUser user) {
		return new Session(this.tokens.createAccessToken(user), this.tokens.createRefreshToken(user), user.toSummary(),
				user.getCompany().getId(), user.getCompany().getName());
	}

	record Session(String accessToken, String refreshToken, UserSummary user, long companyId, String companyName) {
	}

}
