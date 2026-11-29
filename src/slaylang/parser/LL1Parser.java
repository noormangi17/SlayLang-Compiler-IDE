package slaylang.parser;

import slaylang.grammar.ActionSymbol;
import slaylang.grammar.GrammarSymbol;
import slaylang.grammar.LL1TableBuilder;
import slaylang.grammar.NonTerminal;
import slaylang.grammar.Production;
import slaylang.grammar.SlayGrammar;
import slaylang.grammar.TerminalSymbol;
import slaylang.ir.TacEmitter;
import slaylang.ir.TacOp;
import slaylang.lexer.Token;
import slaylang.lexer.TokenType;
import slaylang.semantic.SlayType;
import slaylang.semantic.SymbolEntry;
import slaylang.semantic.SymbolKind;
import slaylang.semantic.SymbolTable;
import slaylang.util.Diagnostic;
import slaylang.util.DiagnosticCollector;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Explicit-stack predictive LL(1) parser with panic-mode &amp; phrase-level error recovery (Sections 3, 4, E.6)
 * and L-attributed syntax-directed translation for type checking and TAC generation (Sections 5, 6, E.4).
 * Uses zero recursive descent or backtracking and builds no AST.
 */
public final class LL1Parser {
    /** Exact synchronization token set from Section 4.1. */
    public static final Set<TokenType> SYNC_SET = Collections.unmodifiableSet(EnumSet.of(
            TokenType.NFS,
            TokenType.BLKO,
            TokenType.BLKC,
            TokenType.EOF,
            TokenType.VIBE,
            TokenType.TEA,
            TokenType.DECIMAL,
            TokenType.MOOD,
            TokenType.SPILL,
            TokenType.CLOCK,
            TokenType.ERA,
            TokenType.MAIN_CHARACTER,
            TokenType.BESTIE,
            TokenType.PERIODT,
            TokenType.IM_OUT,
            TokenType.KEEP_SLIDING
    ));

    private static final Set<TokenType> STMT_START_KEYWORDS = EnumSet.of(
            TokenType.VIBE, TokenType.TEA, TokenType.DECIMAL, TokenType.MOOD,
            TokenType.SPILL, TokenType.CLOCK, TokenType.ERA, TokenType.MAIN_CHARACTER,
            TokenType.BESTIE, TokenType.PERIODT, TokenType.IM_OUT, TokenType.KEEP_SLIDING,
            TokenType.BLKO, TokenType.BLKC, TokenType.EOF
    );

    /** Attributes carried on each non-terminal instance on the parser stack. */
    private static final class AttrBag {
        // Synthesized expression / type attributes
        SlayType type = SlayType.VOID;
        String place = "";
        boolean hasValue = false;
        Token token;

        // Inherited attributes for left-associative expression tails & AssignTail & print/args
        SlayType inType = SlayType.ERR;
        String inPlace = "";
        Token inhToken;

        // Function parameter / argument lists
        final List<SlayType> typeList = new ArrayList<>();
        final List<String> nameList = new ArrayList<>();
        final List<String> placeList = new ArrayList<>();

        // Control-flow labels carried cleanly without an AST
        String label1 = "";
        String label2 = "";
        String label3 = "";
        String label4 = "";
        int intFlag = 0; // e.g., print multi-item count / first line
    }

    /** Context shared among symbols belonging to one expanded production instance. */
    private static final class ProdFrame {
        final Production production;
        final AttrBag lhs;
        final GrammarSymbol[] sdtRhs;
        final Token[] tokens;
        final AttrBag[] childAttrs;

        ProdFrame(Production production, AttrBag lhs) {
            this.production = production;
            this.lhs = lhs;
            List<GrammarSymbol> rhs = production.sdtRhs();
            this.sdtRhs = rhs.toArray(new GrammarSymbol[0]);
            this.tokens = new Token[rhs.size()];
            this.childAttrs = new AttrBag[rhs.size()];
            for (int i = 0; i < rhs.size(); i++) {
                if (rhs.get(i) instanceof NonTerminal) {
                    childAttrs[i] = new AttrBag();
                }
            }
        }

        Token tokenAtOccurrence(TokenType expected, int occurrence) {
            int count = 0;
            for (int i = 0; i < sdtRhs.length; i++) {
                if (sdtRhs[i] instanceof TerminalSymbol ts && ts.tokenType() == expected) {
                    if (count == occurrence) {
                        return tokens[i];
                    }
                    count++;
                }
            }
            return null;
        }

        AttrBag attrAtOccurrence(NonTerminal expected, int occurrence) {
            int count = 0;
            for (int i = 0; i < sdtRhs.length; i++) {
                if (sdtRhs[i] == expected) {
                    if (count == occurrence) {
                        return childAttrs[i];
                    }
                    count++;
                }
            }
            return null;
        }
    }

    private sealed interface StackItem permits TerminalItem, NonTerminalItem, ActionItem, SentinelItem {
        String label();
    }

    private record TerminalItem(TokenType expected, ProdFrame owner, int slotIndex, String contextHint) implements StackItem {
        @Override
        public String label() {
            return new TerminalSymbol(expected).symbolText();
        }
    }

    private record NonTerminalItem(NonTerminal nonTerminal, AttrBag attrs) implements StackItem {
        @Override
        public String label() {
            return nonTerminal.symbolText();
        }
    }

    private record ActionItem(ActionSymbol action, ProdFrame owner) implements StackItem {
        @Override
        public String label() {
            return action.symbolText();
        }
    }

    private record SentinelItem() implements StackItem {
        @Override
        public String label() {
            return "$";
        }
    }

    private record LoopLabels(String continueLabel, String breakLabel) {
    }

    private final SlayGrammar grammar;
    private final LL1TableBuilder ll1Table;
    private final List<Token> tokens;
    private final DiagnosticCollector diagnostics;
    private final SymbolTable symbolTable = new SymbolTable();
    private final TacEmitter tac = new TacEmitter();
    private final List<ParseTraceStep> trace = new ArrayList<>();

    // Semantic / control state
    private int cursor = 0;
    private int stepCounter = 0;
    private int lastSyntaxErrorLine = -1;
    private final Deque<Integer> openBlockLines = new ArrayDeque<>();
    private final Deque<LoopLabels> loopStack = new ArrayDeque<>();
    private SlayType currentFuncReturnType = null;
    private String currentFuncName = null;
    private boolean currentFuncErroneous = false;
    private final List<SlayType> currentFuncParamTypes = new ArrayList<>();
    private final List<String> currentFuncParamNames = new ArrayList<>();
    private int currentFuncHeaderLine = 1;

    public LL1Parser(List<Token> tokens, DiagnosticCollector diagnostics) {
        this(LL1TableBuilder.get(), tokens, diagnostics);
    }

    public LL1Parser(LL1TableBuilder ll1Table, List<Token> tokens, DiagnosticCollector diagnostics) {
        this.ll1Table = ll1Table;
        this.grammar = ll1Table.grammar();
        this.tokens = tokens;
        this.diagnostics = diagnostics;
    }

    public ParseResult parse() {
        Deque<StackItem> stack = new ArrayDeque<>();
        AttrBag rootAttrs = new AttrBag();
        stack.push(new SentinelItem());
        stack.push(new NonTerminalItem(NonTerminal.PROGRAM, rootAttrs));

        while (!stack.isEmpty()) {
            StackItem top = stack.peek();
            Token lookahead = peek();

            if (top instanceof ActionItem act) {
                stack.pop();
                executeAction(act.action(), act.owner());
                continue;
            }

            if (top instanceof SentinelItem) {
                if (lookahead.type() == TokenType.EOF) {
                    recordTrace(stack, lookahead, "Accept", 0, "", "");
                    stack.pop();
                    break;
                }
                if (lookahead.type() == TokenType.PLOT_TWIST) {
                    reportSyntaxError(lookahead, "'plot_twist' without matching 'clock'", "Skipped unmatched 'plot_twist'");
                    advance();
                    continue;
                }
                reportSyntaxError(lookahead, "Unexpected token '" + lookahead.lexeme() + "'", "Skipped token in panic recovery");
                advance();
                continue;
            }

            if (top instanceof TerminalItem term) {
                if (term.expected() == lookahead.type()) {
                    recordTrace(stack, lookahead, "Match " + term.label(), 0, "", term.expected().representation());
                    stack.pop();
                    if (term.owner() != null) {
                        term.owner().tokens[term.slotIndex()] = lookahead;
                    }
                    if (lookahead.type() == TokenType.BLKO) {
                        openBlockLines.push(lookahead.line());
                    } else if (lookahead.type() == TokenType.BLKC && !openBlockLines.isEmpty()) {
                        openBlockLines.pop();
                    }
                    advance();
                } else {
                    handleTerminalMismatch(stack, term, lookahead);
                }
                continue;
            }

            if (top instanceof NonTerminalItem ntItem) {
                NonTerminal nt = ntItem.nonTerminal();
                Production prod = ll1Table.lookup(nt, lookahead.type());
                if (prod != null) {
                    recordTrace(stack, lookahead, "Expand " + prod.number() + ": " + prod, prod.number(), nt.symbolText(), lookahead.type().representation());
                    stack.pop();
                    expandProduction(stack, prod, ntItem.attrs());
                } else {
                    handleNonTerminalError(stack, ntItem, lookahead);
                }
            }
        }

        List<slaylang.ir.Quadruple> ir = tac.assemble(diagnostics.hasErrors());
        return new ParseResult(
                diagnostics.all(),
                Collections.unmodifiableList(trace),
                symbolTable.allDeclaredSymbols(),
                ir,
                diagnostics.hasErrors()
        );
    }

    private void expandProduction(Deque<StackItem> stack, Production prod, AttrBag lhsAttrs) {
        ProdFrame frame = new ProdFrame(prod, lhsAttrs);
        List<GrammarSymbol> rhs = prod.sdtRhs();
        for (int i = rhs.size() - 1; i >= 0; i--) {
            GrammarSymbol sym = rhs.get(i);
            if (sym instanceof TerminalSymbol ts) {
                String hint = "";
                if (ts.tokenType() == TokenType.ARGC && (prod.number() == 92 || prod.number() == 93)) {
                    hint = "conversion";
                } else if (ts.tokenType() == TokenType.ARGC && (prod.number() == 23 || prod.number() == 90)) {
                    hint = "arguments";
                } else if (ts.tokenType() == TokenType.ARGC && prod.number() == 89) {
                    hint = "tea_time";
                } else if (ts.tokenType() == TokenType.COND && (prod.number() == 31 || prod.number() == 34 || prod.number() == 35)) {
                    hint = i <= 2 ? "header_cond" : "closing_cond";
                } else if (ts.tokenType() == TokenType.ARGO && (prod.number() == 92 || prod.number() == 93)) {
                    hint = "cast_open";
                }
                stack.push(new TerminalItem(ts.tokenType(), frame, i, hint));
            } else if (sym instanceof NonTerminal nt) {
                stack.push(new NonTerminalItem(nt, frame.childAttrs[i]));
            } else if (sym instanceof ActionSymbol act) {
                stack.push(new ActionItem(act, frame));
            }
        }
    }

