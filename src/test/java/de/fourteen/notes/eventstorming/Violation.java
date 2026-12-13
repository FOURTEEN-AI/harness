package de.fourteen.notes.eventstorming;

/**
 * One finding of the gate. It names the check, the element of the model, the element of the code
 * and the direction, so that the fix is clear without a question.
 *
 * @param check what was checked, e.g. "Elements"
 * @param modelElement the element of the model, or "-" if the finding is only in the code
 * @param codeElement the element of the code, or "-" if the finding is only in the model
 * @param direction "model → code", "code → model" or "code"
 * @param message what is wrong and what to change
 */
public record Violation(
        String check, String modelElement, String codeElement, String direction, String message) {

    static final String MODEL_TO_CODE = "model → code";
    static final String CODE_TO_MODEL = "code → model";
    static final String CODE = "code";
    static final String MODEL = "model";

    @Override
    public String toString() {
        return "[%s] %s | model: %s | code: %s | %s"
                .formatted(check, direction, modelElement, codeElement, message);
    }
}
