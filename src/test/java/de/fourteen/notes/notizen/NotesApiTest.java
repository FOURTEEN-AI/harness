package de.fourteen.notes.notizen;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.fourteen.notes.JsonSnapshot;
import de.fourteen.notes.TestcontainersConfiguration;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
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
class NotesApiTest {

    private static final String LOGIN =
            "Basic "
                    + Base64.getEncoder()
                            .encodeToString("test:secret".getBytes(StandardCharsets.UTF_8));

    @Autowired private MockMvc mvc;

    @Test
    void saved_note_appears_first_in_the_list() throws Exception {
        mvc.perform(
                        post("/api/notes")
                                .with(csrf())
                                .header(HttpHeaders.AUTHORIZATION, LOGIN)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"text\":\"first\"}"))
                .andExpect(status().isCreated());
        JsonSnapshot.assertMatches(
                "notes-create",
                mvc.perform(
                                post("/api/notes")
                                        .with(csrf())
                                        .header(HttpHeaders.AUTHORIZATION, LOGIN)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"text\":\"second\"}"))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.text").value("second"))
                        .andExpect(jsonPath("$.createdAt").isString())
                        .andReturn()
                        .getResponse());

        var list =
                mvc.perform(get("/api/notes").header(HttpHeaders.AUTHORIZATION, LOGIN))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$[0].text").value("second"))
                        .andExpect(jsonPath("$[1].text").value("first"))
                        .andReturn()
                        .getResponse();
        // Only the newest note: the database is shared with the other tests.
        JsonSnapshot.assertMatches(
                "notes-list-first",
                list.getStatus(),
                new tools.jackson.databind.json.JsonMapper()
                        .readTree(list.getContentAsString())
                        .get(0));
    }

    @Test
    void the_count_follows_the_notes_from_the_read_model() throws Exception {
        mvc.perform(
                        post("/api/notes")
                                .with(csrf())
                                .header(HttpHeaders.AUTHORIZATION, LOGIN)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"text\":\"counted\"}"))
                .andExpect(status().isCreated());

        // The read model is filled from the outbox, after the request.
        org.awaitility.Awaitility.await()
                .atMost(java.time.Duration.ofSeconds(10))
                .untilAsserted(() ->
                        mvc.perform(
                                        get("/api/notes/count")
                                                .header(HttpHeaders.AUTHORIZATION, LOGIN))
                                .andDo(result ->
                                        JsonSnapshot.assertMatches(
                                                "notes-count", result.getResponse()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.count").isNumber())
                                .andExpect(
                                        jsonPath("$.count")
                                                .value(
                                                        org.hamcrest.Matchers.greaterThanOrEqualTo(
                                                                1))));
    }

    @Test
    void deleted_note_disappears_and_unknown_id_is_not_found() throws Exception {
        String body =
                mvc.perform(
                                post("/api/notes")
                                        .with(csrf())
                                        .header(HttpHeaders.AUTHORIZATION, LOGIN)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"text\":\"to delete\"}"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        long id = new tools.jackson.databind.json.JsonMapper().readTree(body).get("id").asLong();

        mvc.perform(
                        delete("/api/notes/" + id)
                                .with(csrf())
                                .header(HttpHeaders.AUTHORIZATION, LOGIN))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/notes").header(HttpHeaders.AUTHORIZATION, LOGIN))
                .andExpect(jsonPath("$[?(@.id == " + id + ")]").isEmpty());
        mvc.perform(
                        delete("/api/notes/" + id)
                                .with(csrf())
                                .header(HttpHeaders.AUTHORIZATION, LOGIN))
                .andExpect(status().isNotFound())
                .andDo(result ->
                        JsonSnapshot.assertMatches("notes-delete-unknown", result.getResponse()));
    }

    @Test
    void blank_note_is_rejected() throws Exception {
        mvc.perform(
                        post("/api/notes")
                                .with(csrf())
                                .header(HttpHeaders.AUTHORIZATION, LOGIN)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"text\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andDo(result -> JsonSnapshot.assertMatches("notes-blank", result.getResponse()));
    }

    @Test
    void form_post_is_rejected() throws Exception {
        mvc.perform(
                        post("/api/notes")
                                .with(csrf())
                                .header(HttpHeaders.AUTHORIZATION, LOGIN)
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .content("text=evil"))
                .andExpect(status().isUnsupportedMediaType())
                .andDo(result ->
                        JsonSnapshot.assertMatches("notes-form-post", result.getResponse()));
    }

    @Test
    void write_without_csrf_token_is_refused() throws Exception {
        mvc.perform(
                        post("/api/notes")
                                .header(HttpHeaders.AUTHORIZATION, LOGIN)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"text\":\"cross-site\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/notes/1").header(HttpHeaders.AUTHORIZATION, LOGIN))
                .andExpect(status().isForbidden());
    }

    @Test
    void page_hands_out_the_csrf_token_in_a_cookie() throws Exception {
        mvc.perform(get("/api/notes").header(HttpHeaders.AUTHORIZATION, LOGIN))
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andExpect(cookie().httpOnly("XSRF-TOKEN", false));
    }

    @Test
    void every_response_carries_the_security_headers_of_the_browser() throws Exception {
        mvc.perform(get("/api/notes").header(HttpHeaders.AUTHORIZATION, LOGIN))
                .andExpect(
                        header().string(
                                        "Content-Security-Policy",
                                        containsString("default-src 'none'")))
                .andExpect(
                        header().string(
                                        "Content-Security-Policy",
                                        containsString("frame-ancestors 'none'")))
                .andExpect(header().exists("Permissions-Policy"))
                .andExpect(header().string("Cross-Origin-Opener-Policy", "same-origin"))
                .andExpect(header().string("Cross-Origin-Embedder-Policy", "require-corp"))
                .andExpect(header().string("Cross-Origin-Resource-Policy", "same-origin"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void note_with_a_null_character_is_rejected_not_a_server_error() throws Exception {
        mvc.perform(
                        post("/api/notes")
                                .with(csrf())
                                .header(HttpHeaders.AUTHORIZATION, LOGIN)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"text\":\"a\\u0000b\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void notes_need_a_login() throws Exception {
        mvc.perform(get("/api/notes")).andExpect(status().isUnauthorized());
        mvc.perform(get("/")).andExpect(status().isUnauthorized());
    }

    @Test
    void health_check_is_public() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andDo(result -> JsonSnapshot.assertMatches("health", result.getResponse()));
    }

    @Test
    void configuration_of_the_app_is_not_exposed() throws Exception {
        mvc.perform(get("/actuator/env").header(HttpHeaders.AUTHORIZATION, LOGIN))
                .andExpect(status().isNotFound());
        mvc.perform(get("/actuator/configprops").header(HttpHeaders.AUTHORIZATION, LOGIN))
                .andExpect(status().isNotFound());
    }
}