    // -------------------------------------------------------------------------
    // Error detection & recovery (Report Section 4 & Appendix E.6)
    // -------------------------------------------------------------------------

    private void handleTerminalMismatch(Deque<StackItem> stack, TerminalItem term, Token lookahead) {
        TokenType expected = term.expected();

        // Section 4.3(t): unclosed block '<<' at EOF
        if (expected == TokenType.BLKC && lookahead.type() == TokenType.EOF) {
            int openLine = openBlockLines.isEmpty() ? lookahead.line() : openBlockLines.pop();
            reportSyntaxError(lookahead,
                    "Unclosed block opened at line " + openLine + ", expected '>>' before end of file",
                    "Inserted virtual '>>'");
            recordTrace(stack, lookahead, "Recover: insert virtual >>", 0, "", ">>");
            stack.pop();
            assignVirtualToken(term, TokenType.BLKC, lookahead);
            return;
        }

        // Section 4.3(g): missing 'nfs' before a statement keyword or block close or EOF
        if (expected == TokenType.NFS && STMT_START_KEYWORDS.contains(lookahead.type())) {
            reportSyntaxError(lookahead,
                    "Expected 'nfs' before '" + lookahead.lexeme() + "'",
                    "Inserted virtual 'nfs'");
            recordTrace(stack, lookahead, "Recover: insert virtual nfs", 0, "", "nfs");
            stack.pop();
            assignVirtualToken(term, TokenType.NFS, lookahead);
            return;
        }

        // Section 4.3(k) & (m): swap cannot be chained / swap inside expression
        if (expected == TokenType.NFS && lookahead.type() == TokenType.SWAP) {
            reportSyntaxError(lookahead,
                    term.owner() != null && term.owner().production.number() == 24
                            ? "Expected 'nfs'; swap cannot be chained"
                            : "Expected 'nfs'; swap is a statement, not an expression",
                    "Panic: skipped to 'nfs'");
            markOwnerErroneous(term.owner());
            popToSyncAndSkipToNfs(stack);
            return;
        }

        // Section 4.3(n) & (s): missing ':>' before 'nfs' / '~' / '::' / '>>' / ')' / EOF
        if (expected == TokenType.ARGC && (lookahead.type() == TokenType.NFS
                || lookahead.type() == TokenType.BLKC || lookahead.type() == TokenType.EOF)) {
            String msg = "conversion".equals(term.contextHint())
                    ? "Expected ':>' to close the conversion"
                    : "Expected ':>' to close the argument list";
            reportSyntaxError(lookahead, msg, "Inserted virtual ':>'");
            recordTrace(stack, lookahead, "Recover: insert virtual :>", 0, "", ":>");
            stack.pop();
            assignVirtualToken(term, TokenType.ARGC, lookahead);
            return;
        }

        // Appendix E.6(X3): tea_time <: "a" ~ "b" :>
        if (expected == TokenType.ARGC && "tea_time".equals(term.contextHint()) && lookahead.type() == TokenType.SEP) {
            reportSyntaxError(lookahead,
                    "tea_time takes at most one prompt",
                    "Panic: skipped extra prompt arguments to 'nfs'");
            markOwnerErroneous(term.owner());
            stack.pop();
            skipUntil(EnumSet.of(TokenType.ARGC, TokenType.NFS, TokenType.BLKC, TokenType.EOF));
            if (peek().type() == TokenType.ARGC) {
                assignVirtualToken(term, TokenType.ARGC, peek());
                advance();
            } else {
                assignVirtualToken(term, TokenType.ARGC, peek());
            }
            return;
        }

        // Section 4.3(r): missing '::' before '<<' (BLKO)
        if (expected == TokenType.COND && lookahead.type() == TokenType.BLKO) {
            reportSyntaxError(lookahead,
                    "Expected '::' before '<<'",
                    "Inserted virtual '::'");
            recordTrace(stack, lookahead, "Recover: insert virtual ::", 0, "", "::");
            stack.pop();
            assignVirtualToken(term, TokenType.COND, lookahead);
            return;
        }

        // Section 4.3(i): clock (x > 1) << >>
        if (expected == TokenType.COND && "header_cond".equals(term.contextHint())) {
            String kw = term.owner() != null && term.owner().tokens[0] != null
                    ? term.owner().tokens[0].lexeme()
                    : "statement";
            reportSyntaxError(lookahead,
                    "Expected '::' after '" + kw + "'",
                    "Panic: skipped malformed header to '<<'");
            popUntilBeforeBlockOrStmtEnd(stack, TokenType.BLKO);
            return;
        }

        // Section 4.3(o): vibe x <~ to_vibe s nfs
        if (expected == TokenType.ARGO && "cast_open".equals(term.contextHint())) {
            String kw = term.owner() != null && term.owner().tokens[0] != null
                    ? term.owner().tokens[0].lexeme()
                    : "conversion";
            reportSyntaxError(lookahead,
                    "Expected '<:' after '" + kw + "'",
                    "Panic: skipped statement to 'nfs'");
            markOwnerErroneous(term.owner());
            popToSyncAndSkipToNfs(stack);
            return;
        }

        // Section 4.3(j): a <=> 5 nfs
        if (expected == TokenType.ID && term.owner() != null && term.owner().production.number() == 24) {
            reportSyntaxError(lookahead,
                    "Expected identifier after '<=>'",
                    "Panic: skipped statement to 'nfs'");
            markOwnerErroneous(term.owner());
            popToSyncAndSkipToNfs(stack);
            return;
        }

        // Section 4.3(l): main_character for-loop update missing '<~'
        if (expected == TokenType.ASSIGN && term.owner() != null && term.owner().production.number() == 38) {
            reportSyntaxError(lookahead,
                    "Expected '<~' in for-loop update",
                    "Panic: skipped to '<<'");
            markOwnerErroneous(term.owner());
            popUntilBeforeBlockOrStmtEnd(stack, TokenType.BLKO);
            return;
        }

        // Section 4.3(m): swap used inside expression where 'nfs' expected
        if (lookahead.type() == TokenType.SWAP) {
            reportSyntaxError(lookahead,
                    "Expected 'nfs'; swap is a statement, not an expression",
                    "Panic: skipped to 'nfs'");
            markOwnerErroneous(term.owner());
            popToSyncAndSkipToNfs(stack);
            return;
        }

        // Default terminal mismatch
        reportSyntaxError(lookahead,
                "Expected '" + expected.representation() + "', got '" + lookahead.lexeme() + "'",
                "Recovered by popping expected '" + expected.representation() + "'");
        stack.pop();
        assignVirtualToken(term, expected, lookahead);
        markOwnerErroneous(term.owner());
    }

    private void handleNonTerminalError(Deque<StackItem> stack, NonTerminalItem ntItem, Token lookahead) {
        NonTerminal nt = ntItem.nonTerminal();

        // Section 4.3(h): 'plot_twist' without matching 'clock'
        if (lookahead.type() == TokenType.PLOT_TWIST
                && (nt == NonTerminal.PROGRAM || nt == NonTerminal.STMT_LIST || nt == NonTerminal.STATEMENT)) {
            reportSyntaxError(lookahead,
                    "'plot_twist' without matching 'clock'",
                    "Deleted unmatched 'plot_twist'");
            recordTrace(stack, lookahead, "Recover: delete plot_twist", 0, nt.symbolText(), lookahead.lexeme());
            advance();
            return;
        }

        // Section 4.3(f): chained relational operator a < b < c
        if ((nt == NonTerminal.EQ_TAIL || nt == NonTerminal.REL_TAIL) && isRelOp(lookahead.type())) {
            reportSyntaxError(lookahead,
                    "Relational operators cannot be chained",
                    "Panic: skipped to 'nfs'");
            ntItem.attrs().type = SlayType.ERR;
            popToSyncAndSkipToNfs(stack);
            return;
        }

        // Section 4.3(m): swap inside expression position (var x <~ a <=> b nfs)
        if (lookahead.type() == TokenType.SWAP && nt != NonTerminal.ASSIGN_TAIL) {
            reportSyntaxError(lookahead,
                    "Expected 'nfs'; swap is a statement, not an expression",
                    "Panic: skipped to 'nfs'");
            ntItem.attrs().type = SlayType.ERR;
            popToSyncAndSkipToNfs(stack);
            return;
        }

        // Appendix E.6(X1): spill :: "a" b :: nfs -> missing '~' or '::'
        if (nt == NonTerminal.PRINT_TAIL) {
            if (lookahead.type() == TokenType.NFS) {
                reportSyntaxError(lookahead,
                        "Expected '::' before 'nfs'",
                        "Inserted virtual '::'");
                stack.pop();
                ntItem.attrs().place = ntItem.attrs().inPlace;
                ntItem.attrs().type = ntItem.attrs().inType;
                return;
            }
            if (isExprStart(lookahead.type())) {
                reportSyntaxError(lookahead,
                        "Expected '~' or '::' between items",
                        "Inserted virtual '~'");
                recordTrace(stack, lookahead, "Recover: insert virtual ~", 94, nt.symbolText(), "~");
                stack.pop();
                expandProductionWithSyntheticSep(stack, grammar.production(94), ntItem.attrs(), lookahead);
                return;
            }
        }

        // Appendix E.6(X2): spill :: "a" ~ :: nfs -> expected expression after '~'
        if (nt == NonTerminal.EXPR && lookahead.type() == TokenType.COND) {
            reportSyntaxError(lookahead,
                    "Expected an expression after '~'",
                    "Panic: skipped to 'nfs'");
            ntItem.attrs().type = SlayType.ERR;
            popToSyncAndSkipToNfs(stack);
            return;
        }

        // Section 4.3(u): bestie f <: x :> << >> -> missing type before parameter
        if ((nt == NonTerminal.PARAMS_OPT || nt == NonTerminal.PARAM_LIST) && lookahead.type() == TokenType.ID) {
            reportSyntaxError(lookahead,
                    "Expected a type before parameter '" + lookahead.lexeme() + "'",
                    "Assumed parameter type 'vibe' (erroneous)");
            if (nt == NonTerminal.PARAMS_OPT) {
                stack.pop();
                Production p47 = grammar.production(47);
                expandProduction(stack, p47, ntItem.attrs());
                return;
            }
            stack.pop();
            expandParamListWithMissingType(stack, ntItem.attrs(), lookahead);
            return;
        }

        // Also handle second param missing type after '~': bestie f <: vibe a ~ b :>
        if (nt == NonTerminal.PARAM_TAIL && lookahead.type() == TokenType.ID) {
            reportSyntaxError(lookahead,
                    "Expected a type before parameter '" + lookahead.lexeme() + "'",
                    "Assumed parameter type 'vibe' (erroneous)");
            stack.pop();
            ntItem.attrs().typeList.add(SlayType.ERR);
            ntItem.attrs().nameList.add(lookahead.lexeme());
            return;
        }

        // Phrase-level unwind of nullable expression tails when closing delimiter was omitted
        // (Sections 4.3(g), (n), (r), (s), and E.6(X3))
        TokenType unwindTarget = findExpectedDelimiterToUnwind(stack, lookahead.type());
        if (unwindTarget != null && ll1Table.firstFollow().isNullable(nt)) {
            Production epsProd = ll1Table.lookup(nt, unwindTarget);
            if (epsProd != null && epsProd.isEpsilon()) {
                stack.pop();
                expandProduction(stack, epsProd, ntItem.attrs());
                return;
            }
        }

        // Standard LL(1) Panic Mode (Section 4.1)
        reportSyntaxError(lookahead,
                "Unexpected token '" + lookahead.lexeme() + "' while parsing " + nt.symbolText(),
                "Panic-mode recovery to synchronizing token");
        ntItem.attrs().type = SlayType.ERR;

        Set<TokenType> follow = ll1Table.firstFollow().followOf(nt);
        while (peek().type() != TokenType.EOF) {
            TokenType curr = peek().type();
            if (follow.contains(curr)) {
                recordTrace(stack, peek(), "Panic pop " + nt.symbolText() + " on FOLLOW(" + curr.representation() + ")", 0, nt.symbolText(), curr.representation());
                stack.pop();
                return;
            }
            if (SYNC_SET.contains(curr)) {
                recordTrace(stack, peek(), "Panic pop " + nt.symbolText() + " on SYNC(" + curr.representation() + ")", 0, nt.symbolText(), curr.representation());
                stack.pop();
                if (curr == TokenType.NFS) {
                    advance();
                }
                return;
            }
            advance();
        }
        // At EOF: pop top to guarantee progress
        stack.pop();
    }

