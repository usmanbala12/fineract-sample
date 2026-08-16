package com.example.fineract.security;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.util.Collection;

/**
 * The API is an OAuth2 resource server: callers present a JWT bearer token and
 * their roles decide what they may do.
 *
 * <p>The default is refusal. {@code anyRequest().denyAll()} means a new endpoint
 * is unreachable until someone deliberately grants access to it, rather than
 * being world-writable until someone notices.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /** Claim carrying the caller's roles. */
    public static final String ROLES_CLAIM = "roles";

    /** Spring's convention: {@code hasRole("X")} matches authority {@code ROLE_X}. */
    private static final String ROLE_PREFIX = "ROLE_";

    @Bean
    @Order(2)
    SecurityFilterChain apiSecurity(HttpSecurity http) throws Exception {
        http
                // No cookies and no sessions, so there is no CSRF vector to protect:
                // a bearer token is never attached by the browser automatically.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Let the container render errors; the rules below decide
                        // access, and re-checking them on the ERROR dispatch would
                        // replace a real 4xx with a misleading 403.
                        .dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.ASYNC).permitAll()

                        // Liveness/readiness for orchestrators. Deliberately only
                        // health — the other actuator endpoints stay closed.
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()

                        // Metrics are not public. In production these belong on a
                        // separate management port reachable only from inside the
                        // cluster; a role keeps them closed until that exists.
                        .requestMatchers("/actuator/prometheus", "/actuator/metrics/**")
                        .hasRole(Roles.MONITORING)

                        .requestMatchers(HttpMethod.POST, "/api/onboarding/run", "/api/clients")
                        .hasRole(Roles.ONBOARDING_WRITE)

                        .requestMatchers(HttpMethod.GET, "/api/onboarding/**")
                        .hasAnyRole(Roles.ONBOARDING_READ, Roles.ONBOARDING_WRITE)

                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth2 ->
                        oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())));

        return http.build();
    }

    private static JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(rolesClaimAuthorities());
        return converter;
    }

    /**
     * Maps the token's {@code roles} claim onto Spring's {@code ROLE_} authorities,
     * so {@code hasRole(ONBOARDING_WRITE)} matches a token claiming
     * {@code "roles": ["ONBOARDING_WRITE"]}.
     *
     * <p>Exposed so tests can authorise a request through the same mapping
     * production uses, rather than asserting against a hand-built stand-in.
     */
    public static Converter<Jwt, Collection<GrantedAuthority>> rolesClaimAuthorities() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName(ROLES_CLAIM);
        authorities.setAuthorityPrefix(ROLE_PREFIX);
        return authorities;
    }
}
