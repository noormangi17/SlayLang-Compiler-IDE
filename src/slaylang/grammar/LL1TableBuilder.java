package slaylang.grammar;

import slaylang.lexer.TokenType;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * Builds the predictive LL(1) parsing table M[A, a] from {@link SlayGrammar} and {@link FirstFollowCalculator},
 * verifying at startup that zero LL(1) conflicts exist (Section 3.4).
 */
public final class LL1TableBuilder {
    private static final LL1TableBuilder INSTANCE = new LL1TableBuilder(SlayGrammar.get());

    private final SlayGrammar grammar;
    private final FirstFollowCalculator firstFollow;
    private final Map<NonTerminal, Map<TokenType, Production>> table;

    public LL1TableBuilder(SlayGrammar grammar) {
        this.grammar = grammar;
        this.firstFollow = new FirstFollowCalculator(grammar);
        this.table = buildTable(grammar, firstFollow);
    }

    public static LL1TableBuilder get() {
        return INSTANCE;
    }

    private static Map<NonTerminal, Map<TokenType, Production>> buildTable(
            SlayGrammar grammar,
            FirstFollowCalculator ff
    ) {
        Map<NonTerminal, Map<TokenType, Production>> m = new EnumMap<>(NonTerminal.class);
        for (NonTerminal nt : NonTerminal.values()) {
            m.put(nt, new EnumMap<>(TokenType.class));
        }

        for (Production prod : grammar.productions()) {
            FirstFollowCalculator.FirstSequenceResult seq = ff.firstOfSequence(prod.cfgRhs());
            for (TokenType terminal : seq.terminals()) {
                insert(m, prod.lhs(), terminal, prod, "FIRST");
            }
            if (seq.derivesEpsilon()) {
                Set<TokenType> followSet = ff.followOf(prod.lhs());
                for (TokenType terminal : followSet) {
                    insert(m, prod.lhs(), terminal, prod, "FOLLOW");
                }
            }
        }

        m.replaceAll((nt, row) -> Collections.unmodifiableMap(row));
        return Collections.unmodifiableMap(m);
    }

    private static void insert(
            Map<NonTerminal, Map<TokenType, Production>> table,
            NonTerminal nt,
            TokenType terminal,
            Production prod,
            String source
    ) {
        Map<TokenType, Production> row = table.get(nt);
        Production existing = row.get(terminal);
        if (existing != null && existing.number() != prod.number()) {
            throw new IllegalStateException(
                    "LL(1) conflict at M[" + nt.symbolText() + ", " + terminal.representation()
                            + "] (" + source + "): production " + existing.number() + " vs " + prod.number()
            );
        }
        row.put(terminal, prod);
    }

    public SlayGrammar grammar() {
        return grammar;
    }

    public FirstFollowCalculator firstFollow() {
        return firstFollow;
    }

    public Production lookup(NonTerminal nt, TokenType terminal) {
        Map<TokenType, Production> row = table.get(nt);
        return row == null ? null : row.get(terminal);
    }

    public Map<NonTerminal, Map<TokenType, Production>> table() {
        return table;
    }

    public String formatTable() {
        StringBuilder sb = new StringBuilder();
        for (NonTerminal nt : NonTerminal.values()) {
            Map<TokenType, Production> row = table.get(nt);
            sb.append(nt.symbolText()).append('\n');
            for (Map.Entry<TokenType, Production> entry : row.entrySet()) {
                sb.append("  [").append(entry.getKey().representation()).append("] -> ")
                        .append(entry.getValue()).append('\n');
            }
        }
        return sb.toString();
    }
}
