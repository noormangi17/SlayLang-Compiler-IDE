package slaylang.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Collects compiler and runtime diagnostics across lexical, syntax, semantic, and runtime phases.
 */
public final class DiagnosticCollector {
    private final List<Diagnostic> diagnostics = new ArrayList<>();

    public void add(Diagnostic diagnostic) {
        if (diagnostic != null) {
            diagnostics.add(diagnostic);
        }
    }

    public void error(Diagnostic.Kind kind, int line, int column, int length, String message) {
        add(new Diagnostic(kind, Diagnostic.Severity.ERROR, line, column, length, message, ""));
    }

    public void error(Diagnostic.Kind kind, int line, int column, int length, String message, String recoveryAction) {
        add(new Diagnostic(kind, Diagnostic.Severity.ERROR, line, column, length, message, recoveryAction));
    }

    public void warning(Diagnostic.Kind kind, int line, int column, int length, String message, String recoveryAction) {
        add(new Diagnostic(kind, Diagnostic.Severity.WARNING, line, column, length, message, recoveryAction));
    }

    public boolean hasErrors() {
        for (Diagnostic d : diagnostics) {
            if (d.isError()) {
                return true;
            }
        }
        return false;
    }

    public boolean hasWarnings() {
        for (Diagnostic d : diagnostics) {
            if (d.isWarning()) {
                return true;
            }
        }
        return false;
    }

    public long errorCount() {
        return diagnostics.stream().filter(Diagnostic::isError).count();
    }

    public long warningCount() {
        return diagnostics.stream().filter(Diagnostic::isWarning).count();
    }

    public List<Diagnostic> all() {
        return Collections.unmodifiableList(diagnostics);
    }

    public List<Diagnostic> byKind(Diagnostic.Kind kind) {
        List<Diagnostic> filtered = new ArrayList<>();
        for (Diagnostic d : diagnostics) {
            if (d.kind() == kind) {
                filtered.add(d);
            }
        }
        return Collections.unmodifiableList(filtered);
    }
}
