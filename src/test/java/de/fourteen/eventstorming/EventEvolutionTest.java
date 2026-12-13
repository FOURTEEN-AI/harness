package de.fourteen.eventstorming;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The breaking changes of an event, and the additive ones that are allowed. */
class EventEvolutionTest {

    private static final Model.Field ID = new Model.Field("id", "NoteId", false);
    private static final Model.Field TEXT = new Model.Field("text", "NoteText", false);

    private static Model with(Model.Event... events) {
        return new Model(
                "C", List.of(), List.of(), List.of(), List.of(events), List.of(), List.of());
    }

    private static Model.Event event(String name, Model.Field... fields) {
        return new Model.Event(name, List.of(fields));
    }

    @Test
    void an_unchanged_model_has_no_break() {
        Model model = with(event("Note created", ID, TEXT));

        assertThat(EventEvolution.breaks(model, model)).isEmpty();
    }

    @Test
    void a_new_event_and_a_new_optional_field_are_additive() {
        Model base = with(event("Note created", ID));
        Model head =
                with(
                        event("Note created", ID, new Model.Field("text", "NoteText", true)),
                        event("Note renamed", ID));

        assertThat(EventEvolution.breaks(base, head)).isEmpty();
    }

    @Test
    void a_removed_or_renamed_event_breaks() {
        Model base = with(event("Note created", ID));
        Model head = with(event("Note written", ID));

        assertThat(EventEvolution.breaks(base, head))
                .singleElement()
                .satisfies(v ->
                        assertThat(v.toString()).contains("Note created", "removed or renamed"));
    }

    @Test
    void a_removed_field_breaks() {
        assertThat(EventEvolution.breaks(with(event("E", ID, TEXT)), with(event("E", ID))))
                .singleElement()
                .satisfies(v -> assertThat(v.toString()).contains("'text' is removed"));
    }

    @Test
    void a_field_of_another_type_breaks() {
        Model head = with(event("E", new Model.Field("id", "Other", false)));

        assertThat(EventEvolution.breaks(with(event("E", ID)), head))
                .singleElement()
                .satisfies(v -> assertThat(v.toString()).contains("changes from NoteId to Other"));
    }

    @Test
    void a_new_required_field_breaks() {
        assertThat(EventEvolution.breaks(with(event("E", ID)), with(event("E", ID, TEXT))))
                .singleElement()
                .satisfies(v -> assertThat(v.toString()).contains("new field 'text' is required"));
    }

    @Test
    void an_optional_field_made_required_breaks() {
        Model.Field optional = new Model.Field("text", "NoteText", true);

        assertThat(
                        EventEvolution.breaks(
                                with(event("E", ID, optional)), with(event("E", ID, TEXT))))
                .singleElement()
                .satisfies(
                        v -> assertThat(v.toString()).contains("was optional, now it is required"));
    }
}
