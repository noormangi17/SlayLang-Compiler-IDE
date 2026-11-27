import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lexical Analyzer (Scanner) for SlayLang.
 * Implements maximal munch, 20-keyword lookup, 2-character lookahead for '<=>',
 * single-line '##' comment skipping, and single-pass lexical error recovery
 * with Gen-Z styled diagnostics.
 */
public class Lexer {

    /**
     * Represents a lexical error or warning with Gen-Z diagnostic and recovery note.
     */
    public static class LexicalError {
        private final int line;
        private final int column;
        private final String message;
        private final String recoveryStrategy;

        public LexicalError(int line, int column, String message, String recoveryStrategy) {
            this.line = line;
            this.column = column;
            this.message = message;
            this.recoveryStrategy = recoveryStrategy;
        }

        public int getLine() { return line; }
        public int getColumn() { return column; }
        public String getMessage() { return message; }
        public String getRecoveryStrategy() { return recoveryStrategy; }
    }

    private static final Map<String, TokenType> KEYWORDS = new HashMap<>();
    static {
        KEYWORDS.put("vibe", TokenType.KW_VIBE);
        KEYWORDS.put("tea", TokenType.KW_TEA);
        KEYWORDS.put("decimal", TokenType.KW_DECIMAL);
        KEYWORDS.put("mood", TokenType.KW_MOOD);
        KEYWORDS.put("spill", TokenType.KW_SPILL);
        KEYWORDS.put("tea_time", TokenType.KW_TEA_TIME);
        KEYWORDS.put("to_vibe", TokenType.KW_TO_VIBE);
        KEYWORDS.put("to_decimal", TokenType.KW_TO_DECIMAL);
        KEYWORDS.put("clock", TokenType.KW_CLOCK);
        KEYWORDS.put("plot_twist", TokenType.KW_PLOT_TWIST);
        KEYWORDS.put("era", TokenType.KW_ERA);
        KEYWORDS.put("main_character", TokenType.KW_MAIN_CHARACTER);
        KEYWORDS.put("im_out", TokenType.KW_IM_OUT);
        KEYWORDS.put("keep_sliding", TokenType.KW_KEEP_SLIDING);
        KEYWORDS.put("periodt", TokenType.KW_PERIODT);
        KEYWORDS.put("bestie", TokenType.KW_BESTIE);
        KEYWORDS.put("slay", TokenType.KW_SLAY);
        KEYWORDS.put("flop", TokenType.KW_FLOP);
        KEYWORDS.put("ghosted", TokenType.KW_GHOSTED);
        KEYWORDS.put("nfs", TokenType.KW_NFS);
    }

    private final String source;
    private final int length;
    private final List<Token> tokens = new ArrayList<>();
    private final List<LexicalError> errors = new ArrayList<>();

    private int pos = 0;
    private int line = 1;
    private int col = 1;

    public Lexer(String source) {
        this.source = source == null ? "" : source;
        this.length = this.source.length();
    }

    /**
     * Scans the entire source string in a single pass, collecting all tokens
     * and lexical diagnostics.
     */
    public List<Token> tokenize() {
        tokens.clear();
        errors.clear();
        pos = 0;
        line = 1;
        col = 1;

        while (!isAtEnd()) {
            char c = peek(0);

            // Skip whitespace
            if (c == ' ' || c == '\t' || c == '\r' || c == '\n') {
                advance();
                continue;
            }

            // Skip comments: ## to end of line
            if (c == '#' && peek(1) == '#') {
                while (!isAtEnd() && peek(0) != '\n') {
                    advance();
                }
                continue;
            }

            int startLine = line;
            int startCol = col;

            // Identifiers and Reserved Words (Maximal Munch + Keyword Table)
            if (isIdentStart(c)) {
                scanIdentifierOrKeyword(startLine, startCol);
                continue;
            }

            // Integer and Decimal Literals
            if (isDigit(c)) {
                scanNumber(startLine, startCol);
                continue;
            }

            // String Literals
            if (c == '"') {
                scanString(startLine, startCol);
                continue;
            }

            // Operators and Delimiters
            scanOperatorOrDelimiter(startLine, startCol);
        }

        tokens.add(new Token(TokenType.EOF, "$", line, col));
        return Collections.unmodifiableList(tokens);
    }

