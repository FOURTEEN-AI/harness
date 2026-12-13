package de.fourteen.notizen.web;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * One user with HTTP Basic, set through SPRING_SECURITY_USER_NAME and
 * SPRING_SECURITY_USER_PASSWORD. Only the health check is public, for Fly.
 *
 * <p>CSRF protection is on, in the form for a single-page app: the token is in the cookie {@code
 * XSRF-TOKEN}, which the page reads, and every write sends it back in the header {@code
 * X-XSRF-TOKEN}. Without it a write is refused with 403, whatever else it carries. The browser
 * sends the cached Basic login along with a cross-site request, so this check is what stops it.
 */
@Configuration
class SecurityConfiguration {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(requests ->
                        requests.requestMatchers("/actuator/health")
                                .permitAll()
                                .anyRequest()
                                .authenticated())
                .httpBasic(Customizer.withDefaults())
                .csrf(csrf -> csrf.spa())
                .build();
    }
}
