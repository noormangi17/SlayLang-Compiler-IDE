/**
 * Enumeration of all SlayLang token types across reserved words,
 * delimiters, operators, literals, identifiers, and EOF.
 */
public enum TokenType {
    // 20 Reserved Words
    KW_VIBE("vibe", "Keyword (Type)"),
    KW_TEA("tea", "Keyword (Type)"),
    KW_DECIMAL("decimal", "Keyword (Type)"),
    KW_MOOD("mood", "Keyword (Type)"),
    KW_SPILL("spill", "Keyword (I/O)"),
    KW_TEA_TIME("tea_time", "Keyword (I/O)"),
    KW_TO_VIBE("to_vibe", "Keyword (Cast)"),
    KW_TO_DECIMAL("to_decimal", "Keyword (Cast)"),
    KW_CLOCK("clock", "Keyword (Control)"),
    KW_PLOT_TWIST("plot_twist", "Keyword (Control)"),
    KW_ERA("era", "Keyword (Loop)"),
    KW_MAIN_CHARACTER("main_character", "Keyword (Loop)"),
    KW_IM_OUT("im_out", "Keyword (Jump)"),
    KW_KEEP_SLIDING("keep_sliding", "Keyword (Jump)"),
    KW_PERIODT("periodt", "Keyword (Jump)"),
    KW_BESTIE("bestie", "Keyword (Function)"),
    KW_SLAY("slay", "Keyword (Literal)"),
    KW_FLOP("flop", "Keyword (Literal)"),
    KW_GHOSTED("ghosted", "Keyword (Literal)"),
    KW_NFS("nfs", "Keyword (Terminator)"),

    // Delimiters & Special Symbols
    BLKO("<<", "Delimiter"),
    BLKC(">>", "Delimiter"),
    COND("::", "Delimiter"),
    ARGO("<:", "Delimiter"),
    ARGC(":>", "Delimiter"),
    LBR("[", "Delimiter"),
    RBR("]", "Delimiter"),
    ASSIGN("<~", "Delimiter"),
    SWAP("<=>", "Delimiter"),
    SEP("~", "Delimiter"),
    ARROW("->", "Delimiter"),

    // Relational & Equality Operators
    LT("<", "Operator (Relational)"),
    GT(">", "Operator (Relational)"),
    LE("<=", "Operator (Relational)"),
    GE(">=", "Operator (Relational)"),
    EQ("==", "Operator (Equality)"),
    NE("!=", "Operator (Equality)"),

    // Logical Operators
    AND("&&", "Operator (Logical)"),
    OR("||", "Operator (Logical)"),
    NOT("!", "Operator (Logical)"),

    // Arithmetic Operators
    PLUS("+", "Operator (Arithmetic)"),
    MINUS("-", "Operator (Arithmetic)"),
    STAR("*", "Operator (Arithmetic)"),
    SLASH("/", "Operator (Arithmetic)"),
    PCT("%", "Operator (Arithmetic)"),

    // Identifiers & Literals
    ID("ID", "Identifier"),
    INT_LIT("INT_LIT", "Literal (Integer)"),
    DEC_LIT("DEC_LIT", "Literal (Decimal)"),
    STR_LIT("STR_LIT", "Literal (String)"),

    // End of Input
    EOF("$", "EOF");

    private final String displayLexeme;
    private final String category;

    TokenType(String displayLexeme, String category) {
        this.displayLexeme = displayLexeme;
        this.category = category;
    }

    public String getDisplayLexeme() {
        return displayLexeme;
    }

    public String getCategory() {
        return category;
    }
}
