package slaylang.semantic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lexical scope stack and full declaration history for SlayLang semantic analysis (Report Section 6.4).
 */
public final class SymbolTable {
    private static final class Scope {
        final int level;
        final String name;
        final Map<String, SymbolEntry> symbols = new LinkedHashMap<>();

        Scope(int level, String name) {
            this.level = level;
            this.name = name;
        }
    }

    private final Deque<Scope> scopes = new ArrayDeque<>();
    private final List<SymbolEntry> allDeclared = new ArrayList<>();

    public SymbolTable() {
        scopes.push(new Scope(0, "global"));
    }

    public int currentLevel() {
        return scopes.peek().level;
    }

    public String currentScopeName() {
        return scopes.peek().name;
    }

    public void enterScope(String name) {
        int nextLevel = scopes.peek().level + 1;
        scopes.push(new Scope(nextLevel, name));
    }

    public void exitScope() {
        if (scopes.size() > 1) {
            scopes.pop();
        }
    }

    public SymbolEntry lookupCurrentScope(String name) {
        return scopes.peek().symbols.get(name);
    }

    public SymbolEntry lookupGlobalScope(String name) {
        Scope global = scopes.getLast();
        return global.symbols.get(name);
    }

    public SymbolEntry lookup(String name) {
        for (Scope scope : scopes) {
            SymbolEntry found = scope.symbols.get(name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    public boolean declare(SymbolEntry entry) {
        Scope current = scopes.peek();
        if (current.symbols.containsKey(entry.name())) {
            return false;
        }
        current.symbols.put(entry.name(), entry);
        allDeclared.add(entry);
        return true;
    }

    public boolean declareInGlobal(SymbolEntry entry) {
        Scope global = scopes.getLast();
        if (global.symbols.containsKey(entry.name())) {
            return false;
        }
        global.symbols.put(entry.name(), entry);
        allDeclared.add(entry);
        return true;
    }

    public List<SymbolEntry> allDeclaredSymbols() {
        return Collections.unmodifiableList(allDeclared);
    }
}
