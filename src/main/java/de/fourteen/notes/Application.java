package de.fourteen.notes;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * The start of the product. It belongs to no bounded context: it scans every package below {@code
 * de.fourteen}, so a new context is part of the product without a change here.
 */
@OpenAPIDefinition(
        info =
                @Info(
                        title = "Notizen API",
                        version = "1",
                        description =
                                "Notes and their reminders, for the frontend of the product."))
@SpringBootApplication
@ConfigurationPropertiesScan
public class Application {

    public static void main(String[] args) {
        SpringApplication.run(Application.class, args);
    }
}
