package slaylang.grammar;

import slaylang.lexer.TokenType;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Computes nullable flags, FIRST sets, and FOLLOW sets directly from {@link SlayGrammar}
 * (Report Sections 3.2, 3.3, Appendix E.3).
 */
public final class FirstFollowCalculator {
    private final Set<NonTerminal> nullable = EnumSet.noneOf(NonTerminal.class);
    private final Map<NonTerminal, Set<TokenType>> first = new EnumMap<>(NonTerminal.class);
    private final Map<NonTerminal, Set<TokenType>> follow = new EnumMap<>(NonTerminal.class);

    public FirstFollowCalculator(SlayGrammar grammar) {
        for (NonTerminal nt : NonTerminal.values()) {
            first.put(nt, EnumSet.noneOf(TokenType.class));
            follow.put(nt, EnumSet.noneOf(TokenType.class));
        }
        computeNullable(grammar);
        computeFirst(grammar);
        computeFollow(grammar);
    }

    private void computeNullable(SlayGrammar grammar) {
        boolean changed;
        do {
            changed = false;
            for (Production prod : grammar.productions()) {
                if (nullable.contains(prod.lhs())) {
                    continue;
                }
                boolean allNullable = true;
                for (GrammarSymbol sym : prod.cfgRhs()) {
                    if (sym instanceof TerminalSymbol) {
                        allNullable = false;
                        break;
                    }
                    if (sym instanceof NonTerminal nt && !nullable.contains(nt)) {
                        allNullable = false;
                        break;
                    }
                }
                if (allNullable) {
                    nullable.add(prod.lhs());
                    changed = true;
                }
            }
        } while (changed);
    }

    private void computeFirst(SlayGrammar grammar) {
        boolean changed;
        do {
            changed = false;
            for (Production prod : grammar.productions()) {
                Set<TokenType> target = first.get(prod.lhs());
                for (GrammarSymbol sym : prod.cfgRhs()) {
                    if (sym instanceof TerminalSymbol ts) {
                        if (target.add(ts.tokenType())) {
                            changed = true;
                        }
                        break;
                    }
                    if (sym instanceof NonTerminal nt) {
                        if (target.addAll(first.get(nt))) {
                            changed = true;
                        }
                        if (!nullable.contains(nt)) {
                            break;
                        }
                    }
                }
            }
        } while (changed);
    }

    private void computeFollow(SlayGrammar grammar) {
        follow.get(NonTerminal.PROGRAM).add(TokenType.EOF);

        boolean changed;
        do {
            changed = false;
            for (Production prod : grammar.productions()) {
                List<GrammarSymbol> rhs = prod.cfgRhs();
                for (int i = 0; i < rhs.size(); i++) {
                    if (!(rhs.get(i) instanceof NonTerminal current)) {
                        continue;
                    }
                    Set<TokenType> target = follow.get(current);
                    boolean trailerNullable = true;
                    for (int j = i + 1; j < rhs.size(); j++) {
                        GrammarSymbol next = rhs.get(j);
                        if (next instanceof TerminalSymbol ts) {
                            if (target.add(ts.tokenType())) {
                                changed = true;
                            }
                            trailerNullable = false;
                            break;
                        }
                        if (next instanceof NonTerminal nextNt) {
                            if (target.addAll(first.get(nextNt))) {
                                changed = true;
                            }
                            if (!nullable.contains(nextNt)) {
                                trailerNullable = false;
                                break;
                            }
                        }
                    }
                    if (trailerNullable) {
                        if (target.addAll(follow.get(prod.lhs()))) {
                            changed = true;
                        }
                    }
                }
            }
        } while (changed);
    }

    public boolean isNullable(NonTerminal nt) {
        return nullable.contains(nt);
    }

    public Set<TokenType> firstOf(NonTerminal nt) {
        return Collections.unmodifiableSet(first.get(nt));
    }

    public Set<TokenType> followOf(NonTerminal nt) {
        return Collections.unmodifiableSet(follow.get(nt));
    }

    public FirstSequenceResult firstOfSequence(List<GrammarSymbol> symbols) {
        EnumSet<TokenType> result = EnumSet.noneOf(TokenType.class);
        boolean allNullable = true;
        for (GrammarSymbol sym : symbols) {
            if (sym instanceof TerminalSymbol ts) {
                result.add(ts.tokenType());
                allNullable = false;
                break;
            }
            if (sym instanceof NonTerminal nt) {
                result.addAll(first.get(nt));
                if (!nullable.contains(nt)) {
                    allNullable = false;
                    break;
                }
            }
        }
        return new FirstSequenceResult(Collections.unmodifiableSet(result), allNullable);
    }

    public record FirstSequenceResult(Set<TokenType> terminals, boolean derivesEpsilon) {
    }
}
