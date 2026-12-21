package de.fourteen.notes;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.CrossOriginEmbedderPolicyHeaderWriter.CrossOriginEmbedderPolicy;
import org.springframework.security.web.header.writers.CrossOriginOpenerPolicyHeaderWriter.CrossOriginOpenerPolicy;
import org.springframework.security.web.header.writers.CrossOriginResourcePolicyHeaderWriter.CrossOriginResourcePolicy;

/**
 * One user with HTTP Basic, set through SPRING_SECURITY_USER_NAME and
 * SPRING_SECURITY_USER_PASSWORD. Only the health check is public, for Fly.
 *
 * <p>CSRF protection is on, in the form for a single-page app: the token is in the cookie {@code
 * XSRF-TOKEN}, which the page reads, and every write sends it back in the header {@code
 * X-XSRF-TOKEN}. Without it a write is refused with 403, whatever else it carries. The browser
 * sends the cached Basic login along with a cross-site request, so this check is what stops it.
 *
 * <p>The security headers of the browser (content security policy, permissions policy, the
 * cross-origin policies) are set for every response; the DAST scan ({@code .github/dast.sh}) fails
 * without them.
 */
@Configuration
class SecurityConfiguration {

    /**
     * The page loads its script and its style from its own origin and talks only to its own API: no
     * inline code, no other origin, no frame, no plugin.
     */
    private static final String CONTENT_SECURITY_POLICY =
            "default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self'; connect-src"
                    + " 'self'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'";

    /** The page uses none of the features of the browser that need a permission. */
    private static final String PERMISSIONS_POLICY =
            "camera=(), microphone=(), geolocation=(), payment=(), usb=()";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(requests ->
                        requests.requestMatchers("/actuator/health")
                                .permitAll()
                                .anyRequest()
                                .authenticated())
                .httpBasic(Customizer.withDefaults())
                .csrf(csrf -> csrf.spa())
                .headers(headers ->
                        headers.contentSecurityPolicy(
                                        csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY))
                                .permissionsPolicyHeader(
                                        policy -> policy.policy(PERMISSIONS_POLICY))
                                .crossOriginOpenerPolicy(policy ->
                                        policy.policy(CrossOriginOpenerPolicy.SAME_ORIGIN))
                                .crossOriginEmbedderPolicy(policy ->
                                        policy.policy(CrossOriginEmbedderPolicy.REQUIRE_CORP))
                                .crossOriginResourcePolicy(policy ->
                                        policy.policy(CrossOriginResourcePolicy.SAME_ORIGIN)))
                .build();
    }
}
