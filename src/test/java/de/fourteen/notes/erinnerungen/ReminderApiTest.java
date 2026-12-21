package de.fourteen.notes.erinnerungen;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.fourteen.notes.JsonSnapshot;
import de.fourteen.notes.TestcontainersConfiguration;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicLong;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
        properties = {"spring.security.user.name=test", "spring.security.user.password=secret"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ReminderApiTest {

    private static final String LOGIN =
            "Basic "
                    + Base64.getEncoder()
                            .encodeToString("test:secret".getBytes(StandardCharsets.UTF_8));

    private static final AtomicLong NOTES = new AtomicLong(System.nanoTime());

    @Autowired private MockMvc mvc;

    /**
     * The CSRF token as the page gets it, in the cookie. The test does not use the post-processor
     * {@code csrf()}: it replaces the token repository of the security filter for every test that
     * shares the context, and the test of the cookie would find none.
     */
    private jakarta.servlet.http.Cookie csrfCookie() throws Exception {
        return mvc.perform(get("/api/reminders").header(HttpHeaders.AUTHORIZATION, LOGIN))
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andReturn()
                .getResponse()
                .getCookie("XSRF-TOKEN");
    }

    private org.springframework.test.web.servlet.ResultActions plan(long note, String body)
            throws Exception {
        jakarta.servlet.http.Cookie token = csrfCookie();
        return mvc.perform(
                post("/api/notes/" + note + "/reminders")
                        .cookie(token)
                        .header("X-XSRF-TOKEN", token.getValue())
                        .header(HttpHeaders.AUTHORIZATION, LOGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body));
    }

    @Test
    void a_planned_reminder_appears_in_the_list() throws Exception {
        long note = NOTES.incrementAndGet();
        String dueAt = Instant.now().plusSeconds(3600).toString();

        plan(note, "{\"dueAt\":\"" + dueAt + "\"}")
                .andExpect(status().isCreated())
                .andDo(result ->
                        JsonSnapshot.assertMatches("reminders-plan", result.getResponse()));

        // The read model is filled from the outbox, after the request.
        Awaitility.await()
                .atMost(Duration.ofSeconds(10))
                .untilAsserted(() ->
                        mvc.perform(get("/api/reminders").header(HttpHeaders.AUTHORIZATION, LOGIN))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[?(@.noteId==" + note + ")]").isNotEmpty())
                                .andDo(result ->
                                        JsonSnapshot.assertMatches(
                                                "reminders-list-of-note",
                                                result.getResponse().getStatus(),
                                                new tools.jackson.databind.json.JsonMapper()
                                                        .readTree(
                                                                result.getResponse()
                                                                        .getContentAsString())
                                                        .valueStream()
                                                        .filter(r ->
                                                                r.get("noteId").asLong() == note)
                                                        .findFirst()
                                                        .orElseThrow())));
    }

    @Test
    void a_time_in_the_past_is_a_bad_request() throws Exception {
        long note = NOTES.incrementAndGet();
        String dueAt = Instant.now().minusSeconds(60).toString();

        plan(note, "{\"dueAt\":\"" + dueAt + "\"}")
                .andExpect(status().isBadRequest())
                .andDo(result ->
                        JsonSnapshot.assertMatches("reminders-past", result.getResponse()));
    }

    @Test
    void a_missing_time_is_a_bad_request() throws Exception {
        plan(NOTES.incrementAndGet(), "{}")
                .andExpect(status().isBadRequest())
                .andDo(result ->
                        JsonSnapshot.assertMatches("reminders-missing", result.getResponse()));
    }
}
