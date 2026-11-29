package slaylang.util;

/**
 * Structured compiler or runtime diagnostic with 1-based line/column coordinates,
 * length for editor highlighting, severity, category, and optional recovery note.
 */
public record Diagnostic(
        Kind kind,
        Severity severity,
        int line,
        int column,
        int length,
        String message,
        String recoveryAction
) {
    /** Diagnostic phase classification matching Report Sections 2, 4, 6, and execution. */
    public enum Kind {
        LEXICAL("lexical"),
        SYNTAX("syntax"),
        SEMANTIC("semantic"),
        RUNTIME("runtime");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** Error blocks code generation and execution; warning allows compilation to proceed. */
    public enum Severity {
        ERROR("error"),
        WARNING("warning");

        private final String label;

        Severity(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public Diagnostic {
        if (length < 1) {
            length = 1;
        }
        if (recoveryAction == null) {
            recoveryAction = "";
        }
    }

    public boolean isError() {
        return severity == Severity.ERROR;
    }

    public boolean isWarning() {
        return severity == Severity.WARNING;
    }

    @Override
    public String toString() {
        return "Line " + line + ", Col " + column + ": " + kind.label() + " " + severity.label() + ": " + message;
    }
}