    private void expandProductionWithSyntheticSep(Deque<StackItem> stack, Production prod94, AttrBag lhsAttrs, Token at) {
        ProdFrame frame = new ProdFrame(prod94, lhsAttrs);
        frame.tokens[0] = Token.virtualToken(TokenType.SEP, at.line(), at.column(), at.startOffset());
        List<GrammarSymbol> rhs = prod94.sdtRhs();
        for (int i = rhs.size() - 1; i >= 1; i--) {
            GrammarSymbol sym = rhs.get(i);
            if (sym instanceof NonTerminal childNt) {
                stack.push(new NonTerminalItem(childNt, frame.childAttrs[i]));
            } else if (sym instanceof ActionSymbol act) {
                stack.push(new ActionItem(act, frame));
            }
        }
    }

    private void expandParamListWithMissingType(Deque<StackItem> stack, AttrBag lhsAttrs, Token at) {
        Production p49 = grammar.production(49);
        ProdFrame frame = new ProdFrame(p49, lhsAttrs);
        // Slot 0 is <Type> -> inject virtual TYPE = VIBE marked ERR
        frame.childAttrs[0].type = SlayType.ERR;
        frame.childAttrs[0].token = Token.virtualToken(TokenType.VIBE, at.line(), at.column(), at.startOffset());
        List<GrammarSymbol> rhs = p49.sdtRhs();
        for (int i = rhs.size() - 1; i >= 1; i--) {
            GrammarSymbol sym = rhs.get(i);
            if (sym instanceof TerminalSymbol ts) {
                stack.push(new TerminalItem(ts.tokenType(), frame, i, ""));
            } else if (sym instanceof NonTerminal childNt) {
                stack.push(new NonTerminalItem(childNt, frame.childAttrs[i]));
            } else if (sym instanceof ActionSymbol act) {
                stack.push(new ActionItem(act, frame));
            }
        }
    }

    private void popUntilBeforeBlockOrStmtEnd(Deque<StackItem> stack, TokenType stopTok) {
        while (!stack.isEmpty()) {
            StackItem top = stack.peek();
            if (top instanceof NonTerminalItem nti && (nti.nonTerminal() == NonTerminal.BLOCK
                    || nti.nonTerminal() == NonTerminal.STMT_LIST)) {
                break;
            }
            if (top instanceof SentinelItem) {
                break;
            }
            stack.pop();
        }
        while (peek().type() != TokenType.EOF && peek().type() != stopTok && peek().type() != TokenType.NFS
                && peek().type() != TokenType.BLKC) {
            advance();
        }
    }

    private TokenType findExpectedDelimiterToUnwind(Deque<StackItem> stack, TokenType lookaheadType) {
        for (StackItem item : stack) {
            if (item instanceof TerminalItem ti) {
                if (ti.expected() == TokenType.NFS && STMT_START_KEYWORDS.contains(lookaheadType)) {
                    return TokenType.NFS;
                }
                if (ti.expected() == TokenType.COND && lookaheadType == TokenType.BLKO) {
                    return TokenType.COND;
                }
                if (ti.expected() == TokenType.ARGC && (lookaheadType == TokenType.NFS
                        || lookaheadType == TokenType.BLKC || lookaheadType == TokenType.EOF
                        || ("tea_time".equals(ti.contextHint()) && lookaheadType == TokenType.SEP))) {
                    return TokenType.ARGC;
                }
            } else if (item instanceof NonTerminalItem nti) {
                if (nti.nonTerminal() == NonTerminal.PRINT_TAIL && isExprStart(lookaheadType)) {
                    return TokenType.COND;
                }
                if (nti.nonTerminal() == NonTerminal.STMT_LIST || nti.nonTerminal() == NonTerminal.PROGRAM) {
                    return null;
                }
            }
        }
        return null;
    }

    private void popToSyncAndSkipToNfs(Deque<StackItem> stack) {
        while (!stack.isEmpty()) {
            StackItem top = stack.peek();
            if (top instanceof NonTerminalItem nti && (nti.nonTerminal() == NonTerminal.STMT_LIST
                    || nti.nonTerminal() == NonTerminal.PROGRAM)) {
                break;
            }
            if (top instanceof ActionItem act && act.action() == ActionSymbol.ACT_EXIT_BLOCK) {
                break;
            }
            if (top instanceof SentinelItem) {
                break;
            }
            stack.pop();
        }
        skipToAndConsume(TokenType.NFS);
    }

    private void skipToAndConsume(TokenType target) {
        while (peek().type() != TokenType.EOF && peek().type() != target && peek().type() != TokenType.BLKC) {
            advance();
        }
        if (peek().type() == target) {
            advance();
        }
    }

    private void skipUntil(Set<TokenType> targets) {
        while (peek().type() != TokenType.EOF && !targets.contains(peek().type())) {
            advance();
        }
    }

    private void assignVirtualToken(TerminalItem term, TokenType type, Token ref) {
        if (term.owner() != null) {
            term.owner().tokens[term.slotIndex()] = Token.virtualToken(type, ref.line(), ref.column(), ref.startOffset());
        }
    }

    private void markOwnerErroneous(ProdFrame frame) {
        if (frame != null) {
            frame.lhs.type = SlayType.ERR;
        }
    }

    private void reportSyntaxError(Token at, String msg, String recovery) {
        if (lastSyntaxErrorLine == at.line()) {
            return; // 1 syntax error per line/statement to suppress cascade (Prompt Sec 4)
        }
        lastSyntaxErrorLine = at.line();
        diagnostics.error(Diagnostic.Kind.SYNTAX, at.line(), at.column(), at.length(), msg, recovery);
    }

    // -------------------------------------------------------------------------
    // L-Attributed Semantic Actions & TAC Code Generation (Sections 5, 6, E.4)
    // -------------------------------------------------------------------------

