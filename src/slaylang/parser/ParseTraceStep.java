package slaylang.parser;

import slaylang.lexer.Token;

/**
 * Single step in the explicit-stack LL(1) derivation trace (Report Section 3.5).
 */
public record ParseTraceStep(
        int stepNumber,
        String stackContents,
        String lookahead,
        String action,
        int productionNumber,
        String nonTerminal,
        String terminal,
        int line,
        int column
) {
    public static String snapshotLookahead(Token tok) {
        return tok.type().representation() + " (" + tok.lexeme() + ")";
    }
}
