package slaylang.lexer;

import java.util.Map;

/**
 * Lexical token types defined in SlayLang Report Section 2.1 and Appendix E.2.
 * Includes all 20 reserved keywords, literals, operators, delimiters, and EOF.
 */
public enum TokenType {
    // 20 Reserved keywords
    VIBE("vibe", true),
    TEA("tea", true),
    DECIMAL("decimal", true),
    MOOD("mood", true),
    SPILL("spill", true),
    TEA_TIME("tea_time", true),
    TO_VIBE("to_vibe", true),
    TO_DECIMAL("to_decimal", true),
    CLOCK("clock", true),
    PLOT_TWIST("plot_twist", true),
    ERA("era", true),
    MAIN_CHARACTER("main_character", true),
    IM_OUT("im_out", true),
    KEEP_SLIDING("keep_sliding", true),
    PERIODT("periodt", true),
    BESTIE("bestie", true),
    SLAY("slay", true),
    FLOP("flop", true),
    GHOSTED("ghosted", true),
    NFS("nfs", true),

    // Identifiers and literals
    ID("ID", false),
    INT_LIT("INT_LIT", false),
    DEC_LIT("DEC_LIT", false),
    STR_LIT("STR_LIT", false),

    // Delimiters and special operators
    BLKO("<<", false),
    BLKC(">>", false),
    COND("::", false),
    ARGO("<:", false),
    ARGC(":>", false),
    LBR("[", false),
    RBR("]", false),
    ASSIGN("<~", false),
    SWAP("<=>", false),
    SEP("~", false),
    ARROW("->", false),

    // Relational, logical, and arithmetic operators
    LT("<", false),
    GT(">", false),
    LE("<=", false),
    GE(">=", false),
    EQ("==", false),
    NE("!=", false),
    AND("&&", false),
    OR("||", false),
    NOT("!", false),
    PLUS("+", false),
    MINUS("-", false),
    STAR("*", false),
    SLASH("/", false),
    PCT("%", false),

    // End of input sentinel
    EOF("$", false);

    private static final Map<String, TokenType> KEYWORDS = Map.ofEntries(
            Map.entry("vibe", VIBE),
            Map.entry("tea", TEA),
            Map.entry("decimal", DECIMAL),
            Map.entry("mood", MOOD),
            Map.entry("spill", SPILL),
            Map.entry("tea_time", TEA_TIME),
            Map.entry("to_vibe", TO_VIBE),
            Map.entry("to_decimal", TO_DECIMAL),
            Map.entry("clock", CLOCK),
            Map.entry("plot_twist", PLOT_TWIST),
            Map.entry("era", ERA),
            Map.entry("main_character", MAIN_CHARACTER),
            Map.entry("im_out", IM_OUT),
            Map.entry("keep_sliding", KEEP_SLIDING),
            Map.entry("periodt", PERIODT),
            Map.entry("bestie", BESTIE),
            Map.entry("slay", SLAY),
            Map.entry("flop", FLOP),
            Map.entry("ghosted", GHOSTED),
            Map.entry("nfs", NFS)
    );

    private final String representation;
    private final boolean keyword;

    TokenType(String representation, boolean keyword) {
        this.representation = representation;
        this.keyword = keyword;
    }

    public String representation() {
        return representation;
    }

    public boolean isKeyword() {
        return keyword;
    }

    /** Human-readable token category shown in the Lexical Analysis phase inspector. */
    public String category() {
        return switch (this) {
            case VIBE, TEA, DECIMAL, MOOD -> "DataType Keyword";
            case CLOCK, PLOT_TWIST, ERA, MAIN_CHARACTER, IM_OUT, KEEP_SLIDING, PERIODT -> "Control Keyword";
            case BESTIE -> "Function Keyword";
            case SPILL, TEA_TIME, TO_VIBE, TO_DECIMAL -> "I/O & Cast Keyword";
            case SLAY, FLOP -> "Boolean Literal";
            case GHOSTED -> "Null String Literal";
            case NFS -> "Statement Terminator";
            case ID -> "Identifier";
            case INT_LIT -> "Integer Literal";
            case DEC_LIT -> "Decimal Literal";
            case STR_LIT -> "String Literal";
            case ASSIGN -> "Assignment";
            case SWAP -> "Swap Operator";
            case BLKO, BLKC, COND, ARGO, ARGC, LBR, RBR, SEP, ARROW -> "Delimiter";
            case PLUS, MINUS, STAR, SLASH, PCT -> "Arithmetic Op";
            case LT, GT, LE, GE, EQ, NE -> "Relational Op";
            case AND, OR, NOT -> "Logical Op";
            case EOF -> "End of Input";
        };
    }

    public static TokenType lookupKeyword(String lexeme) {
        return KEYWORDS.getOrDefault(lexeme, ID);
    }

    public static Map<String, TokenType> keywords() {
        return KEYWORDS;
    }
}
