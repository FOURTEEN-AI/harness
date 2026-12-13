package de.fourteen.notizen.infrastructure;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Maps DATABASE_URL, which `fly postgres attach` sets as
 * postgres://user:password@host:5432/db?sslmode=disable, to Spring's datasource properties. An
 * explicit spring.datasource.url wins.
 */
class DatabaseUrlEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(
            ConfigurableEnvironment environment, SpringApplication application) {
        String databaseUrl = environment.getProperty("DATABASE_URL");
        if (databaseUrl == null
                || databaseUrl.isBlank()
                || environment.containsProperty("spring.datasource.url")) {
            return;
        }
        environment
                .getPropertySources()
                .addLast(new MapPropertySource("databaseUrl", toDatasourceProperties(databaseUrl)));
    }

    static Map<String, Object> toDatasourceProperties(String databaseUrl) {
        URI uri = parse(databaseUrl);
        Map<String, Object> properties = new HashMap<>();
        properties.put("spring.datasource.url", jdbcUrl(uri));
        properties.putAll(credentials(uri.getRawUserInfo()));
        return properties;
    }

    private static URI parse(String databaseUrl) {
        URI uri;
        try {
            uri = URI.create(databaseUrl.trim());
        } catch (IllegalArgumentException e) {
            // The original message would contain the password.
            throw new IllegalArgumentException("DATABASE_URL is not a valid URI");
        }
        if (!"postgres".equals(uri.getScheme()) && !"postgresql".equals(uri.getScheme())) {
            throw new IllegalArgumentException("DATABASE_URL must start with postgres://");
        }
        return uri;
    }

    private static String jdbcUrl(URI uri) {
        String port = uri.getPort() == -1 ? "" : ":" + uri.getPort();
        String query = uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery();
        return "jdbc:postgresql://" + uri.getHost() + port + uri.getRawPath() + query;
    }

    private static Map<String, String> credentials(String userInfo) {
        if (userInfo == null) {
            return Map.of();
        }
        String[] parts = userInfo.split(":", 2);
        Map<String, String> credentials = new HashMap<>();
        credentials.put("spring.datasource.username", decode(parts[0]));
        if (parts.length == 2) {
            credentials.put("spring.datasource.password", decode(parts[1]));
        }
        return credentials;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
    }
}
