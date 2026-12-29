package com.terrawatch.identity;

import java.util.List;

import com.terrawatch.security.CurrentUser;
import com.terrawatch.security.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
class UserController {

	private final UserService service;

	UserController(UserService service) {
		this.service = service;
	}

	@GetMapping
	@PreAuthorize("hasAnyRole('SAFETY_MANAGER', 'COMPANY_ADMIN')")
	List<UserSummary> list(CurrentUser user) {
		return this.service.findAll(user.companyId());
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasRole('COMPANY_ADMIN')")
	UserSummary create(CurrentUser user, @Valid @RequestBody CreateUserRequest request) {
		return this.service.create(user.companyId(), request.email(), request.fullName(), request.password(),
				request.role());
	}

	record CreateUserRequest(@NotBlank @Email @Size(max = 254) String email,
			@NotBlank @Size(max = 100) String fullName, @ValidPassword String password, @NotNull Role role) {

		/** Without this check, any company could give itself control of the platform. */
		@AssertTrue(message = "role must be one of the company roles")
		boolean isCompanyRole() {
			return this.role != Role.PLATFORM_ADMIN;
		}

	}

}
