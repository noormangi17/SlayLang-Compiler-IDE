package slaylang.grammar;

/**
 * Symbol placed on the predictive LL(1) parser stack or in a grammar production RHS.
 */
public sealed interface GrammarSymbol permits TerminalSymbol, NonTerminal, ActionSymbol {
    String symbolText();
}
