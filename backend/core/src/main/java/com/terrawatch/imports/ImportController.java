package com.terrawatch.imports;

import java.io.IOException;
import java.util.List;

import com.terrawatch.security.CurrentUser;
import jakarta.validation.ValidationException;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/imports")
@PreAuthorize("hasAnyRole('SAFETY_MANAGER', 'COMPANY_ADMIN')")
class ImportController {

	private final Imports imports;

	ImportController(Imports imports) {
		this.imports = imports;
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.ACCEPTED)
	ImportResponse start(CurrentUser user, @RequestParam ImportType type, @RequestParam MultipartFile file)
			throws IOException {
		String name = StringUtils.hasText(file.getOriginalFilename()) ? file.getOriginalFilename() : "upload.csv";
		try {
			return this.imports.find(user,
					this.imports.start(user.companyId(), user.id(), type, name, file.getBytes()));
		}
		catch (ValidationException ex) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
		}
	}

	@GetMapping
	List<ImportResponse> latest(CurrentUser user) {
		return this.imports.findLatest(user);
	}

	@GetMapping("/{id}/errors")
	List<ImportRepository.RowError> errors(CurrentUser user, @PathVariable long id) {
		return this.imports.findErrors(user, id);
	}

	@PostMapping("/{id}/retry")
	@ResponseStatus(HttpStatus.ACCEPTED)
	void retry(CurrentUser user, @PathVariable long id) {
		this.imports.retry(user, id);
	}

}