    private void executeAction(ActionSymbol action, ProdFrame frame) {
        Production prod = frame.production;
        int pno = prod.number();
        switch (action) {
            case ACT_ENTER_BLOCK -> {
                Token blko = frame.tokenAtOccurrence(TokenType.BLKO, 0);
                int line = blko != null ? blko.line() : 1;
                symbolTable.enterScope("block@" + line);
            }
            case ACT_EXIT_BLOCK -> symbolTable.exitScope();

            case ACT_VAR_DECL_SAVE -> {
                AttrBag typeAttrs = frame.attrAtOccurrence(NonTerminal.TYPE, 0);
                Token idTok = frame.tokenAtOccurrence(TokenType.ID, 0);
                AttrBag initOptAttrs = frame.attrAtOccurrence(NonTerminal.INIT_OPT, 0);

                SlayType declType = typeAttrs.type;
                boolean duplicate = idTok != null && symbolTable.lookupCurrentScope(idTok.lexeme()) != null;
                if (duplicate) {
                    semanticError(idTok, "redeclaration of '" + idTok.lexeme() + "'");
                } else if (idTok != null) {
                    symbolTable.declare(new SymbolEntry(
                            idTok.lexeme(),
                            declType,
                            SymbolKind.VARIABLE,
                            symbolTable.currentLevel(),
                            symbolTable.currentScopeName(),
                            idTok.line(),
                            idTok.column(),
                            List.of(),
                            List.of(),
                            declType == SlayType.ERR
                    ));
                }
                initOptAttrs.inType = declType;
                initOptAttrs.inhToken = idTok;
            }

            case ACT_INIT_CHECK -> {
                SlayType targetType = frame.lhs.inType;
                Token targetTok = frame.lhs.inhToken;
                AttrBag exprAttrs = frame.attrAtOccurrence(NonTerminal.EXPR, 0);
                SlayType exprType = exprAttrs.type;
                if (targetType != SlayType.ERR && exprType != SlayType.ERR) {
                    if (!SlayType.isAssignable(targetType, exprType)) {
                        String note = (targetType != SlayType.TEA && isGhostedLiteral(exprAttrs))
                                ? "cannot initialise " + targetType.label() + " with " + exprType.label() + " (ghosted is tea only)"
                                : "cannot initialise " + targetType.label() + " with " + exprType.label();
                        Token errTok = exprAttrs.token != null ? exprAttrs.token : targetTok;
                        semanticError(errTok, note);
                    } else if (targetTok != null) {
                        String rhsPlace = exprAttrs.place;
                        if (targetType == SlayType.DECIMAL && exprType == SlayType.VIBE) {
                            String widened = tac.newTemp();
                            tac.emit(TacOp.I2F, rhsPlace, null, widened, targetTok.line());
                            rhsPlace = widened;
                        }
                        tac.emit(TacOp.ASSIGN, rhsPlace, null, targetTok.lexeme(), targetTok.line());
                    }
                }
            }

            case ACT_INIT_DEFAULT -> {
                // Declared variable starts with type default at runtime inside TacInterpreter
            }

            case ACT_ASSIGN_TAIL_INIT -> {
                Token idTok = frame.tokenAtOccurrence(TokenType.ID, 0);
                if (pno == 21) {
                    AttrBag tail = frame.attrAtOccurrence(NonTerminal.ASSIGN_TAIL, 0);
                    tail.inhToken = idTok;
                } else if (pno == 81) {
                    AttrBag callTail = frame.attrAtOccurrence(NonTerminal.CALL_TAIL, 0);
                    callTail.inhToken = idTok;
                }
            }

            case ACT_ASSIGN_CHECK -> {
                Token lhsTok = frame.lhs.inhToken;
                AttrBag expr = frame.attrAtOccurrence(NonTerminal.EXPR, 0);
                if (lhsTok == null) {
                    return;
                }
                SymbolEntry sym = symbolTable.lookup(lhsTok.lexeme());
                if (sym == null) {
                    semanticError(lhsTok, "undeclared identifier '" + lhsTok.lexeme() + "'");
                    return;
                }
                if (sym.kind() == SymbolKind.FUNCTION) {
                    semanticError(lhsTok, "cannot assign to function '" + lhsTok.lexeme() + "'");
                    return;
                }
                if (sym.type() != SlayType.ERR && expr.type != SlayType.ERR) {
                    if (!SlayType.isAssignable(sym.type(), expr.type)) {
                        semanticError(lhsTok, "cannot assign " + expr.type.label() + " to " + sym.type().label());
                    } else {
                        String rhsPlace = expr.place;
                        if (sym.type() == SlayType.DECIMAL && expr.type == SlayType.VIBE) {
                            String widened = tac.newTemp();
                            tac.emit(TacOp.I2F, rhsPlace, null, widened, lhsTok.line());
                            rhsPlace = widened;
                        }
                        tac.emit(TacOp.ASSIGN, rhsPlace, null, lhsTok.lexeme(), lhsTok.line());
                    }
                }
            }

            case ACT_CALL_STMT -> {
                Token fnTok = frame.lhs.inhToken;
                AttrBag args = frame.attrAtOccurrence(NonTerminal.ARGS_OPT, 0);
                checkAndEmitCall(fnTok, args, false, frame.lhs);
            }

            case ACT_SWAP_STMT -> {
                Token lhsTok = frame.lhs.inhToken;
                Token rhsTok = frame.tokenAtOccurrence(TokenType.ID, 0);
                if (lhsTok == null || rhsTok == null) {
                    return;
                }
                SymbolEntry left = symbolTable.lookup(lhsTok.lexeme());
                SymbolEntry right = symbolTable.lookup(rhsTok.lexeme());
                boolean ok = true;
                if (left == null) {
                    semanticError(lhsTok, "undeclared identifier '" + lhsTok.lexeme() + "'");
                    ok = false;
                } else if (left.kind() == SymbolKind.FUNCTION) {
                    semanticError(lhsTok, "swap needs two variables, got function '" + lhsTok.lexeme() + "'");
                    ok = false;
                }
                if (right == null) {
                    semanticError(rhsTok, "undeclared identifier '" + rhsTok.lexeme() + "'");
                    ok = false;
                } else if (right.kind() == SymbolKind.FUNCTION) {
                    semanticError(rhsTok, "swap needs two variables, got function '" + rhsTok.lexeme() + "'");
                    ok = false;
                }
                if (ok && left.type() != SlayType.ERR && right.type() != SlayType.ERR) {
                    if (left.type() != right.type()) {
                        semanticError(lhsTok, "cannot swap " + left.type().label() + " with " + right.type().label());
                    } else {
                        String tmp = tac.newTemp();
                        tac.emit(TacOp.ASSIGN, lhsTok.lexeme(), null, tmp, lhsTok.line());
                        tac.emit(TacOp.ASSIGN, rhsTok.lexeme(), null, lhsTok.lexeme(), lhsTok.line());
                        tac.emit(TacOp.ASSIGN, tmp, null, rhsTok.lexeme(), lhsTok.line());
                    }
                }
            }

            case ACT_ARGS_EMPTY -> {
                frame.lhs.typeList.clear();
                frame.lhs.nameList.clear();
                frame.lhs.placeList.clear();
            }

            case ACT_ARG_APPEND -> {
                AttrBag expr = frame.attrAtOccurrence(NonTerminal.EXPR, 0);
                AttrBag tail = pno == 27
                        ? frame.attrAtOccurrence(NonTerminal.ARG_TAIL, 0)
                        : frame.attrAtOccurrence(NonTerminal.ARG_TAIL, 0);
                if (pno == 27) {
                    frame.lhs.typeList.clear();
                    frame.lhs.placeList.clear();
                }
                frame.lhs.typeList.add(expr.type);
                frame.lhs.placeList.add(expr.place);
                if (tail != null) {
                    tail.typeList.clear();
                    tail.placeList.clear();
                    tail.typeList.addAll(frame.lhs.typeList);
                    tail.placeList.addAll(frame.lhs.placeList);
                }
            }

            case ACT_PRINT_FIRST -> {
                AttrBag expr = frame.attrAtOccurrence(NonTerminal.EXPR, 0);
                AttrBag tail = frame.attrAtOccurrence(NonTerminal.PRINT_TAIL, 0);
                if (expr.type == SlayType.VOID) {
                    semanticError(expr.token, "cannot print a void value");
                }
                tail.inPlace = expr.place;
                tail.inType = expr.type;
                tail.inhToken = expr.token;
                tail.placeList.clear();
                tail.placeList.add(expr.place);
            }

            case ACT_PRINT_ITEM -> {
                if (frame.lhs.intFlag == 0) {
                    // Multi-item output: emit write for the first item before subsequent items
                    int firstLine = frame.lhs.inhToken != null ? frame.lhs.inhToken.line() : 1;
                    if (!frame.lhs.inPlace.isEmpty() && frame.lhs.inType != SlayType.VOID) {
                        tac.emit(TacOp.WRITE, frame.lhs.inPlace, null, null, firstLine);
                    }
                }
                AttrBag expr = frame.attrAtOccurrence(NonTerminal.EXPR, 0);
                int line = expr.token != null ? expr.token.line() : 1;
                if (expr.type == SlayType.VOID) {
                    semanticError(expr.token, "cannot print a void value");
                } else if (!expr.place.isEmpty()) {
                    tac.emit(TacOp.WRITE, expr.place, null, null, line);
                }
                AttrBag nextTail = frame.attrAtOccurrence(NonTerminal.PRINT_TAIL, 0);
                nextTail.intFlag = 1;
                nextTail.inPlace = expr.place;
                nextTail.inType = expr.type;
                nextTail.inhToken = expr.token;
                frame.lhs.intFlag = 1;
            }

            case ACT_PRINT_END -> {
                Token kw = frame.tokenAtOccurrence(TokenType.SPILL, 0);
                int line = kw != null ? kw.line() : 1;
                AttrBag tail = frame.attrAtOccurrence(NonTerminal.PRINT_TAIL, 0);
                if (tail.intFlag == 0) {
                    // Single item: emit compact 'print x' matching Sections 5.3 & 7.4
                    if (tail.inType != SlayType.VOID && tail.inType != SlayType.ERR && !tail.inPlace.isEmpty()) {
                        tac.emit(TacOp.PRINT, tail.inPlace, null, null, line);
                    }
                } else {
                    tac.emit(TacOp.NEWLINE, null, null, null, line);
                }
            }

            case ACT_IF_COND -> {
                Token kw = frame.tokenAtOccurrence(TokenType.CLOCK, 0);
                AttrBag cond = frame.attrAtOccurrence(NonTerminal.EXPR, 0);
                int line = kw != null ? kw.line() : 1;
                requireMood(cond, "clock");
                String lElse = tac.newLabel();
                String lEnd = tac.newLabel();
                tac.emit(TacOp.IF_FALSE, cond.place, null, lElse, line);
                AttrBag elseOpt = frame.attrAtOccurrence(NonTerminal.ELSE_OPT, 0);
                elseOpt.label1 = lElse;
                elseOpt.label2 = lEnd;
            }

            case ACT_ELSE_START -> {
                Token kw = frame.tokenAtOccurrence(TokenType.PLOT_TWIST, 0);
                int line = kw != null ? kw.line() : 1;
                tac.emit(TacOp.GOTO, null, null, frame.lhs.label2, line);
                tac.emitLabel(frame.lhs.label1, line);
            }

            case ACT_IF_END_WITH_ELSE -> {
                tac.emitLabel(frame.lhs.label2, currentTokenLine());
            }

            case ACT_IF_END_NO_ELSE -> {
                tac.emitLabel(frame.lhs.label1, currentTokenLine());
            }

            case ACT_WHILE_BEGIN -> {
                Token kw = frame.tokenAtOccurrence(TokenType.ERA, 0);
                int line = kw != null ? kw.line() : 1;
                String lb = tac.newLabel();
                String le = tac.newLabel();
                frame.lhs.label1 = lb;
                frame.lhs.label2 = le;
                tac.emitLabel(lb, line);
            }

            case ACT_WHILE_COND -> {
                Token kw = frame.tokenAtOccurrence(TokenType.ERA, 0);
                int line = kw != null ? kw.line() : 1;
                AttrBag cond = frame.attrAtOccurrence(NonTerminal.EXPR, 0);
                requireMood(cond, "era");
                tac.emit(TacOp.IF_FALSE, cond.place, null, frame.lhs.label2, line);
                loopStack.push(new LoopLabels(frame.lhs.label1, frame.lhs.label2));
            }

            case ACT_WHILE_END -> {
                if (!loopStack.isEmpty()) {
                    loopStack.pop();
                }
                int line = currentTokenLine();
                tac.emit(TacOp.GOTO, null, null, frame.lhs.label1, line);
                tac.emitLabel(frame.lhs.label2, line);
            }

            case ACT_FOR_ENTER -> {
                Token kw = frame.tokenAtOccurrence(TokenType.MAIN_CHARACTER, 0);
                int line = kw != null ? kw.line() : 1;
                symbolTable.enterScope("for@" + line);
            }

            case ACT_FOR_INIT_ASSIGN -> {
                Token idTok = frame.tokenAtOccurrence(TokenType.ID, 0);
                AttrBag expr = frame.attrAtOccurrence(NonTerminal.EXPR, 0);
                if (idTok != null) {
                    SymbolEntry sym = symbolTable.lookup(idTok.lexeme());
                    if (sym == null) {
                        semanticError(idTok, "undeclared identifier '" + idTok.lexeme() + "'");
                    } else if (sym.kind() == SymbolKind.FUNCTION) {
                        semanticError(idTok, "cannot assign to function '" + idTok.lexeme() + "'");
                    } else if (!SlayType.isAssignable(sym.type(), expr.type)) {
                        semanticError(idTok, "cannot assign " + expr.type.label() + " to " + sym.type().label());
                    } else if (sym.type() != SlayType.ERR && expr.type != SlayType.ERR) {
                        String rhsPlace = expr.place;
                        if (sym.type() == SlayType.DECIMAL && expr.type == SlayType.VIBE) {
                            String widened = tac.newTemp();
                            tac.emit(TacOp.I2F, rhsPlace, null, widened, idTok.line());
                            rhsPlace = widened;
                        }
                        tac.emit(TacOp.ASSIGN, rhsPlace, null, idTok.lexeme(), idTok.line());
                    }
                }
            }

            case ACT_FOR_COND_BEGIN -> {
                int line = currentTokenLine();
                String lt = tac.newLabel();
                String lu = tac.newLabel();
                String lb = tac.newLabel();
                String le = tac.newLabel();
                frame.lhs.label1 = lt;
                frame.lhs.label2 = lu;
                frame.lhs.label3 = lb;
                frame.lhs.label4 = le;
                tac.emitLabel(lt, line);
            }

            case ACT_FOR_COND_CHECK -> {
                AttrBag cond = frame.attrAtOccurrence(NonTerminal.EXPR, 0);
                int line = cond.token != null ? cond.token.line() : currentTokenLine();
                requireMood(cond, "main_character");
                tac.emit(TacOp.IF_FALSE, cond.place, null, frame.lhs.label4, line);
                tac.emit(TacOp.GOTO, null, null, frame.lhs.label3, line);
                tac.emitLabel(frame.lhs.label2, line);
            }

            case ACT_FOR_UPDATE_CHECK -> {
                Token idTok = frame.tokenAtOccurrence(TokenType.ID, 0);
                AttrBag expr = frame.attrAtOccurrence(NonTerminal.EXPR, 0);
                if (idTok != null) {
                    SymbolEntry sym = symbolTable.lookup(idTok.lexeme());
                    if (sym == null) {
                        semanticError(idTok, "undeclared identifier '" + idTok.lexeme() + "'");
                    } else if (sym.kind() == SymbolKind.FUNCTION) {
                        semanticError(idTok, "cannot assign to function '" + idTok.lexeme() + "'");
                    } else if (!SlayType.isAssignable(sym.type(), expr.type)) {
                        semanticError(idTok, "cannot assign " + expr.type.label() + " to " + sym.type().label());
                    } else if (sym.type() != SlayType.ERR && expr.type != SlayType.ERR) {
                        String rhsPlace = expr.place;
                        if (sym.type() == SlayType.DECIMAL && expr.type == SlayType.VIBE) {
                            String widened = tac.newTemp();
                            tac.emit(TacOp.I2F, rhsPlace, null, widened, idTok.line());
                            rhsPlace = widened;
                        }
                        tac.emit(TacOp.ASSIGN, rhsPlace, null, idTok.lexeme(), idTok.line());
                    }
                }
            }

            case ACT_FOR_UPDATE_END -> {
                int line = currentTokenLine();
                tac.emit(TacOp.GOTO, null, null, frame.lhs.label1, line);
                tac.emitLabel(frame.lhs.label3, line);
                loopStack.push(new LoopLabels(frame.lhs.label2, frame.lhs.label4));
            }

            case ACT_FOR_END -> {
                if (!loopStack.isEmpty()) {
                    loopStack.pop();
                }
                int line = currentTokenLine();
                tac.emit(TacOp.GOTO, null, null, frame.lhs.label2, line);
                tac.emitLabel(frame.lhs.label4, line);
                symbolTable.exitScope();
            }

            case ACT_RETURN_EXPR -> {
                AttrBag expr = frame.attrAtOccurrence(NonTerminal.EXPR, 0);
                int line = expr.token != null ? expr.token.line() : currentTokenLine();
                if (currentFuncReturnType == null) {
                    semanticError(expr.token, "periodt outside a function");
                } else if (currentFuncReturnType == SlayType.VOID) {
                    semanticError(expr.token, "function has no return type");
                } else if (currentFuncReturnType != SlayType.ERR && expr.type != SlayType.ERR) {
                    if (!SlayType.isAssignable(currentFuncReturnType, expr.type)) {
                        semanticError(expr.token, "return type mismatch: expected " + currentFuncReturnType.label() + ", got " + expr.type.label());
                    } else {
                        String retPlace = expr.place;
                        if (currentFuncReturnType == SlayType.DECIMAL && expr.type == SlayType.VIBE) {
                            String widened = tac.newTemp();
                            tac.emit(TacOp.I2F, retPlace, null, widened, line);
                            retPlace = widened;
                        }
                        tac.emit(TacOp.RETURN, retPlace, null, null, line);
                    }
                }
            }

            case ACT_RETURN_VOID -> {
                int line = currentTokenLine();
                if (currentFuncReturnType == null) {
                    semanticErrorAtLine(line, "periodt outside a function");
                } else if (currentFuncReturnType != SlayType.VOID && currentFuncReturnType != SlayType.ERR) {
                    semanticErrorAtLine(line, "function must return a value");
                } else {
                    tac.emit(TacOp.RETURN, null, null, null, line);
                }
            }

            case ACT_BREAK_STMT -> {
                Token kw = frame.tokenAtOccurrence(TokenType.IM_OUT, 0);
                if (loopStack.isEmpty()) {
                    semanticError(kw, "im_out outside a loop");
                } else {
                    tac.emit(TacOp.GOTO, null, null, loopStack.peek().breakLabel(), kw != null ? kw.line() : 1);
                }
            }

            case ACT_CONTINUE_STMT -> {
                Token kw = frame.tokenAtOccurrence(TokenType.KEEP_SLIDING, 0);
                if (loopStack.isEmpty()) {
                    semanticError(kw, "keep_sliding outside a loop");
                } else {
                    tac.emit(TacOp.GOTO, null, null, loopStack.peek().continueLabel(), kw != null ? kw.line() : 1);
                }
            }

            case ACT_FUNC_PARAM -> {
                AttrBag type = frame.attrAtOccurrence(NonTerminal.TYPE, 0);
                Token idTok = frame.tokenAtOccurrence(TokenType.ID, 0);
                SlayType pType = type != null ? type.type : SlayType.ERR;
                if (pno == 49) {
                    frame.lhs.typeList.clear();
                    frame.lhs.nameList.clear();
                }
                if (idTok != null) {
                    if (frame.lhs.nameList.contains(idTok.lexeme())) {
                        semanticError(idTok, "duplicate parameter '" + idTok.lexeme() + "'");
                    } else {
                        frame.lhs.typeList.add(pType);
                        frame.lhs.nameList.add(idTok.lexeme());
                    }
                }
                AttrBag tail = frame.attrAtOccurrence(NonTerminal.PARAM_TAIL, 0);
                if (tail != null) {
                    tail.typeList.clear();
                    tail.nameList.clear();
                    tail.typeList.addAll(frame.lhs.typeList);
                    tail.nameList.addAll(frame.lhs.nameList);
                }
            }

            case ACT_FUNC_HEADER_DONE -> {
                Token bestieTok = frame.tokenAtOccurrence(TokenType.BESTIE, 0);
                Token fnTok = frame.tokenAtOccurrence(TokenType.ID, 0);
                AttrBag params = frame.attrAtOccurrence(NonTerminal.PARAMS_OPT, 0);
                AttrBag ret = frame.attrAtOccurrence(NonTerminal.RET_TYPE_OPT, 0);

                String fnName = fnTok != null ? fnTok.lexeme() : "<anon>";
                int line = fnTok != null ? fnTok.line() : (bestieTok != null ? bestieTok.line() : 1);
                int col = fnTok != null ? fnTok.column() : 1;

                boolean nested = symbolTable.currentLevel() != 0;
                if (nested) {
                    semanticError(bestieTok != null ? bestieTok : fnTok, "functions can only be defined at global level");
                }

                SlayType retType = ret.hasValue ? ret.type : SlayType.VOID;
                if (!nested && fnTok != null) {
                    SymbolEntry existing = symbolTable.lookupGlobalScope(fnName);
                    if (existing != null) {
                        semanticError(fnTok, "redefinition of function '" + fnName + "'");
                    } else {
                        symbolTable.declareInGlobal(new SymbolEntry(
                                fnName,
                                retType,
                                SymbolKind.FUNCTION,
                                0,
                                "global",
                                line,
                                col,
                                params.typeList,
                                params.nameList,
                                false
                        ));
                    }
                }

                currentFuncErroneous = nested;
                currentFuncName = fnName;
                currentFuncReturnType = retType;
                currentFuncHeaderLine = line;
                currentFuncParamTypes.clear();
                currentFuncParamTypes.addAll(params.typeList);
                currentFuncParamNames.clear();
                currentFuncParamNames.addAll(params.nameList);

                symbolTable.enterScope("func:" + fnName);
                for (int i = 0; i < params.nameList.size(); i++) {
                    String pName = params.nameList.get(i);
                    SlayType pType = params.typeList.get(i);
                    symbolTable.declare(new SymbolEntry(
                            pName,
                            pType,
                            SymbolKind.PARAMETER,
                            symbolTable.currentLevel(),
                            symbolTable.currentScopeName(),
                            line,
                            col,
                            List.of(),
                            List.of(),
                            pType == SlayType.ERR
                    ));
                }
                tac.beginFunctionBlock();
            }

            case ACT_FUNC_END -> {
                int endLine = currentTokenLine();
                symbolTable.exitScope();
                tac.endFunctionBlock(currentFuncName, currentFuncParamNames.size(), currentFuncParamNames,
                        currentFuncHeaderLine, endLine);
                currentFuncReturnType = null;
                currentFuncName = null;
                currentFuncErroneous = false;
            }

            // Expressions
            case ACT_OR_MID -> {
                int line = currentTokenLine();
                String t = tac.newTemp();
                String lTrue = tac.newLabel();
                frame.lhs.place = t;
                frame.lhs.label1 = lTrue;
                tac.emit(TacOp.ASSIGN, frame.lhs.inPlace, null, t, line);
                tac.emit(TacOp.IF_TRUE, t, null, lTrue, line);
            }

            case ACT_OR_END -> {
                if (pno == 54 || pno == 53) {
                    AttrBag tail = frame.attrAtOccurrence(NonTerminal.OR_TAIL, 0);
                    copySynth(tail, frame.lhs);
                }
            }

            case ACT_AND_MID -> {
                int line = currentTokenLine();
                String t = tac.newTemp();
                String lFalse = tac.newLabel();
                frame.lhs.place = t;
                frame.lhs.label1 = lFalse;
                tac.emit(TacOp.ASSIGN, frame.lhs.inPlace, null, t, line);
                tac.emit(TacOp.IF_FALSE, t, null, lFalse, line);
            }

            case ACT_AND_END -> {
                if (pno == 57 || pno == 56) {
                    AttrBag tail = frame.attrAtOccurrence(NonTerminal.AND_TAIL, 0);
                    copySynth(tail, frame.lhs);
                }
            }

            case ACT_EQ_END -> {
                AttrBag rhs = frame.attrAtOccurrence(NonTerminal.REL_EXPR, 0);
                Token opTok = pno == 60
                        ? frame.tokenAtOccurrence(TokenType.EQ, 0)
                        : frame.tokenAtOccurrence(TokenType.NE, 0);
                int line = opTok != null ? opTok.line() : 1;
                SlayType leftT = frame.lhs.inType;
                SlayType rightT = rhs.type;
                if (leftT == SlayType.ERR || rightT == SlayType.ERR) {
                    frame.lhs.type = SlayType.ERR;
                    frame.lhs.token = opTok;
                    return;
                }
                boolean compatible = (leftT == rightT && leftT != SlayType.VOID)
                        || (leftT.isNumeric() && rightT.isNumeric());
                if (!compatible) {
                    semanticError(opTok, "cannot compare " + leftT.label() + " and " + rightT.label());
                    frame.lhs.type = SlayType.ERR;
                    return;
                }
                String lPlace = frame.lhs.inPlace;
                String rPlace = rhs.place;
                if (leftT.isNumeric() && rightT.isNumeric() && leftT != rightT) {
                    if (leftT == SlayType.VIBE) {
                        String tmp = tac.newTemp();
                        tac.emit(TacOp.I2F, lPlace, null, tmp, line);
                        lPlace = tmp;
                    } else {
                        String tmp = tac.newTemp();
                        tac.emit(TacOp.I2F, rPlace, null, tmp, line);
                        rPlace = tmp;
                    }
                }
                String res = tac.newTemp();
                tac.emit(pno == 60 ? TacOp.EQ : TacOp.NE, lPlace, rPlace, res, line);
                frame.lhs.type = SlayType.MOOD;
                frame.lhs.place = res;
                frame.lhs.token = opTok;
            }

            case ACT_REL_END -> {
                AttrBag rhs = frame.attrAtOccurrence(NonTerminal.ADD_EXPR, 0);
                TokenType opType = switch (pno) {
                    case 64 -> TokenType.LT;
                    case 65 -> TokenType.GT;
                    case 66 -> TokenType.LE;
                    default -> TokenType.GE;
                };
                Token opTok = frame.tokenAtOccurrence(opType, 0);
                int line = opTok != null ? opTok.line() : 1;
                SlayType leftT = frame.lhs.inType;
                SlayType rightT = rhs.type;
                if (leftT == SlayType.ERR || rightT == SlayType.ERR) {
                    frame.lhs.type = SlayType.ERR;
                    frame.lhs.token = opTok;
                    return;
                }
                if (!leftT.isNumeric() || !rightT.isNumeric()) {
                    semanticError(opTok, "relational operator '" + opType.representation() + "' requires numeric operands, got " + leftT.label() + " and " + rightT.label());
                    frame.lhs.type = SlayType.ERR;
                    return;
                }
                String lPlace = frame.lhs.inPlace;
                String rPlace = rhs.place;
                if (leftT != rightT) {
                    if (leftT == SlayType.VIBE) {
                        String tmp = tac.newTemp();
                        tac.emit(TacOp.I2F, lPlace, null, tmp, line);
                        lPlace = tmp;
                    } else {
                        String tmp = tac.newTemp();
                        tac.emit(TacOp.I2F, rPlace, null, tmp, line);
                        rPlace = tmp;
                    }
                }
                TacOp tacOp = switch (pno) {
                    case 64 -> TacOp.LT;
                    case 65 -> TacOp.GT;
                    case 66 -> TacOp.LE;
                    default -> TacOp.GE;
                };
                String res = tac.newTemp();
                tac.emit(tacOp, lPlace, rPlace, res, line);
                frame.lhs.type = SlayType.MOOD;
                frame.lhs.place = res;
                frame.lhs.token = opTok;
            }

            case ACT_ADD_END -> {
                AttrBag rhs = frame.attrAtOccurrence(NonTerminal.MUL_EXPR, 0);
                AttrBag nextTail = frame.attrAtOccurrence(NonTerminal.ADD_TAIL, 0);
                Token opTok = pno == 70
                        ? frame.tokenAtOccurrence(TokenType.PLUS, 0)
                        : frame.tokenAtOccurrence(TokenType.MINUS, 0);
                int line = opTok != null ? opTok.line() : 1;
                SlayType leftT = frame.lhs.inType;
                SlayType rightT = rhs.type;

                SlayType resultT;
                String resPlace = "";
                if (leftT == SlayType.ERR || rightT == SlayType.ERR) {
                    resultT = SlayType.ERR;
                } else if (pno == 70 && leftT == SlayType.TEA && rightT == SlayType.TEA) {
                    resultT = SlayType.TEA;
                    resPlace = tac.newTemp();
                    tac.emit(TacOp.ADD, frame.lhs.inPlace, rhs.place, resPlace, line);
                } else if (leftT.isNumeric() && rightT.isNumeric()) {
                    resultT = SlayType.widenNumeric(leftT, rightT);
                    String lPlace = frame.lhs.inPlace;
                    String rPlace = rhs.place;
                    if (resultT == SlayType.DECIMAL) {
                        if (leftT == SlayType.VIBE) {
                            String w = tac.newTemp();
                            tac.emit(TacOp.I2F, lPlace, null, w, line);
                            lPlace = w;
                        }
                        if (rightT == SlayType.VIBE) {
                            String w = tac.newTemp();
                            tac.emit(TacOp.I2F, rPlace, null, w, line);
                            rPlace = w;
                        }
                    }
                    resPlace = tac.newTemp();
                    tac.emit(pno == 70 ? TacOp.ADD : TacOp.SUB, lPlace, rPlace, resPlace, line);
                } else {
                    String verb = pno == 70 ? "add" : "subtract";
                    semanticError(opTok, "cannot " + verb + " " + leftT.label() + " and " + rightT.label());
                    resultT = SlayType.ERR;
                }
                nextTail.inType = resultT;
                nextTail.inPlace = resPlace;
                nextTail.inhToken = opTok;
            }

            case ACT_MUL_END -> {
                AttrBag rhs = frame.attrAtOccurrence(NonTerminal.UNARY, 0);
                AttrBag nextTail = frame.attrAtOccurrence(NonTerminal.MUL_TAIL, 0);
                TokenType opType = switch (pno) {
                    case 74 -> TokenType.STAR;
                    case 75 -> TokenType.SLASH;
                    default -> TokenType.PCT;
                };
                Token opTok = frame.tokenAtOccurrence(opType, 0);
                int line = opTok != null ? opTok.line() : 1;
                SlayType leftT = frame.lhs.inType;
                SlayType rightT = rhs.type;

                SlayType resultT;
                String resPlace = "";
                if (leftT == SlayType.ERR || rightT == SlayType.ERR) {
                    resultT = SlayType.ERR;
                } else if (pno == 76) {
                    if (leftT != SlayType.VIBE || rightT != SlayType.VIBE) {
                        semanticError(opTok, "operands of % must be vibe");
                        resultT = SlayType.ERR;
                    } else {
                        resultT = SlayType.VIBE;
                        resPlace = tac.newTemp();
                        tac.emit(TacOp.MOD, frame.lhs.inPlace, rhs.place, resPlace, line);
                    }
                } else if (leftT.isNumeric() && rightT.isNumeric()) {
                    resultT = SlayType.widenNumeric(leftT, rightT);
                    String lPlace = frame.lhs.inPlace;
                    String rPlace = rhs.place;
                    if (resultT == SlayType.DECIMAL) {
                        if (leftT == SlayType.VIBE) {
                            String w = tac.newTemp();
                            tac.emit(TacOp.I2F, lPlace, null, w, line);
                            lPlace = w;
                        }
                        if (rightT == SlayType.VIBE) {
                            String w = tac.newTemp();
                            tac.emit(TacOp.I2F, rPlace, null, w, line);
                            rPlace = w;
                        }
                    }
                    resPlace = tac.newTemp();
                    tac.emit(pno == 74 ? TacOp.MUL : TacOp.DIV, lPlace, rPlace, resPlace, line);
                } else {
                    semanticError(opTok, "arithmetic operator '" + opType.representation() + "' requires numeric operands, got " + leftT.label() + " and " + rightT.label());
                    resultT = SlayType.ERR;
                }
                nextTail.inType = resultT;
                nextTail.inPlace = resPlace;
                nextTail.inhToken = opTok;
            }

            case ACT_UNARY_NOT -> {
                Token opTok = frame.tokenAtOccurrence(TokenType.NOT, 0);
                AttrBag inner = frame.attrAtOccurrence(NonTerminal.UNARY, 0);
                int line = opTok != null ? opTok.line() : 1;
                if (inner.type == SlayType.ERR) {
                    frame.lhs.type = SlayType.ERR;
                } else if (inner.type != SlayType.MOOD) {
                    semanticError(opTok, "operator '!' requires mood, got " + inner.type.label());
                    frame.lhs.type = SlayType.ERR;
                } else {
                    String res = tac.newTemp();
                    tac.emit(TacOp.NOT, inner.place, null, res, line);
                    frame.lhs.type = SlayType.MOOD;
                    frame.lhs.place = res;
                    frame.lhs.token = opTok;
                }
            }

            case ACT_UNARY_NEG -> {
                Token opTok = frame.tokenAtOccurrence(TokenType.MINUS, 0);
                AttrBag inner = frame.attrAtOccurrence(NonTerminal.UNARY, 0);
                int line = opTok != null ? opTok.line() : 1;
                if (inner.type == SlayType.ERR) {
                    frame.lhs.type = SlayType.ERR;
                } else if (!inner.type.isNumeric()) {
                    semanticError(opTok, "unary '-' requires vibe or decimal, got " + inner.type.label());
                    frame.lhs.type = SlayType.ERR;
                } else {
                    String res = tac.newTemp();
                    tac.emit(TacOp.NEG, inner.place, null, res, line);
                    frame.lhs.type = inner.type;
                    frame.lhs.place = res;
                    frame.lhs.token = opTok;
                }
            }

            case ACT_PRIMARY_ID_TAIL -> {
                AttrBag tail = frame.attrAtOccurrence(NonTerminal.CALL_TAIL, 0);
                frame.lhs.type = tail.type;
                frame.lhs.place = tail.place;
                frame.lhs.token = tail.token;
            }

            case ACT_CALL_TAIL_CALL -> {
                Token fnTok = frame.lhs.inhToken;
                AttrBag args = frame.attrAtOccurrence(NonTerminal.ARGS_OPT, 0);
                checkAndEmitCall(fnTok, args, true, frame.lhs);
            }

            case ACT_CALL_TAIL_VAR -> {
                Token idTok = frame.lhs.inhToken;
                frame.lhs.token = idTok;
                if (idTok == null) {
                    frame.lhs.type = SlayType.ERR;
                    return;
                }
                SymbolEntry sym = symbolTable.lookup(idTok.lexeme());
                if (sym == null) {
                    semanticError(idTok, "undeclared identifier '" + idTok.lexeme() + "'");
                    frame.lhs.type = SlayType.ERR;
                } else if (sym.kind() == SymbolKind.FUNCTION) {
                    semanticError(idTok, "function '" + idTok.lexeme() + "' used without a call");
                    frame.lhs.type = SlayType.ERR;
                } else {
                    frame.lhs.type = sym.type();
                    frame.lhs.place = idTok.lexeme();
                }
            }

            case ACT_PRIMARY_INT -> {
                Token lit = frame.tokenAtOccurrence(TokenType.INT_LIT, 0);
                frame.lhs.type = SlayType.VIBE;
                frame.lhs.place = lit.literalValue();
                frame.lhs.token = lit;
            }

            case ACT_PRIMARY_DEC -> {
                Token lit = frame.tokenAtOccurrence(TokenType.DEC_LIT, 0);
                frame.lhs.type = SlayType.DECIMAL;
                frame.lhs.place = lit.literalValue();
                frame.lhs.token = lit;
            }

            case ACT_PRIMARY_STR -> {
                Token lit = frame.tokenAtOccurrence(TokenType.STR_LIT, 0);
                frame.lhs.type = SlayType.TEA;
                frame.lhs.place = lit.lexeme();
                frame.lhs.token = lit;
            }

            case ACT_PRIMARY_SLAY -> {
                Token lit = frame.tokenAtOccurrence(TokenType.SLAY, 0);
                frame.lhs.type = SlayType.MOOD;
                frame.lhs.place = "slay";
                frame.lhs.token = lit;
            }

            case ACT_PRIMARY_FLOP -> {
                Token lit = frame.tokenAtOccurrence(TokenType.FLOP, 0);
                frame.lhs.type = SlayType.MOOD;
                frame.lhs.place = "flop";
                frame.lhs.token = lit;
            }

            case ACT_PRIMARY_GHOSTED -> {
                Token lit = frame.tokenAtOccurrence(TokenType.GHOSTED, 0);
                frame.lhs.type = SlayType.TEA;
                frame.lhs.place = "ghosted";
                frame.lhs.token = lit;
            }

            case ACT_PROMPT_EXPR -> {
                AttrBag expr = frame.attrAtOccurrence(NonTerminal.EXPR, 0);
                frame.lhs.hasValue = true;
                frame.lhs.type = expr.type;
                frame.lhs.place = expr.place;
                frame.lhs.token = expr.token;
            }

            case ACT_PROMPT_EMPTY -> {
                frame.lhs.hasValue = false;
                frame.lhs.type = SlayType.VOID;
                frame.lhs.place = "";
            }

            case ACT_PRIMARY_TEA_TIME -> {
                Token kw = frame.tokenAtOccurrence(TokenType.TEA_TIME, 0);
                int line = kw != null ? kw.line() : 1;
                AttrBag prompt = frame.attrAtOccurrence(NonTerminal.PROMPT_OPT, 0);
                if (prompt.hasValue) {
                    if (prompt.type != SlayType.ERR && prompt.type != SlayType.TEA) {
                        semanticError(prompt.token != null ? prompt.token : kw,
                                "tea_time prompt must be tea, got " + prompt.type.label());
                    } else if (prompt.type == SlayType.TEA && !prompt.place.isEmpty()) {
                        tac.emit(TacOp.WRITE, prompt.place, null, null, line);
                    }
                }
                String res = tac.newTemp();
                tac.emit(TacOp.INPUT, null, null, res, line);
                frame.lhs.type = SlayType.TEA;
                frame.lhs.place = res;
                frame.lhs.token = kw;
            }

            case ACT_TO_VIBE -> {
                Token kw = frame.tokenAtOccurrence(TokenType.TO_VIBE, 0);
                AttrBag expr = frame.attrAtOccurrence(NonTerminal.EXPR, 0);
                int line = kw != null ? kw.line() : 1;
                if (expr.type == SlayType.ERR) {
                    frame.lhs.type = SlayType.ERR;
                } else if (expr.type != SlayType.TEA) {
                    semanticError(kw, "to_vibe needs tea, got " + expr.type.label());
                    frame.lhs.type = SlayType.ERR;
                } else {
                    String res = tac.newTemp();
                    tac.emit(TacOp.S2I, expr.place, null, res, line);
                    frame.lhs.type = SlayType.VIBE;
                    frame.lhs.place = res;
                    frame.lhs.token = kw;
                }
            }

            case ACT_TO_DECIMAL -> {
                Token kw = frame.tokenAtOccurrence(TokenType.TO_DECIMAL, 0);
                AttrBag expr = frame.attrAtOccurrence(NonTerminal.EXPR, 0);
                int line = kw != null ? kw.line() : 1;
                if (expr.type == SlayType.ERR) {
                    frame.lhs.type = SlayType.ERR;
                } else if (expr.type != SlayType.TEA) {
                    semanticError(kw, "to_decimal needs tea, got " + expr.type.label());
                    frame.lhs.type = SlayType.ERR;
                } else {
                    String res = tac.newTemp();
                    tac.emit(TacOp.S2F, expr.place, null, res, line);
                    frame.lhs.type = SlayType.DECIMAL;
                    frame.lhs.place = res;
                    frame.lhs.token = kw;
                }
            }

            case ACT_PASS_SYNTH -> handlePassSynth(frame, pno);
        }
    }

