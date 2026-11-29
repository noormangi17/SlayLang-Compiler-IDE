package slaylang.semantic;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Entry stored in SlayLang's scoped {@link SymbolTable} (Report Section 6.4).
 */
public final class SymbolEntry {
    private final String name;
    private final SlayType type;
    private final SymbolKind kind;
    private final int scopeLevel;
    private final String scopeName;
    private final int declLine;
    private final int declColumn;
    private final List<SlayType> paramTypes;
    private final List<String> paramNames;
    private final boolean erroneous;

    public SymbolEntry(
            String name,
            SlayType type,
            SymbolKind kind,
            int scopeLevel,
            String scopeName,
            int declLine,
            int declColumn,
            List<SlayType> paramTypes,
            List<String> paramNames,
            boolean erroneous
    ) {
        this.name = name;
        this.type = type;
        this.kind = kind;
        this.scopeLevel = scopeLevel;
        this.scopeName = scopeName;
        this.declLine = declLine;
        this.declColumn = declColumn;
        this.paramTypes = paramTypes == null ? List.of() : Collections.unmodifiableList(paramTypes);
        this.paramNames = paramNames == null ? List.of() : Collections.unmodifiableList(paramNames);
        this.erroneous = erroneous;
    }

    public String name() {
        return name;
    }

    public SlayType type() {
        return type;
    }

    public SymbolKind kind() {
        return kind;
    }

    public int scopeLevel() {
        return scopeLevel;
    }

    public String scopeName() {
        return scopeName;
    }

    public int declLine() {
        return declLine;
    }

    public int declColumn() {
        return declColumn;
    }

    public List<SlayType> paramTypes() {
        return paramTypes;
    }

    public List<String> paramNames() {
        return paramNames;
    }

    public boolean erroneous() {
        return erroneous;
    }

    public String signatureText() {
        if (kind != SymbolKind.FUNCTION) {
            return type.label();
        }
        String params = paramTypes.stream().map(SlayType::label).collect(Collectors.joining(", "));
        return "(" + params + ") -> " + type.label();
    }
}
