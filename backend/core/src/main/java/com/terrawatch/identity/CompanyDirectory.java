package com.terrawatch.identity;

import org.springframework.stereotype.Service;

/** What other modules may ask about companies. */
@Service
public class CompanyDirectory {

	private final CompanyRepository companies;

	CompanyDirectory(CompanyRepository companies) {
		this.companies = companies;
	}

	public boolean exists(long id) {
		return this.companies.existsById(id);
	}

}
