package de.fourteen.notes;

import org.springframework.boot.SpringApplication;

/**
 * Local loop: `./gradlew bootTestRun` starts the app on port 8080 with a fresh PostgreSQL
 * container. Login: dev / dev.
 */
public class TestApplication {

    public static void main(String[] args) {
        // System properties, not arguments: DevTools restarts the app without the arguments added
        // here, the properties survive the restart. A command-line argument still wins.
        System.setProperty("spring.security.user.name", "dev");
        System.setProperty("spring.security.user.password", "dev");
        SpringApplication.from(Application::main).with(TestcontainersConfiguration.class).run(args);
    }
}
