package com.terrawatch.security;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * A token can only be checked with the public key from core. If core is down and the key is
 * not known yet, that is our problem and not a wrong token: answering 401 would sign the
 * visitor out.
 */
class KeysUnavailableFilter extends OncePerRequestFilter {

	private static final Logger log = LoggerFactory.getLogger(KeysUnavailableFilter.class);

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		try {
			chain.doFilter(request, response);
		}
		catch (AuthenticationServiceException ex) {
			log.warn("Cannot check a token: {}", ex.getMessage());
			response.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
			response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
			response.getWriter().write("""
					{"title":"Service Unavailable","status":503,\
					"detail":"This part of TerraWatch is not available right now. Please try again soon."}""");
		}
	}

}
