package com.terrawatch.identity;

import java.time.Duration;

import com.terrawatch.limits.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(AuthController.PATH)
class AuthController {

	static final String PATH = "/api/v1/auth";

	static final String REFRESH_COOKIE = "terrawatch_refresh";

	private static final Duration ATTEMPT_WINDOW = Duration.ofMinutes(15);

	private final AuthService service;

	private final AuthProperties properties;

	private final RateLimiter limiter;

	AuthController(AuthService service, AuthProperties properties, RateLimiter limiter) {
		this.service = service;
		this.properties = properties;
		this.limiter = limiter;
	}

	@PostMapping("/register")
	ResponseEntity<SessionResponse> register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
		limitAddress(http);
		return respond(HttpStatus.CREATED, this.service.register(request.companyName(), request.country(),
				request.fullName(), request.email(), request.password()));
	}

	@PostMapping("/login")
	ResponseEntity<SessionResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
		limitAddress(http);
		// Includes the address, so a stranger cannot lock someone out of their account.
		// Counted before the password is checked, so parallel guesses do not slip through
		String account = "login:" + Emails.normalize(request.email()) + ":" + http.getRemoteAddr();
		this.limiter.acquire(account, this.properties.maxAttemptsPerAccount(), ATTEMPT_WINDOW);
		AuthService.Session session = this.service.login(request.email(), request.password());
		this.limiter.reset(account);
		return respond(HttpStatus.OK, session);
	}

	private void limitAddress(HttpServletRequest http) {
		this.limiter.acquire("address:" + http.getRemoteAddr(), this.properties.maxAttemptsPerAddress(),
				ATTEMPT_WINDOW);
	}

	/** Swaps the refresh cookie for a new session. The old cookie stops working. */
	@PostMapping("/refresh")
	ResponseEntity<SessionResponse> refresh(
			@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
		if (refreshToken == null) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
		}
		return this.service.refresh(refreshToken)
			.map((session) -> respond(HttpStatus.OK, session))
			.orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED)
				.header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO))
				.build());
	}

	@PostMapping("/logout")
	ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
		if (refreshToken != null) {
			this.service.logout(refreshToken);
		}
		return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build();
	}

	private ResponseEntity<SessionResponse> respond(HttpStatus status, AuthService.Session session) {
		return ResponseEntity.status(status)
			.header(HttpHeaders.SET_COOKIE, cookie(session.refreshToken(), this.properties.refreshTokenTtl()))
			.header(HttpHeaders.CACHE_CONTROL, "no-store")
			.body(new SessionResponse(session.accessToken(), session.user(), session.companyId(), session.companyName()));
	}

	/** HttpOnly keeps the cookie out of reach of JavaScript. */
	private String cookie(String value, Duration maxAge) {
		return ResponseCookie.from(REFRESH_COOKIE, value)
			.httpOnly(true)
			.secure(this.properties.secureCookie())
			.sameSite("Strict")
			.path(PATH)
			.maxAge(maxAge)
			.build()
			.toString();
	}

	record RegisterRequest(@NotBlank @Size(max = 100) String companyName,
			@NotBlank @Pattern(regexp = "[A-Z]{2}", message = "must be a two-letter country code") String country,
			@NotBlank @Size(max = 100) String fullName, @NotBlank @Email @Size(max = 254) String email,
			@ValidPassword String password) {
	}

	record LoginRequest(@NotBlank String email, @NotBlank @Size(max = 200) String password) {
	}

	record SessionResponse(String accessToken, UserSummary user, long companyId, String companyName) {
	}

}
