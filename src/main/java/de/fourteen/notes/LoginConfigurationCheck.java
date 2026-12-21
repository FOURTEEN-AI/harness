package de.fourteen.notes;

import org.springframework.boot.security.autoconfigure.SecurityProperties;
import org.springframework.stereotype.Component;

/**
 * Stops the start when the login is not configured. Without SPRING_SECURITY_USER_PASSWORD Spring
 * generates a random password and logs it; the app would run and nobody could sign in. The message
 * names the variable and never a value.
 */
@Component
class LoginConfigurationCheck {

    LoginConfigurationCheck(SecurityProperties properties) {
        if (properties.getUser().isPasswordGenerated()) {
            throw new IllegalStateException(
                    "SPRING_SECURITY_USER_PASSWORD is not set (or empty): without it the login is"
                            + " a random password that nobody knows.");
        }
    }
}
