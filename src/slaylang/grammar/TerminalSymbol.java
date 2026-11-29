package slaylang.grammar;

import slaylang.lexer.TokenType;

/**
 * Grammar terminal wrapping a {@link TokenType}.
 */
public record TerminalSymbol(TokenType tokenType) implements GrammarSymbol {
    @Override
    public String symbolText() {
        if (tokenType.isKeyword() || isSymbolicLiteral(tokenType)) {
            return "'" + tokenType.representation() + "'";
        }
        return tokenType.representation();
    }

    private static boolean isSymbolicLiteral(TokenType type) {
        return switch (type) {
            case ID, INT_LIT, DEC_LIT, STR_LIT, EOF -> false;
            default -> true;
        };
    }

    @Override
    public String toString() {
        return symbolText();
    }
}
