package slaylang.grammar;

import slaylang.lexer.TokenType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static slaylang.grammar.ActionSymbol.*;
import static slaylang.grammar.NonTerminal.*;

/**
 * Exact 97-production LL(1) grammar for SlayLang (Report Section 3.1 and Appendix E.2).
 */
public final class SlayGrammar {
    private static final SlayGrammar INSTANCE = new SlayGrammar();

    private final List<Production> productions;
    private final Map<NonTerminal, List<Production>> byLhs;
    private final EnumMap<TokenType, TerminalSymbol> terminals = new EnumMap<>(TokenType.class);

    private SlayGrammar() {
        for (TokenType t : TokenType.values()) {
            terminals.put(t, new TerminalSymbol(t));
        }

        List<Production> list = new ArrayList<>(97);

        // 1 - 3: Program and StmtList
        p(list, 1, PROGRAM, STMT_LIST);
        p(list, 2, STMT_LIST, STATEMENT, STMT_LIST);
        p(list, 3, STMT_LIST);

        // 4 - 13: Statement and Block
        p(list, 4, STATEMENT, VAR_DECL, t(TokenType.NFS));
        p(list, 5, STATEMENT, OUTPUT_STMT);
        p(list, 6, STATEMENT, ASSIGN_OR_CALL);
        p(list, 7, STATEMENT, IF_STMT);
        p(list, 8, STATEMENT, WHILE_LOOP);
        p(list, 9, STATEMENT, FOR_LOOP);
        p(list, 10, STATEMENT, FUNC_DEF);
        p(list, 11, STATEMENT, JUMP_STMT);
        p(list, 12, STATEMENT, BLOCK);
        p(list, 13, BLOCK, t(TokenType.BLKO), ACT_ENTER_BLOCK, STMT_LIST, ACT_EXIT_BLOCK, t(TokenType.BLKC));

        // 14 - 20: VarDecl, InitOpt, Type
        p(list, 14, VAR_DECL, TYPE, t(TokenType.ID), ACT_VAR_DECL_SAVE, INIT_OPT);
        p(list, 15, INIT_OPT, t(TokenType.ASSIGN), EXPR, ACT_INIT_CHECK);
        p(list, 16, INIT_OPT, ACT_INIT_DEFAULT);
        p(list, 17, TYPE, t(TokenType.VIBE), ACT_PASS_SYNTH);
        p(list, 18, TYPE, t(TokenType.TEA), ACT_PASS_SYNTH);
        p(list, 19, TYPE, t(TokenType.DECIMAL), ACT_PASS_SYNTH);
        p(list, 20, TYPE, t(TokenType.MOOD), ACT_PASS_SYNTH);

        // 21 - 24: AssignOrCall and AssignTail
        p(list, 21, ASSIGN_OR_CALL, t(TokenType.ID), ACT_ASSIGN_TAIL_INIT, ASSIGN_TAIL);
        p(list, 22, ASSIGN_TAIL, t(TokenType.ASSIGN), EXPR, ACT_ASSIGN_CHECK, t(TokenType.NFS));
        p(list, 23, ASSIGN_TAIL, t(TokenType.ARGO), ARGS_OPT, t(TokenType.ARGC), ACT_CALL_STMT, t(TokenType.NFS));
        p(list, 24, ASSIGN_TAIL, t(TokenType.SWAP), t(TokenType.ID), ACT_SWAP_STMT, t(TokenType.NFS));

        // 25 - 29: Arguments
        p(list, 25, ARGS_OPT, ARG_LIST, ACT_PASS_SYNTH);
        p(list, 26, ARGS_OPT, ACT_ARGS_EMPTY);
        p(list, 27, ARG_LIST, EXPR, ACT_ARG_APPEND, ARG_TAIL, ACT_PASS_SYNTH);
        p(list, 28, ARG_TAIL, t(TokenType.SEP), EXPR, ACT_ARG_APPEND, ARG_TAIL, ACT_PASS_SYNTH);
        p(list, 29, ARG_TAIL, ACT_PASS_SYNTH);

        // 30: OutputStmt (Extension E.2)
        p(list, 30, OUTPUT_STMT, t(TokenType.SPILL), t(TokenType.COND), EXPR, ACT_PRINT_FIRST, PRINT_TAIL, ACT_PRINT_END, t(TokenType.COND), t(TokenType.NFS));

        // 31 - 33: IfStmt and ElseOpt
        p(list, 31, IF_STMT, t(TokenType.CLOCK), t(TokenType.COND), EXPR, t(TokenType.COND), ACT_IF_COND, BLOCK, ELSE_OPT);
        p(list, 32, ELSE_OPT, t(TokenType.PLOT_TWIST), ACT_ELSE_START, BLOCK, ACT_IF_END_WITH_ELSE);
        p(list, 33, ELSE_OPT, ACT_IF_END_NO_ELSE);

        // 34 - 38: Loops
        p(list, 34, WHILE_LOOP, t(TokenType.ERA), t(TokenType.COND), ACT_WHILE_BEGIN, EXPR, t(TokenType.COND), ACT_WHILE_COND, BLOCK, ACT_WHILE_END);
        p(list, 35, FOR_LOOP, t(TokenType.MAIN_CHARACTER), t(TokenType.COND), ACT_FOR_ENTER, FOR_INIT, t(TokenType.SEP), ACT_FOR_COND_BEGIN, EXPR, t(TokenType.SEP), ACT_FOR_COND_CHECK, FOR_UPDATE, t(TokenType.COND), ACT_FOR_UPDATE_END, BLOCK, ACT_FOR_END);
        p(list, 36, FOR_INIT, VAR_DECL);
        p(list, 37, FOR_INIT, t(TokenType.ID), t(TokenType.ASSIGN), EXPR, ACT_FOR_INIT_ASSIGN);
        p(list, 38, FOR_UPDATE, t(TokenType.ID), t(TokenType.ASSIGN), EXPR, ACT_FOR_UPDATE_CHECK);

        // 39 - 43: Jumps
        p(list, 39, JUMP_STMT, t(TokenType.PERIODT), RETURN_VAL, t(TokenType.NFS));
        p(list, 40, JUMP_STMT, t(TokenType.IM_OUT), ACT_BREAK_STMT, t(TokenType.NFS));
        p(list, 41, JUMP_STMT, t(TokenType.KEEP_SLIDING), ACT_CONTINUE_STMT, t(TokenType.NFS));
        p(list, 42, RETURN_VAL, EXPR, ACT_RETURN_EXPR);
        p(list, 43, RETURN_VAL, ACT_RETURN_VOID);

        // 44 - 51: Function definitions and parameters
        p(list, 44, FUNC_DEF, t(TokenType.BESTIE), t(TokenType.ID), t(TokenType.ARGO), PARAMS_OPT, t(TokenType.ARGC), RET_TYPE_OPT, ACT_FUNC_HEADER_DONE, BLOCK, ACT_FUNC_END);
        p(list, 45, RET_TYPE_OPT, t(TokenType.ARROW), TYPE, ACT_PASS_SYNTH);
        p(list, 46, RET_TYPE_OPT, ACT_PASS_SYNTH);
        p(list, 47, PARAMS_OPT, PARAM_LIST, ACT_PASS_SYNTH);
        p(list, 48, PARAMS_OPT, ACT_ARGS_EMPTY);
        p(list, 49, PARAM_LIST, TYPE, t(TokenType.ID), ACT_FUNC_PARAM, PARAM_TAIL, ACT_PASS_SYNTH);
        p(list, 50, PARAM_TAIL, t(TokenType.SEP), TYPE, t(TokenType.ID), ACT_FUNC_PARAM, PARAM_TAIL, ACT_PASS_SYNTH);
        p(list, 51, PARAM_TAIL, ACT_PASS_SYNTH);

        // 52 - 58: Boolean expressions
        p(list, 52, EXPR, OR_EXPR, ACT_PASS_SYNTH);
        p(list, 53, OR_EXPR, AND_EXPR, ACT_PASS_SYNTH, OR_TAIL, ACT_OR_END);
        p(list, 54, OR_TAIL, t(TokenType.OR), ACT_OR_MID, AND_EXPR, ACT_PASS_SYNTH, OR_TAIL, ACT_OR_END);
        p(list, 55, OR_TAIL, ACT_PASS_SYNTH);
        p(list, 56, AND_EXPR, EQ_EXPR, ACT_PASS_SYNTH, AND_TAIL, ACT_AND_END);
        p(list, 57, AND_TAIL, t(TokenType.AND), ACT_AND_MID, EQ_EXPR, ACT_PASS_SYNTH, AND_TAIL, ACT_AND_END);
        p(list, 58, AND_TAIL, ACT_PASS_SYNTH);

        // 59 - 68: Equality and Relational (non-associative)
        p(list, 59, EQ_EXPR, REL_EXPR, ACT_PASS_SYNTH, EQ_TAIL, ACT_PASS_SYNTH);
        p(list, 60, EQ_TAIL, t(TokenType.EQ), REL_EXPR, ACT_EQ_END);
        p(list, 61, EQ_TAIL, t(TokenType.NE), REL_EXPR, ACT_EQ_END);
        p(list, 62, EQ_TAIL, ACT_PASS_SYNTH);
        p(list, 63, REL_EXPR, ADD_EXPR, ACT_PASS_SYNTH, REL_TAIL, ACT_PASS_SYNTH);
        p(list, 64, REL_TAIL, t(TokenType.LT), ADD_EXPR, ACT_REL_END);
        p(list, 65, REL_TAIL, t(TokenType.GT), ADD_EXPR, ACT_REL_END);
        p(list, 66, REL_TAIL, t(TokenType.LE), ADD_EXPR, ACT_REL_END);
        p(list, 67, REL_TAIL, t(TokenType.GE), ADD_EXPR, ACT_REL_END);
        p(list, 68, REL_TAIL, ACT_PASS_SYNTH);

        // 69 - 77: Arithmetic
        p(list, 69, ADD_EXPR, MUL_EXPR, ACT_PASS_SYNTH, ADD_TAIL, ACT_PASS_SYNTH);
        p(list, 70, ADD_TAIL, t(TokenType.PLUS), MUL_EXPR, ACT_ADD_END, ADD_TAIL, ACT_PASS_SYNTH);
        p(list, 71, ADD_TAIL, t(TokenType.MINUS), MUL_EXPR, ACT_ADD_END, ADD_TAIL, ACT_PASS_SYNTH);
        p(list, 72, ADD_TAIL, ACT_PASS_SYNTH);
        p(list, 73, MUL_EXPR, UNARY, ACT_PASS_SYNTH, MUL_TAIL, ACT_PASS_SYNTH);
        p(list, 74, MUL_TAIL, t(TokenType.STAR), UNARY, ACT_MUL_END, MUL_TAIL, ACT_PASS_SYNTH);
        p(list, 75, MUL_TAIL, t(TokenType.SLASH), UNARY, ACT_MUL_END, MUL_TAIL, ACT_PASS_SYNTH);
        p(list, 76, MUL_TAIL, t(TokenType.PCT), UNARY, ACT_MUL_END, MUL_TAIL, ACT_PASS_SYNTH);
        p(list, 77, MUL_TAIL, ACT_PASS_SYNTH);

        // 78 - 88: Unary and Primary
        p(list, 78, UNARY, t(TokenType.NOT), UNARY, ACT_UNARY_NOT);
        p(list, 79, UNARY, t(TokenType.MINUS), UNARY, ACT_UNARY_NEG);
        p(list, 80, UNARY, PRIMARY, ACT_PASS_SYNTH);
        p(list, 81, PRIMARY, t(TokenType.ID), ACT_ASSIGN_TAIL_INIT, CALL_TAIL, ACT_PRIMARY_ID_TAIL);
        p(list, 82, PRIMARY, t(TokenType.INT_LIT), ACT_PRIMARY_INT);
        p(list, 83, PRIMARY, t(TokenType.DEC_LIT), ACT_PRIMARY_DEC);
        p(list, 84, PRIMARY, t(TokenType.STR_LIT), ACT_PRIMARY_STR);
        p(list, 85, PRIMARY, t(TokenType.SLAY), ACT_PRIMARY_SLAY);
        p(list, 86, PRIMARY, t(TokenType.FLOP), ACT_PRIMARY_FLOP);
        p(list, 87, PRIMARY, t(TokenType.GHOSTED), ACT_PRIMARY_GHOSTED);
        p(list, 88, PRIMARY, t(TokenType.LBR), EXPR, t(TokenType.RBR), ACT_PASS_SYNTH);

        // 89 - 97: Input / CallTail / Casts / Multi-item output / PromptOpt (Appendix E.2)
        p(list, 89, PRIMARY, t(TokenType.TEA_TIME), t(TokenType.ARGO), PROMPT_OPT, t(TokenType.ARGC), ACT_PRIMARY_TEA_TIME);
        p(list, 90, CALL_TAIL, t(TokenType.ARGO), ARGS_OPT, t(TokenType.ARGC), ACT_CALL_TAIL_CALL);
        p(list, 91, CALL_TAIL, ACT_CALL_TAIL_VAR);
        p(list, 92, PRIMARY, t(TokenType.TO_VIBE), t(TokenType.ARGO), EXPR, t(TokenType.ARGC), ACT_TO_VIBE);
        p(list, 93, PRIMARY, t(TokenType.TO_DECIMAL), t(TokenType.ARGO), EXPR, t(TokenType.ARGC), ACT_TO_DECIMAL);
        p(list, 94, PRINT_TAIL, t(TokenType.SEP), EXPR, ACT_PRINT_ITEM, PRINT_TAIL, ACT_PASS_SYNTH);
        p(list, 95, PRINT_TAIL, ACT_PASS_SYNTH);
        p(list, 96, PROMPT_OPT, EXPR, ACT_PROMPT_EXPR);
        p(list, 97, PROMPT_OPT, ACT_PROMPT_EMPTY);

        if (list.size() != 97) {
            throw new IllegalStateException("SlayLang grammar must have exactly 97 productions, found " + list.size());
        }

        this.productions = Collections.unmodifiableList(list);
        Map<NonTerminal, List<Production>> grouped = new EnumMap<>(NonTerminal.class);
        for (NonTerminal nt : NonTerminal.values()) {
            grouped.put(nt, new ArrayList<>());
        }
        for (Production prod : list) {
            grouped.get(prod.lhs()).add(prod);
        }
        grouped.replaceAll((k, v) -> Collections.unmodifiableList(v));
        this.byLhs = Collections.unmodifiableMap(grouped);
    }

    public static SlayGrammar get() {
        return INSTANCE;
    }

    public TerminalSymbol terminal(TokenType type) {
        return terminals.get(type);
    }

    public List<Production> productions() {
        return productions;
    }

    public Production production(int number) {
        if (number < 1 || number > productions.size()) {
            throw new IllegalArgumentException("Invalid production number: " + number);
        }
        return productions.get(number - 1);
    }

    public List<Production> productionsFor(NonTerminal lhs) {
        return byLhs.get(lhs);
    }

    private TerminalSymbol t(TokenType type) {
        return terminals.get(type);
    }

    private void p(List<Production> list, int number, NonTerminal lhs, GrammarSymbol... rhs) {
        if (list.size() + 1 != number) {
            throw new IllegalStateException("Production numbering mismatch: expected " + (list.size() + 1) + ", got " + number);
        }
        list.add(new Production(number, lhs, List.of(rhs)));
    }
}
