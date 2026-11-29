package slaylang.semantic;

/**
 * Symbol classification in {@link SymbolTable}.
 */
public enum SymbolKind {
    VARIABLE("variable"),
    PARAMETER("parameter"),
    FUNCTION("function");

    private final String label;

    SymbolKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
