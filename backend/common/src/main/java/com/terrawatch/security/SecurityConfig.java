package com.terrawatch.security;

import java.util.List;

import jakarta.servlet.DispatcherType;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * The same rules for every service. Each one checks tokens itself instead of trusting the
 * gateway, so a mistake in one place does not open all the others.
 */
@Configuration
@EnableMethodSecurity
class SecurityConfig implements WebMvcConfigurer {

	private final ServiceSecurityProperties properties;

	SecurityConfig(ServiceSecurityProperties properties) {
		this.properties = properties;
	}

	@Bean
	SecurityFilterChain api(HttpSecurity http) throws Exception {
		return http
			// Safe to disable: requests are authorised by a header that other websites
			// cannot send, and the refresh cookie is SameSite=Strict
			.csrf((csrf) -> csrf.disable())
			.sessionManagement((session) -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests((requests) -> {
				requests.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
				// Only reachable inside the network: the gateway has no route to them
				requests.requestMatchers(HttpMethod.GET, "/actuator/health/**", "/actuator/prometheus").permitAll();
				for (String path : this.properties.publicPaths()) {
					String[] parts = path.split(" ");
					requests.requestMatchers(HttpMethod.valueOf(parts[0]), parts[1]).permitAll();
				}
				requests.requestMatchers("/internal/system/**").hasRole(InternalKeyFilter.ROLE);
				requests.requestMatchers("/api/v1/admin/**").hasRole(Role.PLATFORM_ADMIN.name());
				requests.anyRequest().authenticated();
			})
			.addFilterBefore(new InternalKeyFilter(this.properties.internalKey()),
					BearerTokenAuthenticationFilter.class)
			.addFilterBefore(new KeysUnavailableFilter(), InternalKeyFilter.class)
			.oauth2ResourceServer(
					(server) -> server.jwt((jwt) -> jwt.jwtAuthenticationConverter(roleFromTokenConverter())))
			.build();
	}

	private static JwtAuthenticationConverter roleFromTokenConverter() {
		JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
		authorities.setAuthoritiesClaimName(TokenClaims.ROLE);
		authorities.setAuthorityPrefix("ROLE_");
		JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(authorities);
		return converter;
	}

	@Override
	public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
		resolvers.add(new CurrentUserArgumentResolver());
	}

}
