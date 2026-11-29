package slaylang.grammar;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Immutable SlayLang CFG production numbered 1..97 matching Section 3.1 and Appendix E.2.
 */
public final class Production {
    private final int number;
    private final NonTerminal lhs;
    private final List<GrammarSymbol> cfgRhs;
    private final List<GrammarSymbol> sdtRhs;

    public Production(int number, NonTerminal lhs, List<GrammarSymbol> sdtRhs) {
        this.number = number;
        this.lhs = lhs;
        this.sdtRhs = List.copyOf(sdtRhs);
        this.cfgRhs = Collections.unmodifiableList(
                sdtRhs.stream().filter(s -> !(s instanceof ActionSymbol)).toList()
        );
    }

    public int number() {
        return number;
    }

    public NonTerminal lhs() {
        return lhs;
    }

    public List<GrammarSymbol> cfgRhs() {
        return cfgRhs;
    }

    public List<GrammarSymbol> sdtRhs() {
        return sdtRhs;
    }

    public boolean isEpsilon() {
        return cfgRhs.isEmpty();
    }

    public String rhsText() {
        if (cfgRhs.isEmpty()) {
            return "ε";
        }
        return cfgRhs.stream().map(GrammarSymbol::symbolText).collect(Collectors.joining(" "));
    }

    @Override
    public String toString() {
        return number + ". " + lhs.symbolText() + " -> " + rhsText();
    }
}
