package de.fourteen.notes.iastprobe;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Vulnerable on purpose: one SQL injection for each way in which input reaches the application. The
 * IAST scan ({@code .github/iast.sh}) must report all of them; otherwise the agent does not see the
 * requests of this stack and a scan without findings says nothing. Only {@code iastProbeJar}
 * contains this class.
 */
@RestController
@RequestMapping("/iast-probe")
class IastProbeController {

    private final JdbcTemplate jdbc;

    IastProbeController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    record Input(String text) {}

    @GetMapping("/query")
    List<String> query(@RequestParam("text") String text) {
        return select(text);
    }

    @GetMapping("/path/{text}")
    List<String> path(@PathVariable("text") String text) {
        return select(text);
    }

    @PostMapping("/body")
    List<String> body(@RequestBody Input input) {
        return select(input.text());
    }

    private List<String> select(String text) {
        return jdbc.queryForList("select '" + text + "'", String.class);
    }
}
