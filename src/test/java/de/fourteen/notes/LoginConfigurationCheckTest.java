package de.fourteen.notes;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.security.autoconfigure.SecurityProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class LoginConfigurationCheckTest {

    private final ApplicationContextRunner runner =
            new ApplicationContextRunner()
                    .withUserConfiguration(Properties.class, LoginConfigurationCheck.class);

    @EnableConfigurationProperties(SecurityProperties.class)
    static class Properties {}

    @Test
    void refuses_to_start_without_a_password() {
        runner.run(context ->
                assertThat(context)
                        .hasFailed()
                        .getFailure()
                        .rootCause()
                        .hasMessageContaining("SPRING_SECURITY_USER_PASSWORD"));
    }

    @Test
    void refuses_to_start_with_an_empty_password() {
        runner.withPropertyValues("spring.security.user.password=")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void starts_with_a_password() {
        runner.withPropertyValues("spring.security.user.password=hunter2hunter2")
                .run(context -> assertThat(context).hasNotFailed());
    }
}
