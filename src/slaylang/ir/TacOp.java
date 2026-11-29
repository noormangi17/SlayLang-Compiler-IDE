package slaylang.ir;

/**
 * Three-Address Code (TAC) instruction opcodes (Report Section 5.1 & Appendix E.4).
 */
public enum TacOp {
    ASSIGN,
    ADD,
    SUB,
    MUL,
    DIV,
    MOD,
    NEG,
    NOT,
    LT,
    GT,
    LE,
    GE,
    EQ,
    NE,
    I2F,
    S2I,
    S2F,
    LABEL,
    GOTO,
    IF_TRUE,
    IF_FALSE,
    PARAM,
    CALL,
    FUNC,
    RECV,
    RETURN,
    ENDFUNC,
    MAIN_LABEL,
    PRINT,
    WRITE,
    NEWLINE,
    INPUT
}