    private void handlePassSynth(ProdFrame frame, int pno) {
        switch (pno) {
            case 17, 18, 19, 20 -> {
                if (frame.lhs.token == null) {
                    Token kw = frame.tokens[0];
                    frame.lhs.token = kw;
                    frame.lhs.type = switch (pno) {
                        case 17 -> SlayType.VIBE;
                        case 18 -> SlayType.TEA;
                        case 19 -> SlayType.DECIMAL;
                        default -> SlayType.MOOD;
                    };
                }
            }
            case 25, 47 -> {
                NonTerminal srcNt = pno == 25 ? NonTerminal.ARG_LIST : NonTerminal.PARAM_LIST;
                AttrBag src = frame.attrAtOccurrence(srcNt, 0);
                frame.lhs.typeList.clear();
                frame.lhs.nameList.clear();
                frame.lhs.placeList.clear();
                frame.lhs.typeList.addAll(src.typeList);
                frame.lhs.nameList.addAll(src.nameList);
                frame.lhs.placeList.addAll(src.placeList);
            }
            case 27, 28, 49, 50 -> {
                NonTerminal tailNt = (pno == 27 || pno == 28) ? NonTerminal.ARG_TAIL : NonTerminal.PARAM_TAIL;
                AttrBag tail = frame.attrAtOccurrence(tailNt, 0);
                frame.lhs.typeList.clear();
                frame.lhs.nameList.clear();
                frame.lhs.placeList.clear();
                frame.lhs.typeList.addAll(tail.typeList);
                frame.lhs.nameList.addAll(tail.nameList);
                frame.lhs.placeList.addAll(tail.placeList);
            }
            case 29, 51, 95 -> {
                frame.lhs.type = frame.lhs.inType;
                frame.lhs.place = frame.lhs.inPlace;
                frame.lhs.token = frame.lhs.inhToken;
            }
            case 45 -> {
                AttrBag type = frame.attrAtOccurrence(NonTerminal.TYPE, 0);
                frame.lhs.hasValue = true;
                frame.lhs.type = type.type;
                frame.lhs.token = type.token;
            }
            case 46 -> {
                frame.lhs.hasValue = false;
                frame.lhs.type = SlayType.VOID;
            }
            case 52 -> {
                AttrBag orExpr = frame.attrAtOccurrence(NonTerminal.OR_EXPR, 0);
                copySynth(orExpr, frame.lhs);
            }
            case 53, 56 -> {
                // Propagate left operand down to tail as inherited
                if (frame.lhs.inType == SlayType.ERR && frame.lhs.inPlace.isEmpty()) {
                    NonTerminal leftNt = pno == 53 ? NonTerminal.AND_EXPR : NonTerminal.EQ_EXPR;
                    NonTerminal tailNt = pno == 53 ? NonTerminal.OR_TAIL : NonTerminal.AND_TAIL;
                    AttrBag left = frame.attrAtOccurrence(leftNt, 0);
                    AttrBag tail = frame.attrAtOccurrence(tailNt, 0);
                    tail.inType = left.type;
                    tail.inPlace = left.place;
                    tail.inhToken = left.token;
                }
            }
            case 54, 57 -> {
                // After AND_EXPR/EQ_EXPR finishes in OrTail/AndTail, copy current value to nested tail BEFORE nested expands?
                // Actually ACT_OR_MID already ran; ACT_OR_END handles emit & copies into OR_TAIL1! Wait: in 54,
                // OR_TAIL -> '||' {ACT_OR_MID} AND_EXPR {ACT_PASS_SYNTH} OR_TAIL1 {ACT_OR_END}
                // Wait: in 54 we had ACT_OR_MID before AND_EXPR, ACT_PASS_SYNTH before OR_TAIL1, ACT_OR_END after OR_TAIL1!
                // Let's handle 54/57 short-circuit emission right here in ACT_PASS_SYNTH before OR_TAIL1/AND_TAIL1 expands,
                // and let ACT_OR_END/ACT_AND_END merely copy the final tail synth up!
                handleLogicalMidEmit(frame, pno);
            }
            case 55, 58, 62, 68, 72, 77 -> {
                frame.lhs.type = frame.lhs.inType;
                frame.lhs.place = frame.lhs.inPlace;
                frame.lhs.token = frame.lhs.inhToken;
            }
            case 59, 63, 69, 73 -> {
                NonTerminal leftNt = switch (pno) {
                    case 59 -> NonTerminal.REL_EXPR;
                    case 63 -> NonTerminal.ADD_EXPR;
                    case 69 -> NonTerminal.MUL_EXPR;
                    default -> NonTerminal.UNARY;
                };
                NonTerminal tailNt = switch (pno) {
                    case 59 -> NonTerminal.EQ_TAIL;
                    case 63 -> NonTerminal.REL_TAIL;
                    case 69 -> NonTerminal.ADD_TAIL;
                    default -> NonTerminal.MUL_TAIL;
                };
                AttrBag left = frame.attrAtOccurrence(leftNt, 0);
                AttrBag tail = frame.attrAtOccurrence(tailNt, 0);
                // First ACT_PASS_SYNTH sits between left and tail; second sits at end of production
                if (frame.lhs.label1.isEmpty()) {
                    frame.lhs.label1 = "pass";
                    tail.inType = left.type;
                    tail.inPlace = left.place;
                    tail.inhToken = left.token;
                } else {
                    copySynth(tail, frame.lhs);
                }
            }
            case 70, 71 -> {
                AttrBag tail = frame.attrAtOccurrence(NonTerminal.ADD_TAIL, 0);
                copySynth(tail, frame.lhs);
            }
            case 74, 75, 76 -> {
                AttrBag tail = frame.attrAtOccurrence(NonTerminal.MUL_TAIL, 0);
                copySynth(tail, frame.lhs);
            }
            case 80 -> {
                AttrBag p = frame.attrAtOccurrence(NonTerminal.PRIMARY, 0);
                copySynth(p, frame.lhs);
            }
            case 88 -> {
                AttrBag e = frame.attrAtOccurrence(NonTerminal.EXPR, 0);
                copySynth(e, frame.lhs);
            }
            case 94 -> {
                AttrBag t = frame.attrAtOccurrence(NonTerminal.PRINT_TAIL, 0);
                copySynth(t, frame.lhs);
            }
            default -> {
            }
        }
    }