    public List<Token> getTokens() {
        return Collections.unmodifiableList(tokens);
    }

    public List<LexicalError> getErrors() {
        return Collections.unmodifiableList(errors);
    }

    public boolean hasErrors() {
        return !errors.isEmpty();
    }

    private void scanIdentifierOrKeyword(int startLine, int startCol) {
        StringBuilder sb = new StringBuilder();
        while (!isAtEnd() && isIdentPart(peek(0))) {
            sb.append(advance());
        }
        String lexeme = sb.toString();
        TokenType kw = KEYWORDS.get(lexeme);
        if (kw != null) {
            tokens.add(new Token(kw, lexeme, startLine, startCol));
        } else {
            tokens.add(new Token(TokenType.ID, lexeme, startLine, startCol));
        }
    }

    private void scanNumber(int startLine, int startCol) {
        StringBuilder sb = new StringBuilder();
        while (!isAtEnd() && isDigit(peek(0))) {
            sb.append(advance());
        }

        if (peek(0) == '.') {
            if (isDigit(peek(1))) {
                sb.append(advance()); // '.'
                while (!isAtEnd() && isDigit(peek(0))) {
                    sb.append(advance());
                }
                tokens.add(new Token(TokenType.DEC_LIT, sb.toString(), startLine, startCol));
            } else {
                // Malformed decimal (e.g., 3.) — report and recover as 3.0
                String intPart = sb.toString();
                advance(); // consume '.'
                String recovered = intPart + ".0";
                errors.add(new LexicalError(
                        startLine,
                        startCol,
                        String.format("Half-baked decimal (Line %d, Col %d): '%s.' needs digits after the dot!",
                                startLine, startCol, intPart),
                        String.format("Recovered as '%s'", recovered)
                ));
                tokens.add(new Token(TokenType.DEC_LIT, recovered, startLine, startCol));
            }
        } else {
            tokens.add(new Token(TokenType.INT_LIT, sb.toString(), startLine, startCol));
        }
    }

    private void scanString(int startLine, int startCol) {
        StringBuilder sb = new StringBuilder();
        sb.append(advance()); // opening '"'
        boolean closed = false;

        while (!isAtEnd()) {
            char ch = peek(0);
            if (ch == '\n' || ch == '\r') {
                break;
            }
            if (ch == '"') {
                sb.append(advance());
                closed = true;
                break;
            }
            if (ch == '\\') {
                char next = peek(1);
                if (next == 'n' || next == 't' || next == '"' || next == '\\') {
                    sb.append(advance()); // '\'
                    sb.append(advance()); // escape char
                    continue;
                } else if (next == '\n' || next == '\r' || next == '\0') {
                    sb.append(advance());
                    break;
                }
            }
            sb.append(advance());
        }

        if (!closed) {
            errors.add(new LexicalError(
                    startLine,
                    startCol,
                    String.format("Left on read (Line %d, Col %d): Unterminated string literal — close your quotes before EOL!",
                            startLine, startCol),
                    "Scanner closed string at EOL"
            ));
            sb.append('"');
        }

        tokens.add(new Token(TokenType.STR_LIT, sb.toString(), startLine, startCol));
    }

