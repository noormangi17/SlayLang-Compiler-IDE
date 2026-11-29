package slaylang.lexer;

import slaylang.util.Diagnostic;
import slaylang.util.DiagnosticCollector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Hand-written maximal-munch scanner implementing SlayLang Report Section 2.
 */
public final class Lexer {
    private final String source;
    private final DiagnosticCollector diagnostics;
    private int pos;
    private int line = 1;
    private int column = 1;

    public Lexer(String source, DiagnosticCollector diagnostics) {
        this.source = source == null ? "" : source;
        this.diagnostics = diagnostics != null ? diagnostics : new DiagnosticCollector();
    }

    public List<Token> tokenize() {
        List<Token> tokens = new ArrayList<>();
        int n = source.length();

        while (pos < n) {
            char c = source.charAt(pos);

            if (c == ' ' || c == '\t' || c == '\f' || c == '\r') {
                if (c == '\r') {
                    advance();
                    if (peek() == '\n') {
                        advance();
                    }
                    line++;
                    column = 1;
                } else {
                    advance();
                }
                continue;
            }
            if (c == '\n') {
                advance();
                line++;
                column = 1;
                continue;
            }

            if (c == '#') {
                if (peekAt(1) == '#') {
                    while (pos < n && source.charAt(pos) != '\n' && source.charAt(pos) != '\r') {
                        advance();
                    }
                } else {
                    int errLine = line;
                    int errCol = column;
                    advance();
                    diagnostics.error(
                            Diagnostic.Kind.LEXICAL,
                            errLine,
                            errCol,
                            1,
                            "Unexpected character '#' (comments start with '##')",
                            "Skipped unexpected '#'"
                    );
                }
                continue;
            }

            if (isLetter(c)) {
                tokens.add(scanIdentifierOrKeyword());
                continue;
            }

            if (isDigit(c)) {
                tokens.add(scanNumber());
                continue;
            }

            if (c == '"') {
                tokens.add(scanString());
                continue;
            }

            Token op = scanOperatorOrDelimiter();
            if (op != null) {
                tokens.add(op);
            }
        }

        tokens.add(new Token(TokenType.EOF, "$", "$", line, column, pos, pos, false));
        return Collections.unmodifiableList(tokens);
    }

    private Token scanIdentifierOrKeyword() {
        int start = pos;
        int startLine = line;
        int startCol = column;
        while (pos < source.length() && isLetterOrDigit(source.charAt(pos))) {
            advance();
        }
        String lexeme = source.substring(start, pos);
        TokenType type = TokenType.lookupKeyword(lexeme);
        return new Token(type, lexeme, lexeme, startLine, startCol, start, pos, false);
    }

    private Token scanNumber() {
        int start = pos;
        int startLine = line;
        int startCol = column;
        while (pos < source.length() && isDigit(source.charAt(pos))) {
            advance();
        }

        if (peek() == '.') {
            if (isDigit(peekAt(1))) {
                advance();
                while (pos < source.length() && isDigit(source.charAt(pos))) {
                    advance();
                }
                String lexeme = source.substring(start, pos);
                return new Token(TokenType.DEC_LIT, lexeme, lexeme, startLine, startCol, start, pos, false);
            } else {
                advance();
                String lexeme = source.substring(start, pos);
                String repaired = lexeme + "0";
                diagnostics.warning(
                        Diagnostic.Kind.LEXICAL,
                        startLine,
                        startCol,
                        pos - start,
                        "Malformed decimal literal '" + lexeme + "' (expected digits after '.'; treated as " + repaired + ")",
                        "Interpreted '" + lexeme + "' as " + repaired
                );
                return new Token(TokenType.DEC_LIT, lexeme, repaired, startLine, startCol, start, pos, false);
            }
        }

        String lexeme = source.substring(start, pos);
        return new Token(TokenType.INT_LIT, lexeme, lexeme, startLine, startCol, start, pos, false);
    }

    private Token scanString() {
        int start = pos;
        int startLine = line;
        int startCol = column;
        advance();
        StringBuilder decoded = new StringBuilder();

        while (pos < source.length()) {
            char ch = source.charAt(pos);
            if (ch == '"') {
                advance();
                String lexeme = source.substring(start, pos);
                return new Token(TokenType.STR_LIT, lexeme, decoded.toString(), startLine, startCol, start, pos, false);
            }
            if (ch == '\n' || ch == '\r') {
                break;
            }
            if (ch == '\\') {
                int escLine = line;
                int escCol = column;
                advance();
                if (pos >= source.length() || source.charAt(pos) == '\n' || source.charAt(pos) == '\r') {
                    break;
                }
                char esc = source.charAt(pos);
                advance();
                switch (esc) {
                    case 'n' -> decoded.append('\n');
                    case 't' -> decoded.append('\t');
                    case '"' -> decoded.append('"');
                    case '\\' -> decoded.append('\\');
                    default -> {
                        diagnostics.error(
                                Diagnostic.Kind.LEXICAL,
                                escLine,
                                escCol,
                                2,
                                "Invalid escape sequence '\\" + esc + "' in string literal",
                                "Interpreted '\\" + esc + "' as '" + esc + "'"
                        );
                        decoded.append(esc);
                    }
                }
            } else {
                decoded.append(ch);
                advance();
            }
        }

        diagnostics.error(
                Diagnostic.Kind.LEXICAL,
                startLine,
                startCol,
                Math.max(1, pos - start),
                "Unterminated string literal",
                "Closed string literal before end of line"
        );
        String lexeme = source.substring(start, pos);
        return new Token(TokenType.STR_LIT, lexeme, decoded.toString(), startLine, startCol, start, pos, false);
    }