    private void handleLogicalMidEmit(ProdFrame frame, int pno) {
        if (pno == 54) {
            AttrBag rhs = frame.attrAtOccurrence(NonTerminal.AND_EXPR, 0);
            AttrBag nextTail = frame.attrAtOccurrence(NonTerminal.OR_TAIL, 0);
            int line = rhs.token != null ? rhs.token.line() : currentTokenLine();
            SlayType leftT = frame.lhs.inType;
            SlayType rightT = rhs.type;
            SlayType resT;
            if (leftT == SlayType.ERR || rightT == SlayType.ERR) {
                resT = SlayType.ERR;
            } else if (leftT != SlayType.MOOD || rightT != SlayType.MOOD) {
                semanticError(rhs.token, "operands of || must be mood, got " + leftT.label() + " and " + rightT.label());
                resT = SlayType.ERR;
            } else {
                resT = SlayType.MOOD;
                tac.emit(TacOp.ASSIGN, rhs.place, null, frame.lhs.place, line);
            }
            tac.emitLabel(frame.lhs.label1, line);
            nextTail.inType = resT;
            nextTail.inPlace = frame.lhs.place;
            nextTail.inhToken = rhs.token;
        } else if (pno == 57) {
            AttrBag rhs = frame.attrAtOccurrence(NonTerminal.EQ_EXPR, 0);
            AttrBag nextTail = frame.attrAtOccurrence(NonTerminal.AND_TAIL, 0);
            int line = rhs.token != null ? rhs.token.line() : currentTokenLine();
            SlayType leftT = frame.lhs.inType;
            SlayType rightT = rhs.type;
            SlayType resT;
            if (leftT == SlayType.ERR || rightT == SlayType.ERR) {
                resT = SlayType.ERR;
            } else if (leftT != SlayType.MOOD || rightT != SlayType.MOOD) {
                semanticError(rhs.token, "operands of && must be mood, got " + leftT.label() + " and " + rightT.label());
                resT = SlayType.ERR;
            } else {
                resT = SlayType.MOOD;
                tac.emit(TacOp.ASSIGN, rhs.place, null, frame.lhs.place, line);
            }
            tac.emitLabel(frame.lhs.label1, line);
            nextTail.inType = resT;
            nextTail.inPlace = frame.lhs.place;
            nextTail.inhToken = rhs.token;
        }
    }

