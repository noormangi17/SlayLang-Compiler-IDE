package slaylang.grammar;

/**
 * Explicit semantic/TAC action symbol pushed onto the LL(1) parser stack (L-attributed SDT, Sections 5.2, 6.3, E.4).
 */
public enum ActionSymbol implements GrammarSymbol {
    ACT_ENTER_BLOCK("enterBlock"),
    ACT_EXIT_BLOCK("exitBlock"),

    ACT_VAR_DECL_SAVE("varDeclSave"),
    ACT_INIT_CHECK("initCheck"),
    ACT_INIT_DEFAULT("initDefault"),

    ACT_ASSIGN_TAIL_INIT("assignTailInit"),
    ACT_ASSIGN_CHECK("assignCheck"),
    ACT_CALL_STMT("callStmt"),
    ACT_SWAP_STMT("swapStmt"),

    ACT_ARGS_EMPTY("argsEmpty"),
    ACT_ARG_APPEND("argAppend"),

    ACT_PRINT_FIRST("printFirst"),
    ACT_PRINT_ITEM("printItem"),
    ACT_PRINT_END("printEnd"),

    ACT_IF_COND("ifCond"),
    ACT_ELSE_START("elseStart"),
    ACT_IF_END_WITH_ELSE("ifEndWithElse"),
    ACT_IF_END_NO_ELSE("ifEndNoElse"),

    ACT_WHILE_BEGIN("whileBegin"),
    ACT_WHILE_COND("whileCond"),
    ACT_WHILE_END("whileEnd"),
    ACT_FOR_ENTER("forEnter"),
    ACT_FOR_COND_BEGIN("forCondBegin"),
    ACT_FOR_COND_CHECK("forCondCheck"),
    ACT_FOR_UPDATE_CHECK("forUpdateCheck"),
    ACT_FOR_UPDATE_END("forUpdateEnd"),
    ACT_FOR_END("forEnd"),
    ACT_FOR_INIT_ASSIGN("forInitAssign"),

    ACT_RETURN_EXPR("returnExpr"),
    ACT_RETURN_VOID("returnVoid"),
    ACT_BREAK_STMT("breakStmt"),
    ACT_CONTINUE_STMT("continueStmt"),

    ACT_FUNC_HEADER_DONE("funcHeaderDone"),
    ACT_FUNC_END("funcEnd"),
    ACT_FUNC_PARAM("funcParam"),

    ACT_OR_MID("orMid"),
    ACT_OR_END("orEnd"),
    ACT_AND_MID("andMid"),
    ACT_AND_END("andEnd"),
    ACT_PASS_SYNTH("passSynth"),
    ACT_EQ_END("eqEnd"),
    ACT_REL_END("relEnd"),
    ACT_ADD_END("addEnd"),
    ACT_MUL_END("mulEnd"),
    ACT_UNARY_NOT("unaryNot"),
    ACT_UNARY_NEG("unaryNeg"),
    ACT_PRIMARY_ID_TAIL("primaryIdTail"),
    ACT_PRIMARY_INT("primaryInt"),
    ACT_PRIMARY_DEC("primaryDec"),
    ACT_PRIMARY_STR("primaryStr"),
    ACT_PRIMARY_SLAY("primarySlay"),
    ACT_PRIMARY_FLOP("primaryFlop"),
    ACT_PRIMARY_GHOSTED("primaryGhosted"),
    ACT_PRIMARY_TEA_TIME("primaryTeaTime"),
    ACT_CALL_TAIL_CALL("callTailCall"),
    ACT_CALL_TAIL_VAR("callTailVar"),
    ACT_TO_VIBE("toVibe"),
    ACT_TO_DECIMAL("toDecimal"),
    ACT_PROMPT_EXPR("promptExpr"),
    ACT_PROMPT_EMPTY("promptEmpty");

    private final String label;

    ActionSymbol(String label) {
        this.label = label;
    }

    @Override
    public String symbolText() {
        return "{" + label + "}";
    }
}
