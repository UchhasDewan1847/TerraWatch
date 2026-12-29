package com.terrawatch.audit;

import java.time.Clock;

import com.terrawatch.messages.AuditEntry;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;

import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Writes the audit log, so services do not have to. Runs only when the method succeeds.
 * Stores ids and never method arguments, because those can contain passwords.
 */
@Aspect
@Component
class AuditAspect {

	private final SpelExpressionParser parser = new SpelExpressionParser();

	private final DefaultParameterNameDiscoverer parameterNames = new DefaultParameterNameDiscoverer();

	private final AuditLog log;

	private final Clock clock;

	AuditAspect(AuditLog log, Clock clock) {
		this.log = log;
		this.clock = clock;
	}

	@AfterReturning(pointcut = "@annotation(audited)", returning = "result")
	void record(JoinPoint call, Audited audited, Object result) {
		var method = ((MethodSignature) call.getSignature()).getMethod();
		var context = new MethodBasedEvaluationContext(call.getTarget(), method, call.getArgs(), this.parameterNames);
		context.setVariable("result", result);
		Long targetId = this.parser.parseExpression(audited.target()).getValue(context, Long.class);
		this.log.add(new AuditEntry(currentUserId(), audited.action(), targetId, this.clock.instant()));
	}

	private static Long currentUserId() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		return (authentication instanceof JwtAuthenticationToken token) ? Long.valueOf(token.getToken().getSubject())
				: null;
	}

}