    private void checkAndEmitCall(Token fnTok, AttrBag args, boolean inExpr, AttrBag resultAttrs) {
        resultAttrs.token = fnTok;
        if (fnTok == null) {
            resultAttrs.type = SlayType.ERR;
            return;
        }
        SymbolEntry sym = symbolTable.lookup(fnTok.lexeme());
        if (sym == null) {
            semanticError(fnTok, "undeclared function '" + fnTok.lexeme() + "'");
            resultAttrs.type = SlayType.ERR;
            return;
        }
        if (sym.kind() != SymbolKind.FUNCTION) {
            semanticError(fnTok, "'" + fnTok.lexeme() + "' is not a function");
            resultAttrs.type = SlayType.ERR;
            return;
        }
        int expected = sym.paramTypes().size();
        int got = args.typeList.size();
        if (expected != got) {
            semanticError(fnTok, fnTok.lexeme() + " expects " + expected + " arguments, got " + got);
            resultAttrs.type = SlayType.ERR;
            return;
        }
        boolean argErr = false;
        List<String> finalArgPlaces = new ArrayList<>(got);
        for (int i = 0; i < got; i++) {
            SlayType pt = sym.paramTypes().get(i);
            SlayType at = args.typeList.get(i);
            String place = args.placeList.get(i);
            if (pt == SlayType.ERR || at == SlayType.ERR) {
                argErr = true;
            } else if (!SlayType.isAssignable(pt, at)) {
                semanticError(fnTok, "argument " + (i + 1) + " of " + fnTok.lexeme() + ": expected " + pt.label() + ", got " + at.label());
                argErr = true;
            } else if (pt == SlayType.DECIMAL && at == SlayType.VIBE) {
                String widened = tac.newTemp();
                tac.emit(TacOp.I2F, place, null, widened, fnTok.line());
                place = widened;
            }
            finalArgPlaces.add(place);
        }
        if (inExpr && sym.type() == SlayType.VOID) {
            semanticError(fnTok, "void function '" + fnTok.lexeme() + "' used in an expression");
            resultAttrs.type = SlayType.ERR;
            return;
        }
        if (argErr) {
            resultAttrs.type = SlayType.ERR;
            return;
        }
        for (String p : finalArgPlaces) {
            tac.emit(TacOp.PARAM, p, null, null, fnTok.line());
        }
        if (sym.type() == SlayType.VOID) {
            tac.emit(TacOp.CALL, fnTok.lexeme(), Integer.toString(got), null, fnTok.line());
            resultAttrs.type = SlayType.VOID;
            resultAttrs.place = "";
        } else {
            String tmp = tac.newTemp();
            tac.emit(TacOp.CALL, fnTok.lexeme(), Integer.toString(got), tmp, fnTok.line());
            resultAttrs.type = sym.type();
            resultAttrs.place = tmp;
        }
    }

