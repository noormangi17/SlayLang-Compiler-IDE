/**
 * Represents a single lexical token produced by the SlayLang Lexer.
 */
public class Token {
    private final TokenType type;
    private final String lexeme;
    private final int line;
    private final int column;
    private final String category;

    public Token(TokenType type, String lexeme, int line, int column) {
        this(type, lexeme, line, column, type.getCategory());
    }

    public Token(TokenType type, String lexeme, int line, int column, String category) {
        this.type = type;
        this.lexeme = lexeme;
        this.line = line;
        this.column = column;
        this.category = category;
    }

    public TokenType getType() {
        return type;
    }

    public String getLexeme() {
        return lexeme;
    }

    public int getLine() {
        return line;
    }

    public int getColumn() {
        return column;
    }

    public String getCategory() {
        return category;
    }

    @Override
    public String toString() {
        return String.format("[%d:%d] %-16s '%s' (%s)", line, column, type, lexeme, category);
    }
}
