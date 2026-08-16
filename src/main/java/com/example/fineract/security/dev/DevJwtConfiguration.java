package com.example.fineract.security.dev;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;

import java.security.interfaces.RSAPublicKey;

/**
 * A throwaway token issuer so the demo is runnable without standing up an
 * identity provider.
 *
 * <p><b>Active only under the {@code dev} profile.</b> Any real deployment
 * leaves this out and points
 * {@code spring.security.oauth2.resourceserver.jwt.issuer-uri} at a real IdP;
 * Boot then builds the {@link JwtDecoder} from the provider's JWKS and this
 * class contributes nothing.
 *
 * <p>The keypair is generated at startup and never written to disk — there is no
 * private key in this repository, and tokens do not survive a restart.
 */
@Profile("dev")
@Configuration
public class DevJwtConfiguration {

    @Bean
    RSAKey devSigningKey() throws Exception {
        return new RSAKeyGenerator(2048)
                .keyID("dev-" + System.nanoTime())
                .generate();
    }

    /** Validates tokens against the public half of the generated keypair. */
    @Bean
    JwtDecoder jwtDecoder(RSAKey devSigningKey) throws Exception {
        RSAPublicKey publicKey = devSigningKey.toRSAPublicKey();
        return NimbusJwtDecoder.withPublicKey(publicKey).build();
    }

    @Bean
    JwtEncoder jwtEncoder(RSAKey devSigningKey) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(devSigningKey)));
    }

    /**
     * Opens the local-only paths: the token endpoint and the API docs. Ordered
     * ahead of the API chain so the main rules — which deny anything unlisted —
     * stay untouched, and scoped by profile so neither is reachable in
     * production unless someone opens them deliberately.
     */
    @Bean
    @Order(1)
    SecurityFilterChain devTokenSecurity(HttpSecurity http) throws Exception {
        http
                .securityMatcher("/dev/**", "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**")
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }
}
