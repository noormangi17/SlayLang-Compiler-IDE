package slaylang.lexer;

/**
 * Immutable lexical token produced by {@link Lexer} or synthesized as a virtual
 * token during phrase-level syntax error recovery (Section 4.2).
 */
public record Token(
        TokenType type,
        String lexeme,
        String literalValue,
        int line,
        int column,
        int startOffset,
        int endOffset,
        boolean synthetic
) {
    public Token(TokenType type, String lexeme, int line, int column, int startOffset, int endOffset) {
        this(type, lexeme, lexeme, line, column, startOffset, endOffset, false);
    }

    public static Token virtualToken(TokenType type, int line, int column, int offset) {
        return new Token(type, type.representation(), type.representation(), line, column, offset, offset, true);
    }

    public int length() {
        return Math.max(1, endOffset - startOffset);
    }

    @Override
    public String toString() {
        if (type == TokenType.ID || type == TokenType.INT_LIT || type == TokenType.DEC_LIT || type == TokenType.STR_LIT) {
            return type.name() + "(" + lexeme + ") @" + line + ":" + column;
        }
        return type.name() + "('" + lexeme + "') @" + line + ":" + column;
    }
}