    private void requireMood(AttrBag cond, String keyword) {
        if (cond.type != SlayType.ERR && cond.type != SlayType.MOOD) {
            semanticError(cond.token, "condition of " + keyword + " must be mood, got " + cond.type.label());
        }
    }

    private void semanticError(Token tok, String message) {
        if (tok == null) {
            semanticErrorAtLine(currentTokenLine(), message);
            return;
        }
        diagnostics.error(Diagnostic.Kind.SEMANTIC, tok.line(), tok.column(), tok.length(), message);
    }

    private void semanticErrorAtLine(int line, String message) {
        diagnostics.error(Diagnostic.Kind.SEMANTIC, line, 1, 1, message);
    }

    private static boolean isGhostedLiteral(AttrBag expr) {
        return expr.token != null && expr.token.type() == TokenType.GHOSTED;
    }

    private static void copySynth(AttrBag src, AttrBag dst) {
        dst.type = src.type;
        dst.place = src.place;
        dst.hasValue = src.hasValue;
        dst.token = src.token;
    }

    private static boolean isRelOp(TokenType t) {
        return t == TokenType.LT || t == TokenType.GT || t == TokenType.LE || t == TokenType.GE;
    }

    private static boolean isExprStart(TokenType t) {
        return t == TokenType.ID || t == TokenType.INT_LIT || t == TokenType.DEC_LIT
                || t == TokenType.STR_LIT || t == TokenType.SLAY || t == TokenType.FLOP
                || t == TokenType.GHOSTED || t == TokenType.LBR || t == TokenType.TEA_TIME
                || t == TokenType.TO_VIBE || t == TokenType.TO_DECIMAL
                || t == TokenType.NOT || t == TokenType.MINUS;
    }

    private void recordTrace(Deque<StackItem> stack, Token lookahead, String action,
                             int prodNo, String nt, String term) {
        if (stepCounter >= 25000) {
            return;
        }
        stepCounter++;
        String stackText = stack.stream()
                .map(StackItem::label)
                .limit(14)
                .collect(Collectors.joining(" ")) + (stack.size() > 14 ? " ..." : "");
        trace.add(new ParseTraceStep(
                stepCounter,
                stackText,
                ParseTraceStep.snapshotLookahead(lookahead),
                action,
                prodNo,
                nt,
                term,
                lookahead.line(),
                lookahead.column()
        ));
    }

    private Token peek() {
        return cursor < tokens.size() ? tokens.get(cursor) : tokens.get(tokens.size() - 1);
    }

    private void advance() {
        if (cursor < tokens.size() - 1) {
            cursor++;
        }
    }

    private int currentTokenLine() {
        return peek().line();
    }

    public record ParseResult(
            List<Diagnostic> diagnostics,
            List<ParseTraceStep> trace,
            List<SymbolEntry> symbols,
            List<slaylang.ir.Quadruple> quadruples,
            boolean hasErrors
    ) {
    }
}
