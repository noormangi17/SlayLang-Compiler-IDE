import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Scoped Symbol Table for SlayLang.
 * Tracks variables, functions, parameters, data types, scope levels,
 * and SlayLang default values while retaining a full ordered history
 * for GUI inspection after scope exits.
 */
public class SymbolTable {

    public static class SymbolEntry {
        private final String identifier;
        private final String type;
        private final String kind;
        private final int scopeLevel;
        private final String defaultValue;
        private final int line;
        private final List<String> paramTypes;

        public SymbolEntry(String identifier, String type, String kind,
                           int scopeLevel, String defaultValue, int line, List<String> paramTypes) {
            this.identifier = identifier;
            this.type = type;
            this.kind = kind;
            this.scopeLevel = scopeLevel;
            this.defaultValue = defaultValue;
            this.line = line;
            this.paramTypes = paramTypes == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(paramTypes));
        }

        public String getIdentifier() { return identifier; }
        public String getType() { return type; }
        public String getKind() { return kind; }
        public int getScopeLevel() { return scopeLevel; }
        public String getDefaultValue() { return defaultValue; }
        public int getLine() { return line; }
        public List<String> getParamTypes() { return paramTypes; }
    }

    private final Deque<Map<String, SymbolEntry>> scopeStack = new ArrayDeque<>();
    private final List<SymbolEntry> allEntries = new ArrayList<>();
    private int currentScopeLevel = 0;

    public SymbolTable() {
        // Initialize global scope (level 0)
        scopeStack.push(new LinkedHashMap<>());
    }

    public void enterScope() {
        currentScopeLevel++;
        scopeStack.push(new LinkedHashMap<>());
    }

    public void exitScope() {
        if (scopeStack.size() > 1) {
            scopeStack.pop();
            currentScopeLevel--;
        }
    }

    public int getCurrentScopeLevel() {
        return currentScopeLevel;
    }

    public static String getDefaultValueForType(String type) {
        if (type == null) return "—";
        switch (type) {
            case "vibe": return "0";
            case "decimal": return "0.0";
            case "tea": return "\"\"";
            case "mood": return "flop";
            default: return "—";
        }
    }

    public SymbolEntry declareVariable(String name, String type, int line) {
        String def = getDefaultValueForType(type);
        SymbolEntry entry = new SymbolEntry(name, type, "Variable", currentScopeLevel, def, line, null);
        scopeStack.peek().put(name, entry);
        allEntries.add(entry);
        return entry;
    }

    public SymbolEntry declareParameter(String name, String type, int line) {
        String def = getDefaultValueForType(type);
        SymbolEntry entry = new SymbolEntry(name, type, "Parameter", currentScopeLevel, def, line, null);
        scopeStack.peek().put(name, entry);
        allEntries.add(entry);
        return entry;
    }

    public SymbolEntry declareFunction(String name, String returnType, List<String> paramTypes, int line) {
        String sig = (returnType == null || returnType.isEmpty()) ? "void" : returnType;
        SymbolEntry entry = new SymbolEntry(name, sig, "Function", 0, "—", line, paramTypes);
        // Functions always live in global scope (level 0)
        scopeStack.getLast().put(name, entry);
        allEntries.add(entry);
        return entry;
    }

    public SymbolEntry lookup(String name) {
        for (Map<String, SymbolEntry> scope : scopeStack) {
            SymbolEntry found = scope.get(name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    public SymbolEntry lookupCurrentScope(String name) {
        return scopeStack.peek().get(name);
    }

    public List<SymbolEntry> getAllEntries() {
        return Collections.unmodifiableList(allEntries);
    }
}
