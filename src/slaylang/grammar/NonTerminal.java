package slaylang.grammar;

/**
 * All 44 non-terminal symbols in the SlayLang LL(1) grammar (Section 3.1 & Appendix E.2).
 */
public enum NonTerminal implements GrammarSymbol {
    PROGRAM("Program"),
    STMT_LIST("StmtList"),
    STATEMENT("Statement"),
    BLOCK("Block"),
    VAR_DECL("VarDecl"),
    INIT_OPT("InitOpt"),
    TYPE("Type"),
    ASSIGN_OR_CALL("AssignOrCall"),
    ASSIGN_TAIL("AssignTail"),
    ARGS_OPT("ArgsOpt"),
    ARG_LIST("ArgList"),
    ARG_TAIL("ArgTail"),
    OUTPUT_STMT("OutputStmt"),
    IF_STMT("IfStmt"),
    ELSE_OPT("ElseOpt"),
    WHILE_LOOP("WhileLoop"),
    FOR_LOOP("ForLoop"),
    FOR_INIT("ForInit"),
    FOR_UPDATE("ForUpdate"),
    JUMP_STMT("JumpStmt"),
    RETURN_VAL("ReturnVal"),
    FUNC_DEF("FuncDef"),
    RET_TYPE_OPT("RetTypeOpt"),
    PARAMS_OPT("ParamsOpt"),
    PARAM_LIST("ParamList"),
    PARAM_TAIL("ParamTail"),
    EXPR("Expr"),
    OR_EXPR("OrExpr"),
    OR_TAIL("OrTail"),
    AND_EXPR("AndExpr"),
    AND_TAIL("AndTail"),
    EQ_EXPR("EqExpr"),
    EQ_TAIL("EqTail"),
    REL_EXPR("RelExpr"),
    REL_TAIL("RelTail"),
    ADD_EXPR("AddExpr"),
    ADD_TAIL("AddTail"),
    MUL_EXPR("MulExpr"),
    MUL_TAIL("MulTail"),
    UNARY("Unary"),
    PRIMARY("Primary"),
    CALL_TAIL("CallTail"),
    PRINT_TAIL("PrintTail"),
    PROMPT_OPT("PromptOpt");

    private final String displayName;

    NonTerminal(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    @Override
    public String symbolText() {
        return "<" + displayName + ">";
    }
}
