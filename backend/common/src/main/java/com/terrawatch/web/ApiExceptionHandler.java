package com.terrawatch.web;

import java.util.List;

import com.terrawatch.limits.TooManyRequestsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Adds the reasons to validation errors, using the standard Problem Details format. */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<String> errors = ex.getBindingResult().getAllErrors().stream().map(ApiExceptionHandler::describe).toList();
		return withErrors(ex, ex.getBody(), errors, headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<String> errors = ex.getParameterValidationResults()
			.stream()
			.flatMap((result) -> result.getResolvableErrors()
				.stream()
				.map((error) -> (error instanceof FieldError field) ? describe(field)
						: result.getMethodParameter().getParameterName() + ": " + error.getDefaultMessage()))
			.toList();
		return withErrors(ex, ex.getBody(), errors, headers, status, request);
	}

	/** Two requests changed the same record, and this one lost. */
	@ExceptionHandler
	ProblemDetail handleConflict(OptimisticLockingFailureException ex) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "This was just changed by someone else. Try again.");
	}

	@ExceptionHandler
	ResponseEntity<ProblemDetail> handleTooManyRequests(TooManyRequestsException ex) {
		return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
			.header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfter().toSeconds()))
			.body(ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage()));
	}

	/** A database is down. The caller can do nothing wrong or right about it. */
	@ExceptionHandler
	ProblemDetail handleUnavailable(DataAccessResourceFailureException ex) {
		log.error("A data store cannot be reached", ex);
		return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
				"This part of TerraWatch is not available right now. Please try again soon.");
	}

	private ResponseEntity<Object> withErrors(Exception ex, ProblemDetail body, List<String> errors,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		body.setProperty("errors", errors);
		return handleExceptionInternal(ex, body, headers, status, request);
	}

	private static String describe(DefaultMessageSourceResolvable error) {
		if (error instanceof FieldError field) {
			// Do not leak Java class names when a value cannot be converted
			String reason = field.isBindingFailure() ? "has an invalid value" : field.getDefaultMessage();
			return field.getField() + ": " + reason;
		}
		return error.getDefaultMessage();
	}

}