    private Token scanOperatorOrDelimiter() {
        int start = pos;
        int startLine = line;
        int startCol = column;
        char c = source.charAt(pos);

        switch (c) {
            case '<' -> {
                char next = peekAt(1);
                if (next == '<') {
                    advance(2);
                    return tok(TokenType.BLKO, "<<", startLine, startCol, start);
                }
                if (next == ':') {
                    advance(2);
                    return tok(TokenType.ARGO, "<:", startLine, startCol, start);
                }
                if (next == '~') {
                    advance(2);
                    return tok(TokenType.ASSIGN, "<~", startLine, startCol, start);
                }
                if (next == '=') {
                    if (peekAt(2) == '>') {
                        advance(3);
                        return tok(TokenType.SWAP, "<=>", startLine, startCol, start);
                    }
                    advance(2);
                    return tok(TokenType.LE, "<=", startLine, startCol, start);
                }
                advance();
                return tok(TokenType.LT, "<", startLine, startCol, start);
            }
            case '>' -> {
                char next = peekAt(1);
                if (next == '>') {
                    advance(2);
                    return tok(TokenType.BLKC, ">>", startLine, startCol, start);
                }
                if (next == '=') {
                    advance(2);
                    return tok(TokenType.GE, ">=", startLine, startCol, start);
                }
                advance();
                return tok(TokenType.GT, ">", startLine, startCol, start);
            }
            case ':' -> {
                char next = peekAt(1);
                if (next == ':') {
                    advance(2);
                    return tok(TokenType.COND, "::", startLine, startCol, start);
                }
                if (next == '>') {
                    advance(2);
                    return tok(TokenType.ARGC, ":>", startLine, startCol, start);
                }
                advance();
                diagnostics.error(
                        Diagnostic.Kind.LEXICAL,
                        startLine,
                        startCol,
                        1,
                        "Unexpected character ':' (expected '::' or ':>')",
                        "Skipped lone ':'"
                );
                return null;
            }
            case '-' -> {
                if (peekAt(1) == '>') {
                    advance(2);
                    return tok(TokenType.ARROW, "->", startLine, startCol, start);
                }
                advance();
                return tok(TokenType.MINUS, "-", startLine, startCol, start);
            }
            case '=' -> {
                if (peekAt(1) == '=') {
                    advance(2);
                    return tok(TokenType.EQ, "==", startLine, startCol, start);
                }
                advance();
                diagnostics.error(
                        Diagnostic.Kind.LEXICAL,
                        startLine,
                        startCol,
                        1,
                        "Unexpected '='; assignment in SlayLang is '<~'",
                        "Skipped lone '='"
                );
                return null;
            }
            case '!' -> {
                if (peekAt(1) == '=') {
                    advance(2);
                    return tok(TokenType.NE, "!=", startLine, startCol, start);
                }
                advance();
                return tok(TokenType.NOT, "!", startLine, startCol, start);
            }
            case '&' -> {
                if (peekAt(1) == '&') {
                    advance(2);
                    return tok(TokenType.AND, "&&", startLine, startCol, start);
                }
                advance();
                diagnostics.error(
                        Diagnostic.Kind.LEXICAL,
                        startLine,
                        startCol,
                        1,
                        "Unexpected character '&' (logical AND is '&&')",
                        "Skipped lone '&'"
                );
                return null;
            }
            case '|' -> {
                if (peekAt(1) == '|') {
                    advance(2);
                    return tok(TokenType.OR, "||", startLine, startCol, start);
                }
                advance();
                diagnostics.error(
                        Diagnostic.Kind.LEXICAL,
                        startLine,
                        startCol,
                        1,
                        "Unexpected character '|' (logical OR is '||')",
                        "Skipped lone '|'"
                );
                return null;
            }
            case '[' -> {
                advance();
                return tok(TokenType.LBR, "[", startLine, startCol, start);
            }
            case ']' -> {
                advance();
                return tok(TokenType.RBR, "]", startLine, startCol, start);
            }
            case '~' -> {
                advance();
                return tok(TokenType.SEP, "~", startLine, startCol, start);
            }
            case '+' -> {
                advance();
                return tok(TokenType.PLUS, "+", startLine, startCol, start);
            }
            case '*' -> {
                advance();
                return tok(TokenType.STAR, "*", startLine, startCol, start);
            }
            case '/' -> {
                advance();
                return tok(TokenType.SLASH, "/", startLine, startCol, start);
            }
            case '%' -> {
                advance();
                return tok(TokenType.PCT, "%", startLine, startCol, start);
            }
            default -> {
                advance();
                diagnostics.error(
                        Diagnostic.Kind.LEXICAL,
                        startLine,
                        startCol,
                        1,
                        "Illegal character '" + c + "'",
                        "Skipped illegal character '" + c + "'"
                );
                return null;
            }
        }
    }

    private Token tok(TokenType type, String lexeme, int startLine, int startCol, int start) {
        return new Token(type, lexeme, lexeme, startLine, startCol, start, pos, false);
    }

    private char peek() {
        return pos < source.length() ? source.charAt(pos) : '\0';
    }

    private char peekAt(int offset) {
        int idx = pos + offset;
        return idx < source.length() ? source.charAt(idx) : '\0';
    }

    private void advance() {
        pos++;
        column++;
    }

    private void advance(int count) {
        pos += count;
        column += count;
    }

    private static boolean isLetter(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_';
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isLetterOrDigit(char c) {
        return isLetter(c) || isDigit(c);
    }
}