    private void scanOperatorOrDelimiter(int startLine, int startCol) {
        char c = advance();
        switch (c) {
            case '<':
                if (peek(0) == '<') {
                    advance();
                    tokens.add(new Token(TokenType.BLKO, "<<", startLine, startCol));
                } else if (peek(0) == '~') {
                    advance();
                    tokens.add(new Token(TokenType.ASSIGN, "<~", startLine, startCol));
                } else if (peek(0) == ':') {
                    advance();
                    tokens.add(new Token(TokenType.ARGO, "<:", startLine, startCol));
                } else if (peek(0) == '=') {
                    // Two-character lookahead after '<': if '=>' then SWAP ('<=>'), else LE ('<=')
                    if (peek(1) == '>') {
                        advance(); // '='
                        advance(); // '>'
                        tokens.add(new Token(TokenType.SWAP, "<=>", startLine, startCol));
                    } else {
                        advance(); // '='
                        tokens.add(new Token(TokenType.LE, "<=", startLine, startCol));
                    }
                } else {
                    tokens.add(new Token(TokenType.LT, "<", startLine, startCol));
                }
                break;

            case '>':
                if (peek(0) == '>') {
                    advance();
                    tokens.add(new Token(TokenType.BLKC, ">>", startLine, startCol));
                } else if (peek(0) == '=') {
                    advance();
                    tokens.add(new Token(TokenType.GE, ">=", startLine, startCol));
                } else {
                    tokens.add(new Token(TokenType.GT, ">", startLine, startCol));
                }
                break;

            case ':':
                if (peek(0) == ':') {
                    advance();
                    tokens.add(new Token(TokenType.COND, "::", startLine, startCol));
                } else if (peek(0) == '>') {
                    advance();
                    tokens.add(new Token(TokenType.ARGC, ":>", startLine, startCol));
                } else {
                    reportSusCharacter(c, startLine, startCol);
                }
                break;

            case '-':
                if (peek(0) == '>') {
                    advance();
                    tokens.add(new Token(TokenType.ARROW, "->", startLine, startCol));
                } else {
                    tokens.add(new Token(TokenType.MINUS, "-", startLine, startCol));
                }
                break;

            case '=':
                if (peek(0) == '=') {
                    advance();
                    tokens.add(new Token(TokenType.EQ, "==", startLine, startCol));
                } else {
                    errors.add(new LexicalError(
                            startLine,
                            startCol,
                            String.format("Major Ick (Line %d, Col %d): '=' is not giving. Assignment in SlayLang is '<~', bestie!",
                                    startLine, startCol),
                            "Scanner skipped '='"
                    ));
                }
                break;

            case '!':
                if (peek(0) == '=') {
                    advance();
                    tokens.add(new Token(TokenType.NE, "!=", startLine, startCol));
                } else {
                    tokens.add(new Token(TokenType.NOT, "!", startLine, startCol));
                }
                break;

            case '&':
                if (peek(0) == '&') {
                    advance();
                    tokens.add(new Token(TokenType.AND, "&&", startLine, startCol));
                } else {
                    reportSusCharacter(c, startLine, startCol);
                }
                break;

            case '|':
                if (peek(0) == '|') {
                    advance();
                    tokens.add(new Token(TokenType.OR, "||", startLine, startCol));
                } else {
                    reportSusCharacter(c, startLine, startCol);
                }
                break;

            case '[':
                tokens.add(new Token(TokenType.LBR, "[", startLine, startCol));
                break;
            case ']':
                tokens.add(new Token(TokenType.RBR, "]", startLine, startCol));
                break;
            case '~':
                tokens.add(new Token(TokenType.SEP, "~", startLine, startCol));
                break;
            case '+':
                tokens.add(new Token(TokenType.PLUS, "+", startLine, startCol));
                break;
            case '*':
                tokens.add(new Token(TokenType.STAR, "*", startLine, startCol));
                break;
            case '/':
                tokens.add(new Token(TokenType.SLASH, "/", startLine, startCol));
                break;
            case '%':
                tokens.add(new Token(TokenType.PCT, "%", startLine, startCol));
                break;

            default:
                reportSusCharacter(c, startLine, startCol);
                break;
        }
    }

    private void reportSusCharacter(char ch, int startLine, int startCol) {
        errors.add(new LexicalError(
                startLine,
                startCol,
                String.format("Sus character '%s' (Line %d, Col %d): Not on the SlayLang guest list!",
                        ch, startLine, startCol),
                String.format("Scanner skipped '%s'", ch)
        ));
    }

    private boolean isAtEnd() {
        return pos >= length;
    }

    private char peek(int offset) {
        int idx = pos + offset;
        if (idx >= length) return '\0';
        return source.charAt(idx);
    }

    private char advance() {
        char ch = source.charAt(pos++);
        if (ch == '\n') {
            line++;
            col = 1;
        } else {
            col++;
        }
        return ch;
    }

    private static boolean isIdentStart(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_';
    }

    private static boolean isIdentPart(char c) {
        return isIdentStart(c) || isDigit(c);
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }
}
