package de.fourteen.notes;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/**
 * Fly ends HTTPS and passes the request on over HTTP with {@code X-Forwarded-Proto: https}. The
 * application must evaluate that header ({@code server.forward-headers-strategy}); otherwise Spring
 * leaves out the Secure flag of the cookies and Strict-Transport-Security. Over a real port,
 * because Tomcat evaluates the header and MockMvc has no Tomcat.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.security.user.name=test", "spring.security.user.password=secret"})
@Import(TestcontainersConfiguration.class)
class ProxyHeadersTest {

    @LocalServerPort private int port;

    @Test
    void behind_https_every_cookie_is_secure_and_the_browser_stays_on_https() throws Exception {
        HttpResponse<Void> response = getPage("https");

        List<String> cookies = response.headers().allValues("Set-Cookie");
        assertThat(cookies)
                .anyMatch(cookie -> cookie.startsWith("XSRF-TOKEN="))
                .anyMatch(cookie -> cookie.startsWith("JSESSIONID="))
                .allMatch(cookie -> cookie.contains("; Secure"));
        assertThat(response.headers().firstValue("Strict-Transport-Security")).isPresent();
    }

    @Test
    void without_https_the_cookies_still_work_for_the_local_loop() throws Exception {
        HttpResponse<Void> response = getPage("http");

        assertThat(response.headers().allValues("Set-Cookie"))
                .isNotEmpty()
                .noneMatch(cookie -> cookie.contains("; Secure"));
    }

    /** The page without a login: a 401 that sets both cookies. */
    private HttpResponse<Void> getPage(String forwardedProto)
            throws IOException, InterruptedException {
        HttpRequest request =
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/"))
                        .header("X-Forwarded-Proto", forwardedProto)
                        .build();
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(request, HttpResponse.BodyHandlers.discarding());
        }
    }
}
