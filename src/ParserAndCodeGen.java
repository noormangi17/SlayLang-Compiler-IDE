import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Predictive LL(1) Parser, Panic-Mode & Phrase-Level Error Recovery Engine,
 * and L-Attributed Three-Address Code (TAC) Generator for SlayLang.
 * Implements all 93 LL(1) context-free grammar productions.
 */
public class ParserAndCodeGen {

    // ---- Trace & Diagnostic Data Models ----

    public static class ParseTraceEntry {
        private final int step;
        private final String action;
        private final String stackSnapshot;
        private final String lookahead;
        private final String production;

        public ParseTraceEntry(int step, String action, String stackSnapshot,
                               String lookahead, String production) {
            this.step = step;
            this.action = action;
            this.stackSnapshot = stackSnapshot;
            this.lookahead = lookahead;
            this.production = production;
        }

        public int getStep() { return step; }
        public String getAction() { return action; }
        public String getStackSnapshot() { return stackSnapshot; }
        public String getLookahead() { return lookahead; }
        public String getProduction() { return production; }
    }

    public static class SyntaxError {
        private final int line;
        private final int column;
        private final String message;
        private final String recoveryStrategy;

        public SyntaxError(int line, int column, String message, String recoveryStrategy) {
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

    public static class SemanticError {
        private final int line;
        private final int column;
        private final String message;
        private final String recoveryStrategy;

        public SemanticError(int line, int column, String message, String recoveryStrategy) {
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

    private static class ExprAttr {
        final String place;
        final String type;

        ExprAttr(String place, String type) {
            this.place = place;
            this.type = type;
        }
    }

    private static class LoopContext {
        final String continueLabel;
        final String breakLabel;

        LoopContext(String continueLabel, String breakLabel) {
            this.continueLabel = continueLabel;
            this.breakLabel = breakLabel;
        }
    }

    // ---- Complete 93-Production Catalog ----
    public static final String[] PRODUCTIONS = new String[94];
    static {
        PRODUCTIONS[1]  = "<Program> -> <StmtList>";
        PRODUCTIONS[2]  = "<StmtList> -> <Statement> <StmtList>";
        PRODUCTIONS[3]  = "<StmtList> -> ε";
        PRODUCTIONS[4]  = "<Statement> -> <VarDecl> 'nfs'";
        PRODUCTIONS[5]  = "<Statement> -> <OutputStmt>";
        PRODUCTIONS[6]  = "<Statement> -> <AssignOrCall>";
        PRODUCTIONS[7]  = "<Statement> -> <IfStmt>";
        PRODUCTIONS[8]  = "<Statement> -> <WhileLoop>";
        PRODUCTIONS[9]  = "<Statement> -> <ForLoop>";
        PRODUCTIONS[10] = "<Statement> -> <FuncDef>";
        PRODUCTIONS[11] = "<Statement> -> <JumpStmt>";
        PRODUCTIONS[12] = "<Statement> -> <Block>";
        PRODUCTIONS[13] = "<Block> -> '<<' <StmtList> '>>'";
        PRODUCTIONS[14] = "<VarDecl> -> <Type> ID <InitOpt>";
        PRODUCTIONS[15] = "<InitOpt> -> '<~' <Expr>";
        PRODUCTIONS[16] = "<InitOpt> -> ε";
        PRODUCTIONS[17] = "<Type> -> 'vibe'";
        PRODUCTIONS[18] = "<Type> -> 'tea'";
        PRODUCTIONS[19] = "<Type> -> 'decimal'";
        PRODUCTIONS[20] = "<Type> -> 'mood'";
        PRODUCTIONS[21] = "<AssignOrCall> -> ID <AssignTail>";
        PRODUCTIONS[22] = "<AssignTail> -> '<~' <Expr> 'nfs'";
        PRODUCTIONS[23] = "<AssignTail> -> '<:' <ArgsOpt> ':>' 'nfs'";
        PRODUCTIONS[24] = "<AssignTail> -> '<=>' ID 'nfs'";
        PRODUCTIONS[25] = "<ArgsOpt> -> <ArgList>";
        PRODUCTIONS[26] = "<ArgsOpt> -> ε";
        PRODUCTIONS[27] = "<ArgList> -> <Expr> <ArgTail>";
        PRODUCTIONS[28] = "<ArgTail> -> '~' <Expr> <ArgTail>";
        PRODUCTIONS[29] = "<ArgTail> -> ε";
        PRODUCTIONS[30] = "<OutputStmt> -> 'spill' '::' <Expr> '::' 'nfs'";
        PRODUCTIONS[31] = "<IfStmt> -> 'clock' '::' <Expr> '::' <Block> <ElseOpt>";
        PRODUCTIONS[32] = "<ElseOpt> -> 'plot_twist' <Block>";
        PRODUCTIONS[33] = "<ElseOpt> -> ε";
        PRODUCTIONS[34] = "<WhileLoop> -> 'era' '::' <Expr> '::' <Block>";
        PRODUCTIONS[35] = "<ForLoop> -> 'main_character' '::' <ForInit> '~' <Expr> '~' <ForUpdate> '::' <Block>";
        PRODUCTIONS[36] = "<ForInit> -> <VarDecl>";
        PRODUCTIONS[37] = "<ForInit> -> ID '<~' <Expr>";
        PRODUCTIONS[38] = "<ForUpdate> -> ID '<~' <Expr>";
        PRODUCTIONS[39] = "<JumpStmt> -> 'periodt' <ReturnVal> 'nfs'";
        PRODUCTIONS[40] = "<JumpStmt> -> 'im_out' 'nfs'";
        PRODUCTIONS[41] = "<JumpStmt> -> 'keep_sliding' 'nfs'";
        PRODUCTIONS[42] = "<ReturnVal> -> <Expr>";
        PRODUCTIONS[43] = "<ReturnVal> -> ε";
        PRODUCTIONS[44] = "<FuncDef> -> 'bestie' ID '<:' <ParamsOpt> ':>' <RetTypeOpt> <Block>";
        PRODUCTIONS[45] = "<RetTypeOpt> -> '->' <Type>";
        PRODUCTIONS[46] = "<RetTypeOpt> -> ε";
        PRODUCTIONS[47] = "<ParamsOpt> -> <ParamList>";
        PRODUCTIONS[48] = "<ParamsOpt> -> ε";
        PRODUCTIONS[49] = "<ParamList> -> <Type> ID <ParamTail>";
        PRODUCTIONS[50] = "<ParamTail> -> '~' <Type> ID <ParamTail>";
        PRODUCTIONS[51] = "<ParamTail> -> ε";
        PRODUCTIONS[52] = "<Expr> -> <OrExpr>";
        PRODUCTIONS[53] = "<OrExpr> -> <AndExpr> <OrTail>";
        PRODUCTIONS[54] = "<OrTail> -> '||' <AndExpr> <OrTail>";
        PRODUCTIONS[55] = "<OrTail> -> ε";
        PRODUCTIONS[56] = "<AndExpr> -> <EqExpr> <AndTail>";
        PRODUCTIONS[57] = "<AndTail> -> '&&' <EqExpr> <AndTail>";
        PRODUCTIONS[58] = "<AndTail> -> ε";
        PRODUCTIONS[59] = "<EqExpr> -> <RelExpr> <EqTail>";
        PRODUCTIONS[60] = "<EqTail> -> '==' <RelExpr>";
        PRODUCTIONS[61] = "<EqTail> -> '!=' <RelExpr>";
        PRODUCTIONS[62] = "<EqTail> -> ε";
        PRODUCTIONS[63] = "<RelExpr> -> <AddExpr> <RelTail>";
        PRODUCTIONS[64] = "<RelTail> -> '<' <AddExpr>";
        PRODUCTIONS[65] = "<RelTail> -> '>' <AddExpr>";
        PRODUCTIONS[66] = "<RelTail> -> '<=' <AddExpr>";
        PRODUCTIONS[67] = "<RelTail> -> '>=' <AddExpr>";
        PRODUCTIONS[68] = "<RelTail> -> ε";
        PRODUCTIONS[69] = "<AddExpr> -> <MulExpr> <AddTail>";
        PRODUCTIONS[70] = "<AddTail> -> '+' <MulExpr> <AddTail>";
        PRODUCTIONS[71] = "<AddTail> -> '-' <MulExpr> <AddTail>";
        PRODUCTIONS[72] = "<AddTail> -> ε";
        PRODUCTIONS[73] = "<MulExpr> -> <Unary> <MulTail>";
        PRODUCTIONS[74] = "<MulTail> -> '*' <Unary> <MulTail>";
        PRODUCTIONS[75] = "<MulTail> -> '/' <Unary> <MulTail>";
        PRODUCTIONS[76] = "<MulTail> -> '%' <Unary> <MulTail>";
        PRODUCTIONS[77] = "<MulTail> -> ε";
        PRODUCTIONS[78] = "<Unary> -> '!' <Unary>";
        PRODUCTIONS[79] = "<Unary> -> '-' <Unary>";
        PRODUCTIONS[80] = "<Unary> -> <Primary>";
        PRODUCTIONS[81] = "<Primary> -> ID <CallTail>";
        PRODUCTIONS[82] = "<Primary> -> INT_LIT";
        PRODUCTIONS[83] = "<Primary> -> DEC_LIT";
        PRODUCTIONS[84] = "<Primary> -> STR_LIT";
        PRODUCTIONS[85] = "<Primary> -> 'slay'";
        PRODUCTIONS[86] = "<Primary> -> 'flop'";
        PRODUCTIONS[87] = "<Primary> -> 'ghosted'";
        PRODUCTIONS[88] = "<Primary> -> '[' <Expr> ']'";
        PRODUCTIONS[89] = "<Primary> -> 'tea_time' '<:' ':>'";
        PRODUCTIONS[90] = "<CallTail> -> '<:' <ArgsOpt> ':>'";
        PRODUCTIONS[91] = "<CallTail> -> ε";
        PRODUCTIONS[92] = "<Primary> -> 'to_vibe' '<:' <Expr> ':>'";
        PRODUCTIONS[93] = "<Primary> -> 'to_decimal' '<:' <Expr> ':>'";
    }

    // Synchronizing token set (SYNC)
    private static final Set<TokenType> SYNC = EnumSet.of(
            TokenType.KW_NFS, TokenType.BLKO, TokenType.BLKC, TokenType.EOF,
            TokenType.KW_VIBE, TokenType.KW_TEA, TokenType.KW_DECIMAL, TokenType.KW_MOOD,
            TokenType.KW_SPILL, TokenType.KW_CLOCK, TokenType.KW_ERA,
            TokenType.KW_MAIN_CHARACTER, TokenType.KW_BESTIE,
            TokenType.KW_PERIODT, TokenType.KW_IM_OUT, TokenType.KW_KEEP_SLIDING
    );

    private static final Set<TokenType> STMT_STARTERS = EnumSet.of(
            TokenType.KW_VIBE, TokenType.KW_TEA, TokenType.KW_DECIMAL, TokenType.KW_MOOD,
            TokenType.KW_SPILL, TokenType.ID, TokenType.KW_CLOCK, TokenType.KW_ERA,
            TokenType.KW_MAIN_CHARACTER, TokenType.KW_BESTIE,
            TokenType.KW_PERIODT, TokenType.KW_IM_OUT, TokenType.KW_KEEP_SLIDING,
            TokenType.BLKO
    );

    private static final Set<TokenType> EXPR_STARTERS = EnumSet.of(
            TokenType.NOT, TokenType.MINUS, TokenType.ID, TokenType.INT_LIT,
            TokenType.DEC_LIT, TokenType.STR_LIT, TokenType.KW_SLAY, TokenType.KW_FLOP,
            TokenType.KW_GHOSTED, TokenType.LBR, TokenType.KW_TEA_TIME,
            TokenType.KW_TO_VIBE, TokenType.KW_TO_DECIMAL
    );

    private final List<Token> tokens;
    private final boolean hasLexicalErrors;
    private final SymbolTable symbolTable = new SymbolTable();
    private final List<ParseTraceEntry> trace = new ArrayList<>();
    private final List<SyntaxError> syntaxErrors = new ArrayList<>();
    private final List<SemanticError> semanticErrors = new ArrayList<>();

    // Separate TAC buffers so functions are emitted before main:
    private final List<TACInstruction> functionTac = new ArrayList<>();
    private final List<TACInstruction> mainTac = new ArrayList<>();
    private final List<TACInstruction> finalTac = new ArrayList<>();
    private boolean emittingToFunction = false;
    private String currentFuncReturnType = null;

    private final Deque<String> parseStack = new ArrayDeque<>();
    private final Deque<LoopContext> loopStack = new ArrayDeque<>();

    private int pos = 0;
    private int stepCounter = 0;
    private int tempCounter = 0;
    private int labelCounter = 0;
    private boolean suppressInCurrentStmt = false;

    public ParserAndCodeGen(List<Token> tokens, boolean hasLexicalErrors) {
        this.tokens = (tokens == null || tokens.isEmpty())
                ? Collections.singletonList(new Token(TokenType.EOF, "$", 1, 1))
                : tokens;
        this.hasLexicalErrors = hasLexicalErrors;
    }

    /**
     * Executes LL(1) predictive parsing, error recovery, symbol table construction,
     * and L-attributed TAC generation. Disables TAC output if any error occurred.
     */
    public void parse() {
        trace.clear();
        syntaxErrors.clear();
        semanticErrors.clear();
        functionTac.clear();
        mainTac.clear();
        finalTac.clear();
        parseStack.clear();
        loopStack.clear();
        pos = 0;
        stepCounter = 0;
        tempCounter = 0;
        labelCounter = 0;
        suppressInCurrentStmt = false;
        emittingToFunction = false;
        currentFuncReturnType = null;

        parseStack.push("$");
        parseStack.push("<Program>");

        parseProgram();

        // Check for trailing unexpected tokens before EOF
        while (lookahead().getType() != TokenType.EOF) {
            Token bad = lookahead();
            if (bad.getType() == TokenType.KW_PLOT_TWIST) {
                reportSyntaxError(bad,
                        String.format("Awkward plot_twist (Line %d): 'plot_twist' with no matching 'clock'!", bad.getLine()),
                        "Phrase-Level: Deleted orphan 'plot_twist'");
                advanceToken();
            } else {
                reportSyntaxError(bad,
                        String.format("Unexpected token '%s' (Line %d, Col %d): Not valid at top level.",
                                bad.getLexeme(), bad.getLine(), bad.getColumn()),
                        "Panic Mode: Skipped unexpected token");
                advanceToken();
            }
            parseStmtList();
        }

        if (lookahead().getType() == TokenType.EOF) {
            if (!parseStack.isEmpty() && "$".equals(parseStack.peek())) {
                traceMatch(lookahead(), "$");
                parseStack.pop();
            }
        }

        // Disable Intermediate Code Generation if any lexical, syntax, or semantic error occurred
        if (hasLexicalErrors || !syntaxErrors.isEmpty() || !semanticErrors.isEmpty()) {
            finalTac.clear();
        } else {
            assembleFinalTac();
        }
    }

    public SymbolTable getSymbolTable() { return symbolTable; }
    public List<ParseTraceEntry> getTrace() { return Collections.unmodifiableList(trace); }
    public List<SyntaxError> getSyntaxErrors() { return Collections.unmodifiableList(syntaxErrors); }
    public List<SemanticError> getSemanticErrors() { return Collections.unmodifiableList(semanticErrors); }
    public List<TACInstruction> getTacInstructions() { return Collections.unmodifiableList(finalTac); }
    public boolean hasErrors() { return hasLexicalErrors || !syntaxErrors.isEmpty() || !semanticErrors.isEmpty(); }

    // =========================================================================
    // Section 1: Program and Block Structure (Productions 1-13)
    // =========================================================================

    private void parseProgram() {
        // 1. <Program> -> <StmtList>
        applyProduction(1, "<Program>", "<StmtList>");
        parseStmtList();
    }

    private void parseStmtList() {
        while (true) {
            Token la = lookahead();
            TokenType t = la.getType();

            if (STMT_STARTERS.contains(t)) {
                // 2. <StmtList> -> <Statement> <StmtList>
                applyProduction(2, "<StmtList>", "<Statement>", "<StmtList>");
                suppressInCurrentStmt = false;
                parseStatement();
            } else if (t == TokenType.BLKC || t == TokenType.EOF) {
                // 3. <StmtList> -> ε
                applyProduction(3, "<StmtList>");
                return;
            } else if (t == TokenType.KW_PLOT_TWIST) {
                // Case h: Orphan plot_twist
                reportSyntaxError(la,
                        String.format("Awkward plot_twist (Line %d): 'plot_twist' with no matching 'clock'!", la.getLine()),
                        "Phrase-Level: Deleted orphan 'plot_twist'");
                advanceToken();
            } else {
                // Unexpected token in statement list: panic-mode skip to SYNC
                reportSyntaxError(la,
                        String.format("Sus syntax (Line %d, Col %d): Unexpected '%s' at start of statement.",
                                la.getLine(), la.getColumn(), la.getLexeme()),
                        "Panic Mode: Skipped to synchronizing token");
                panicSkipToSync(false);
                if (lookahead().getType() == TokenType.KW_NFS) {
                    advanceToken();
                }
                if (lookahead().getType() == TokenType.BLKC || lookahead().getType() == TokenType.EOF) {
                    applyProduction(3, "<StmtList>");
                    return;
                }
            }
        }
    }

    private void parseStatement() {
        Token la = lookahead();
        switch (la.getType()) {
            case KW_VIBE:
            case KW_TEA:
            case KW_DECIMAL:
            case KW_MOOD:
                // 4. <Statement> -> <VarDecl> 'nfs'
                applyProduction(4, "<Statement>", "<VarDecl>", "'nfs'");
                parseVarDecl();
                expectStatementTerminator();
                break;

            case KW_SPILL:
                // 5. <Statement> -> <OutputStmt>
                applyProduction(5, "<Statement>", "<OutputStmt>");
                parseOutputStmt();
                break;

            case ID:
                // 6. <Statement> -> <AssignOrCall>
                applyProduction(6, "<Statement>", "<AssignOrCall>");
                parseAssignOrCall();
                break;

            case KW_CLOCK:
                // 7. <Statement> -> <IfStmt>
                applyProduction(7, "<Statement>", "<IfStmt>");
                parseIfStmt();
                break;

            case KW_ERA:
                // 8. <Statement> -> <WhileLoop>
                applyProduction(8, "<Statement>", "<WhileLoop>");
                parseWhileLoop();
                break;

            case KW_MAIN_CHARACTER:
                // 9. <Statement> -> <ForLoop>
                applyProduction(9, "<Statement>", "<ForLoop>");
                parseForLoop();
                break;

            case KW_BESTIE:
                // 10. <Statement> -> <FuncDef>
                applyProduction(10, "<Statement>", "<FuncDef>");
                parseFuncDef();
                break;

            case KW_PERIODT:
            case KW_IM_OUT:
            case KW_KEEP_SLIDING:
                // 11. <Statement> -> <JumpStmt>
                applyProduction(11, "<Statement>", "<JumpStmt>");
                parseJumpStmt();
                break;

            case BLKO:
                // 12. <Statement> -> <Block>
                applyProduction(12, "<Statement>", "<Block>");
                parseBlock(true);
                break;

            default:
                break;
        }
    }

    private void parseBlock(boolean createNewScope) {
        // 13. <Block> -> '<<' <StmtList> '>>'
        applyProduction(13, "<Block>", "'<<'", "<StmtList>", "'>>'");
        if (createNewScope) {
            symbolTable.enterScope();
        }
        expectDelimiter(TokenType.BLKO, "'<<'");
        parseStmtList();

        if (lookahead().getType() == TokenType.BLKC) {
            match(TokenType.BLKC, "'>>'");
        } else if (lookahead().getType() == TokenType.EOF) {
            // Case t: Unclosed block at EOF
            Token eof = lookahead();
            reportSyntaxError(eof,
                    String.format("Ghosted block (Line %d): Opened '<<' and never closed '>>' before EOF!", eof.getLine()),
                    "Phrase-Level: Inserted virtual '>>'");
            popVirtualTerminal("'>>'");
        } else {
            expectDelimiter(TokenType.BLKC, "'>>'");
        }

        if (createNewScope) {
            symbolTable.exitScope();
        }
    }

    // =========================================================================
    // Section 2: Variable Declarations and Data Types (Productions 14-20)
    // =========================================================================

    private void parseVarDecl() {
        // 14. <VarDecl> -> <Type> ID <InitOpt>
        applyProduction(14, "<VarDecl>", "<Type>", "ID", "<InitOpt>");
        String varType = parseType();

        String varName = "_err_var";
        Token declTok = lookahead();
        int declLine = declTok.getLine();
        if (lookahead().getType() == TokenType.ID) {
            Token idTok = match(TokenType.ID, "ID");
            declTok = idTok;
            varName = idTok.getLexeme();
            declLine = idTok.getLine();
            if (symbolTable.lookupCurrentScope(varName) != null) {
                reportSemanticError(idTok,
                        String.format("Duplicate bestie (Line %d): Variable '%s' is already declared in this scope!",
                                declLine, varName),
                        "Semantic Check: Kept original declaration");
            } else {
                symbolTable.declareVariable(varName, varType, declLine);
            }
        } else {
            Token bad = lookahead();
            reportSyntaxError(bad,
                    String.format("Missing bestie name (Line %d): Expected identifier after type '%s'.",
                            bad.getLine(), varType),
                    "Panic Mode: Skipped to synchronizing token");
            suppressInCurrentStmt = true;
            panicSkipToSync(false);
            popVirtualTerminal("ID");
        }

        parseInitOpt(varName, varType, declTok);
    }

    private void parseInitOpt(String varName, String varType, Token declTok) {
        Token la = lookahead();
        if (la.getType() == TokenType.ASSIGN) {
            // 15. <InitOpt> -> '<~' <Expr>
            applyProduction(15, "<InitOpt>", "'<~'", "<Expr>");
            Token assignTok = match(TokenType.ASSIGN, "'<~'");
            ExprAttr val = parseExpr();
            String place = checkAssignmentType(assignTok, varName, varType, val);
            emit("=", place, "", varName);
        } else if (la.getType() == TokenType.KW_NFS || la.getType() == TokenType.SEP || STMT_STARTERS.contains(la.getType())
                || la.getType() == TokenType.BLKC || la.getType() == TokenType.EOF) {
            // 16. <InitOpt> -> ε (Default initialization)
            applyProduction(16, "<InitOpt>");
            emit("=", SymbolTable.getDefaultValueForType(varType), "", varName);
        } else {
            // Handle cases like `vibe score 100 nfs` where '=' was stripped by lexer
            applyProduction(16, "<InitOpt>");
            if (!suppressInCurrentStmt) {
                reportSyntaxError(la,
                        String.format("Wrong assignment vibe (Line %d): Expected '<~' or 'nfs' before '%s'.",
                                la.getLine(), la.getLexeme()),
                        "Panic Mode: Skipped to 'nfs'");
                suppressInCurrentStmt = true;
            }
            panicSkipToSync(false);
        }
    }

    private String parseType() {
        Token la = lookahead();
        switch (la.getType()) {
            case KW_VIBE:
                // 17. <Type> -> 'vibe'
                applyProduction(17, "<Type>", "'vibe'");
                match(TokenType.KW_VIBE, "'vibe'");
                return "vibe";
            case KW_TEA:
                // 18. <Type> -> 'tea'
                applyProduction(18, "<Type>", "'tea'");
                match(TokenType.KW_TEA, "'tea'");
                return "tea";
            case KW_DECIMAL:
                // 19. <Type> -> 'decimal'
                applyProduction(19, "<Type>", "'decimal'");
                match(TokenType.KW_DECIMAL, "'decimal'");
                return "decimal";
            case KW_MOOD:
                // 20. <Type> -> 'mood'
                applyProduction(20, "<Type>", "'mood'");
                match(TokenType.KW_MOOD, "'mood'");
                return "mood";
            default:
                reportSyntaxError(la,
                        String.format("Unknown type (Line %d): Expected data type before '%s'.",
                                la.getLine(), la.getLexeme()),
                        "Phrase-Level: Assumed type 'vibe'");
                return "vibe";
        }
    }

    // =========================================================================
    // Section 3: Assignment, Swap, and Function Calls (Productions 21-29)
    // =========================================================================

    private void parseAssignOrCall() {
        // 21. <AssignOrCall> -> ID <AssignTail>
        applyProduction(21, "<AssignOrCall>", "ID", "<AssignTail>");
        Token idTok = match(TokenType.ID, "ID");
        parseAssignTail(idTok);
    }

    private void parseAssignTail(Token idTok) {
        Token la = lookahead();
        String name = idTok.getLexeme();

        if (la.getType() == TokenType.ASSIGN) {
            // 22. <AssignTail> -> '<~' <Expr> 'nfs'
            applyProduction(22, "<AssignTail>", "'<~'", "<Expr>", "'nfs'");
            Token assignTok = match(TokenType.ASSIGN, "'<~'");
            ExprAttr rhs = parseExpr();
            SymbolTable.SymbolEntry sym = symbolTable.lookup(name);
            String place = rhs.place;
            if (sym == null) {
                if (!suppressInCurrentStmt) {
                    reportSemanticError(idTok,
                            String.format("Ghosted Symbol (Line %d): Variable '%s' is not declared!",
                                    idTok.getLine(), name),
                            "Semantic Check: Rejected undeclared assignment");
                }
            } else if ("Function".equals(sym.getKind())) {
                reportSemanticError(idTok,
                        String.format("Not assignable (Line %d): Cannot assign to function '%s'!",
                                idTok.getLine(), name),
                        "Semantic Check: Rejected function assignment");
            } else {
                place = checkAssignmentType(assignTok, name, sym.getType(), rhs);
            }
            emit("=", place, "", name);
            expectStatementTerminator();
        } else if (la.getType() == TokenType.ARGO) {
            // 23. <AssignTail> -> '<:' <ArgsOpt> ':>' 'nfs'
            applyProduction(23, "<AssignTail>", "'<:'", "<ArgsOpt>", "':>'", "'nfs'");
            match(TokenType.ARGO, "'<:'");
            List<ExprAttr> args = parseArgsOptWithTypes();
            expectClosingArgList();
            checkFunctionCall(idTok, args);
            for (ExprAttr a : args) {
                emit("param", a.place, "", "");
            }
            emit("call", name, String.valueOf(args.size()), "");
            expectStatementTerminator();
        } else if (la.getType() == TokenType.SWAP) {
            // 24. <AssignTail> -> '<=>' ID 'nfs'
            applyProduction(24, "<AssignTail>", "'<=>'", "ID", "'nfs'");
            Token swapTok = match(TokenType.SWAP, "'<=>'");
            if (lookahead().getType() == TokenType.ID) {
                Token otherTok = match(TokenType.ID, "ID");
                if (lookahead().getType() == TokenType.SWAP) {
                    // Case k: Chained swap (a <=> b <=> c nfs)
                    Token badSwap = lookahead();
                    reportSyntaxError(badSwap,
                            String.format("Too much drama (Line %d): Swap '<=>' cannot be chained!", badSwap.getLine()),
                            "Panic Mode: Skipped to 'nfs'");
                    suppressInCurrentStmt = true;
                    panicSkipToNfs();
                    return;
                }
                checkSwapTypes(idTok, otherTok, swapTok);
                String tmp = newTemp();
                emit("=", name, "", tmp);
                emit("=", otherTok.getLexeme(), "", name);
                emit("=", tmp, "", otherTok.getLexeme());
                expectStatementTerminator();
            } else {
                // Case j: Swap with non-variable (a <=> 5 nfs)
                Token bad = lookahead();
                reportSyntaxError(bad,
                        String.format("Invalid swap bestie (Line %d): Expected identifier after '<=>'.", bad.getLine()),
                        "Panic Mode: Skipped to 'nfs'");
                suppressInCurrentStmt = true;
                popVirtualTerminal("ID");
                panicSkipToNfs();
            }
        } else {
            reportSyntaxError(la,
                    String.format("Confused statement (Line %d): Expected '<~', '<:', or '<=>' after '%s'.",
                            la.getLine(), name),
                    "Panic Mode: Skipped to 'nfs'");
            suppressInCurrentStmt = true;
            panicSkipToNfs();
        }
    }

    private List<ExprAttr> parseArgsOptWithTypes() {
        Token la = lookahead();
        if (EXPR_STARTERS.contains(la.getType())) {
            // 25. <ArgsOpt> -> <ArgList>
            applyProduction(25, "<ArgsOpt>", "<ArgList>");
            return parseArgListWithTypes();
        }
        // 26. <ArgsOpt> -> ε
        applyProduction(26, "<ArgsOpt>");
        return Collections.emptyList();
    }

    private List<ExprAttr> parseArgListWithTypes() {
        // 27. <ArgList> -> <Expr> <ArgTail>
        applyProduction(27, "<ArgList>", "<Expr>", "<ArgTail>");
        List<ExprAttr> args = new ArrayList<>();
        args.add(parseExpr());
        parseArgTailWithTypes(args);
        return args;
    }

    private void parseArgTailWithTypes(List<ExprAttr> args) {
        if (lookahead().getType() == TokenType.SEP) {
            // 28. <ArgTail> -> '~' <Expr> <ArgTail>
            applyProduction(28, "<ArgTail>", "'~'", "<Expr>", "<ArgTail>");
            match(TokenType.SEP, "'~'");
            args.add(parseExpr());
            parseArgTailWithTypes(args);
        } else {
            // 29. <ArgTail> -> ε
            applyProduction(29, "<ArgTail>");
        }
    }

    // =========================================================================
    // Section 4: Output Statement (Production 30)
    // =========================================================================

    private void parseOutputStmt() {
        // 30. <OutputStmt> -> 'spill' '::' <Expr> '::' 'nfs'
        applyProduction(30, "<OutputStmt>", "'spill'", "'::'", "<Expr>", "'::'", "'nfs'");
        match(TokenType.KW_SPILL, "'spill'");
        if (lookahead().getType() == TokenType.COND) {
            match(TokenType.COND, "'::'");
        } else {
            Token bad = lookahead();
            reportSyntaxError(bad,
                    String.format("Wrong vibe wrapper (Line %d): Expected '::' after 'spill'.", bad.getLine()),
                    "Phrase-Level: Inserted virtual '::'");
            popVirtualTerminal("'::'");
        }
        ExprAttr val = parseExpr();
        emit("print", val.place, "", "");
        if (lookahead().getType() == TokenType.COND) {
            match(TokenType.COND, "'::'");
        } else if (!suppressInCurrentStmt) {
            Token bad = lookahead();
            reportSyntaxError(bad,
                    String.format("Missing delimiter (Line %d): Expected '::' before '%s'.",
                            bad.getLine(), bad.getLexeme()),
                    "Phrase-Level: Inserted virtual '::'");
            popVirtualTerminal("'::'");
        }
        expectStatementTerminator();
    }

    // =========================================================================
    // Section 5: Conditional Statements (Productions 31-33)
    // =========================================================================

    private void parseIfStmt() {
        // 31. <IfStmt> -> 'clock' '::' <Expr> '::' <Block> <ElseOpt>
        applyProduction(31, "<IfStmt>", "'clock'", "'::'", "<Expr>", "'::'", "<Block>", "<ElseOpt>");
        Token clockTok = match(TokenType.KW_CLOCK, "'clock'");

        ExprAttr cond = new ExprAttr("flop", "mood");
        if (lookahead().getType() == TokenType.COND) {
            match(TokenType.COND, "'::'");
            cond = parseExpr();
            checkConditionMood(clockTok, "clock", cond);
            if (lookahead().getType() == TokenType.COND) {
                match(TokenType.COND, "'::'");
            } else if (lookahead().getType() == TokenType.BLKO) {
                // Case r: Missing '::' before '<<'
                Token blkTok = lookahead();
                reportSyntaxError(blkTok,
                        String.format("Missing delimiter (Line %d): Expected '::' before '<<'.", blkTok.getLine()),
                        "Phrase-Level: Inserted virtual '::'");
                popVirtualTerminal("'::'");
            } else {
                Token bad = lookahead();
                reportSyntaxError(bad,
                        String.format("Missing delimiter (Line %d): Expected '::' before '%s'.",
                                bad.getLine(), bad.getLexeme()),
                        "Panic Mode: Synced to '<<' (BLKO)");
                panicSkipToBlockOrSync();
                popVirtualTerminal("'::'");
            }
        } else {
            // Case i: Wrong delimiter after clock (e.g., clock (x > 1))
            reportSyntaxError(clockTok,
                    String.format("Wrong vibe wrapper (Line %d): Expected '::' after 'clock'.", lookahead().getLine()),
                    "Panic Mode: Synced to '<<' (BLKO)");
            panicSkipToBlockOrSync();
            popVirtualTerminal("'::'");
            popVirtualNonTerminal("<Expr>");
            popVirtualTerminal("'::'");
        }

        String lFalse = newLabel();
        String lEnd = newLabel();
        emit("ifFalse", cond.place, "", lFalse);

        if (lookahead().getType() == TokenType.BLKO) {
            parseBlock(true);
        } else {
            reportSyntaxError(lookahead(),
                    String.format("Missing block (Line %d): Expected '<<' to begin 'clock' body.", lookahead().getLine()),
                    "Panic Mode: Skipped to synchronizing token");
            panicSkipToSync(false);
        }

        parseElseOpt(lFalse, lEnd);
    }

    private void parseElseOpt(String lFalse, String lEnd) {
        if (lookahead().getType() == TokenType.KW_PLOT_TWIST) {
            // 32. <ElseOpt> -> 'plot_twist' <Block>
            applyProduction(32, "<ElseOpt>", "'plot_twist'", "<Block>");
            emit("goto", "", "", lEnd);
            emit("label", "", "", lFalse);
            match(TokenType.KW_PLOT_TWIST, "'plot_twist'");
            if (lookahead().getType() == TokenType.BLKO) {
                parseBlock(true);
            } else {
                reportSyntaxError(lookahead(),
                        String.format("Missing block (Line %d): Expected '<<' after 'plot_twist'.", lookahead().getLine()),
                        "Panic Mode: Skipped to synchronizing token");
                panicSkipToSync(false);
            }
            emit("label", "", "", lEnd);
        } else {
            // 33. <ElseOpt> -> ε
            applyProduction(33, "<ElseOpt>");
            emit("label", "", "", lFalse);
        }
    }

    // =========================================================================
    // Section 6: Loop Constructs (Productions 34-38)
    // =========================================================================

    private void parseWhileLoop() {
        // 34. <WhileLoop> -> 'era' '::' <Expr> '::' <Block>
        applyProduction(34, "<WhileLoop>", "'era'", "'::'", "<Expr>", "'::'", "<Block>");
        Token eraTok = match(TokenType.KW_ERA, "'era'");

        String lStart = newLabel();
        String lEnd = newLabel();
        emit("label", "", "", lStart);

        ExprAttr cond = new ExprAttr("flop", "mood");
        if (lookahead().getType() == TokenType.COND) {
            match(TokenType.COND, "'::'");
            cond = parseExpr();
            checkConditionMood(eraTok, "era", cond);
            if (lookahead().getType() == TokenType.COND) {
                match(TokenType.COND, "'::'");
            } else if (lookahead().getType() == TokenType.BLKO) {
                // Case r: Missing '::' before '<<'
                reportSyntaxError(lookahead(),
                        String.format("Missing delimiter (Line %d): Expected '::' before '<<'.", lookahead().getLine()),
                        "Phrase-Level: Inserted virtual '::'");
                popVirtualTerminal("'::'");
            } else {
                reportSyntaxError(lookahead(),
                        String.format("Missing delimiter (Line %d): Expected '::' after 'era' condition.",
                                lookahead().getLine()),
                        "Panic Mode: Synced to '<<' (BLKO)");
                panicSkipToBlockOrSync();
                popVirtualTerminal("'::'");
            }
        } else {
            reportSyntaxError(lookahead(),
                    String.format("Wrong vibe wrapper (Line %d): Expected '::' after 'era'.", lookahead().getLine()),
                    "Panic Mode: Synced to '<<' (BLKO)");
            panicSkipToBlockOrSync();
            popVirtualTerminal("'::'");
            popVirtualNonTerminal("<Expr>");
            popVirtualTerminal("'::'");
        }

        emit("ifFalse", cond.place, "", lEnd);
        loopStack.push(new LoopContext(lStart, lEnd));
        if (lookahead().getType() == TokenType.BLKO) {
            parseBlock(true);
        } else {
            reportSyntaxError(lookahead(),
                    String.format("Missing block (Line %d): Expected '<<' to begin 'era' body.", lookahead().getLine()),
                    "Panic Mode: Skipped to synchronizing token");
            panicSkipToSync(false);
        }
        loopStack.pop();
        emit("goto", "", "", lStart);
        emit("label", "", "", lEnd);
    }

    private void parseForLoop() {
        // 35. <ForLoop> -> 'main_character' '::' <ForInit> '~' <Expr> '~' <ForUpdate> '::' <Block>
        applyProduction(35, "<ForLoop>", "'main_character'", "'::'", "<ForInit>", "'~'",
                "<Expr>", "'~'", "<ForUpdate>", "'::'", "<Block>");
        match(TokenType.KW_MAIN_CHARACTER, "'main_character'");

        symbolTable.enterScope();
        boolean headerPanicked = false;

        if (lookahead().getType() == TokenType.COND) {
            match(TokenType.COND, "'::'");
        } else {
            reportSyntaxError(lookahead(),
                    String.format("Wrong vibe wrapper (Line %d): Expected '::' after 'main_character'.",
                            lookahead().getLine()),
                    "Panic Mode: Synced to '<<' (BLKO)");
            panicSkipToBlockOrSync();
            headerPanicked = true;
        }

        String lt = newLabel();
        String lu = newLabel();
        String lb = newLabel();
        String le = newLabel();

        if (!headerPanicked) {
            // 1. init
            parseForInit();
            expectForSep();

            // 2. Lt: test
            emit("label", "", "", lt);
            Token condTok = lookahead();
            ExprAttr cond = parseExpr();
            checkConditionMood(condTok, "main_character", cond);
            emit("ifgoto", cond.place, "", lb);
            emit("goto", "", "", le);
            expectForSep();

            // 3. Lu: update
            emit("label", "", "", lu);
            boolean updateOk = parseForUpdate();
            if (updateOk) {
                emit("goto", "", "", lt);
                if (lookahead().getType() == TokenType.COND) {
                    match(TokenType.COND, "'::'");
                } else if (lookahead().getType() == TokenType.BLKO) {
                    reportSyntaxError(lookahead(),
                            String.format("Missing delimiter (Line %d): Expected '::' before '<<'.",
                                    lookahead().getLine()),
                            "Phrase-Level: Inserted virtual '::'");
                    popVirtualTerminal("'::'");
                } else {
                    reportSyntaxError(lookahead(),
                            String.format("Missing delimiter (Line %d): Expected '::' after for-loop header.",
                                    lookahead().getLine()),
                            "Panic Mode: Synced to '<<' (BLKO)");
                    panicSkipToBlockOrSync();
                    popVirtualTerminal("'::'");
                }
            }
        }

        // 4. Lb: body, 5. Le: exit
        emit("label", "", "", lb);
        loopStack.push(new LoopContext(lu, le));
        if (lookahead().getType() == TokenType.BLKO) {
            parseBlock(false);
        } else {
            reportSyntaxError(lookahead(),
                    String.format("Missing block (Line %d): Expected '<<' to begin 'main_character' body.",
                            lookahead().getLine()),
                    "Panic Mode: Skipped to synchronizing token");
            panicSkipToSync(false);
        }
        loopStack.pop();
        emit("goto", "", "", lu);
        emit("label", "", "", le);
        symbolTable.exitScope();
    }

    private void parseForInit() {
        Token la = lookahead();
        if (la.getType() == TokenType.KW_VIBE || la.getType() == TokenType.KW_TEA
                || la.getType() == TokenType.KW_DECIMAL || la.getType() == TokenType.KW_MOOD) {
            // 36. <ForInit> -> <VarDecl>
            applyProduction(36, "<ForInit>", "<VarDecl>");
            parseVarDecl();
        } else if (la.getType() == TokenType.ID) {
            // 37. <ForInit> -> ID '<~' <Expr>
            applyProduction(37, "<ForInit>", "ID", "'<~'", "<Expr>");
            Token idTok = match(TokenType.ID, "ID");
            expectAssignInFor();
            ExprAttr val = parseExpr();
            SymbolTable.SymbolEntry sym = symbolTable.lookup(idTok.getLexeme());
            String place = val.place;
            if (sym == null) {
                reportSemanticError(idTok,
                        String.format("Ghosted Symbol (Line %d): Variable '%s' is not declared!",
                                idTok.getLine(), idTok.getLexeme()),
                        "Semantic Check: Rejected undeclared variable in for-loop init");
            } else {
                place = checkAssignmentType(idTok, idTok.getLexeme(), sym.getType(), val);
            }
            emit("=", place, "", idTok.getLexeme());
        } else {
            reportSyntaxError(la,
                    String.format("Header flop (Line %d): Expected variable declaration or assignment in for-loop init.",
                            la.getLine()),
                    "Panic Mode: Synced to '<<' (BLKO)");
            panicSkipToBlockOrSync();
        }
    }

    private boolean parseForUpdate() {
        // 38. <ForUpdate> -> ID '<~' <Expr>
        applyProduction(38, "<ForUpdate>", "ID", "'<~'", "<Expr>");
        if (lookahead().getType() != TokenType.ID) {
            reportSyntaxError(lookahead(),
                    String.format("Header flop (Line %d): Expected identifier in for-loop update.", lookahead().getLine()),
                    "Panic Mode: Synced to '<<' (BLKO)");
            panicSkipToBlockOrSync();
            return false;
        }
        Token idTok = match(TokenType.ID, "ID");
        if (lookahead().getType() == TokenType.SWAP) {
            // Case l: Swap in for-loop update
            Token bad = lookahead();
            reportSyntaxError(bad,
                    String.format("Header flop (Line %d): Expected '<~' in for-loop update (swap not allowed here).",
                            bad.getLine()),
                    "Panic Mode: Synced to '<<' (BLKO)");
            panicSkipToBlockOrSync();
            return false;
        } else if (lookahead().getType() != TokenType.ASSIGN) {
            Token bad = lookahead();
            reportSyntaxError(bad,
                    String.format("Header flop (Line %d): Expected '<~' in for-loop update.", bad.getLine()),
                    "Panic Mode: Synced to '<<' (BLKO)");
            panicSkipToBlockOrSync();
            return false;
        }
        match(TokenType.ASSIGN, "'<~'");
        ExprAttr val = parseExpr();
        SymbolTable.SymbolEntry sym = symbolTable.lookup(idTok.getLexeme());
        String place = val.place;
        if (sym == null) {
            reportSemanticError(idTok,
                    String.format("Ghosted Symbol (Line %d): Variable '%s' is not declared!",
                            idTok.getLine(), idTok.getLexeme()),
                    "Semantic Check: Rejected undeclared variable in for-loop update");
        } else {
            place = checkAssignmentType(idTok, idTok.getLexeme(), sym.getType(), val);
        }
        emit("=", place, "", idTok.getLexeme());
        return true;
    }

    private void expectForSep() {
        if (lookahead().getType() == TokenType.SEP) {
            match(TokenType.SEP, "'~'");
        } else {
            Token bad = lookahead();
            reportSyntaxError(bad,
                    String.format("Missing separator (Line %d): Expected '~' in 'main_character' header before '%s'.",
                            bad.getLine(), bad.getLexeme()),
                    "Phrase-Level: Inserted virtual '~'");
            popVirtualTerminal("'~'");
        }
    }

    private void expectAssignInFor() {
        if (lookahead().getType() == TokenType.ASSIGN) {
            match(TokenType.ASSIGN, "'<~'");
        } else {
            Token bad = lookahead();
            reportSyntaxError(bad,
                    String.format("Header flop (Line %d): Expected '<~' in for-loop init.", bad.getLine()),
                    "Phrase-Level: Inserted virtual '<~'");
            popVirtualTerminal("'<~'");
        }
    }

    // =========================================================================
    // Section 7: Control and Jump Statements (Productions 39-43)
    // =========================================================================

    private void parseJumpStmt() {
        Token la = lookahead();
        if (la.getType() == TokenType.KW_PERIODT) {
            // 39. <JumpStmt> -> 'periodt' <ReturnVal> 'nfs'
            applyProduction(39, "<JumpStmt>", "'periodt'", "<ReturnVal>", "'nfs'");
            Token retTok = match(TokenType.KW_PERIODT, "'periodt'");
            ExprAttr ret = parseReturnVal();
            if (currentFuncReturnType != null) {
                if ("void".equals(currentFuncReturnType)) {
                    if (ret != null) {
                        reportSemanticError(retTok,
                                String.format("Unexpected return value (Line %d): Void function cannot return a '%s' value.",
                                        retTok.getLine(), ret.type),
                                "Semantic Check: Rejected return value in void function");
                    }
                } else {
                    if (ret == null) {
                        reportSemanticError(retTok,
                                String.format("Empty return (Line %d): Function expects a '%s' return value.",
                                        retTok.getLine(), currentFuncReturnType),
                                "Semantic Check: Missing return expression");
                    } else {
                        String place = checkAssignmentType(retTok, "<return>", currentFuncReturnType, ret);
                        ret = new ExprAttr(place, ret.type);
                    }
                }
            }
            if (ret != null) {
                emit("return", ret.place, "", "");
            } else {
                emit("return", "", "", "");
            }
            expectStatementTerminator();
        } else if (la.getType() == TokenType.KW_IM_OUT) {
            // 40. <JumpStmt> -> 'im_out' 'nfs'
            applyProduction(40, "<JumpStmt>", "'im_out'", "'nfs'");
            Token kwTok = match(TokenType.KW_IM_OUT, "'im_out'");
            if (loopStack.isEmpty()) {
                reportSemanticError(kwTok,
                        String.format("Out of bounds (Line %d): 'im_out' can only be used inside a loop!",
                                kwTok.getLine()),
                        "Semantic Check: Rejected stray break");
            } else {
                emit("goto", "", "", loopStack.peek().breakLabel);
            }
            expectStatementTerminator();
        } else {
            // 41. <JumpStmt> -> 'keep_sliding' 'nfs'
            applyProduction(41, "<JumpStmt>", "'keep_sliding'", "'nfs'");
            Token kwTok = match(TokenType.KW_KEEP_SLIDING, "'keep_sliding'");
            if (loopStack.isEmpty()) {
                reportSemanticError(kwTok,
                        String.format("Out of bounds (Line %d): 'keep_sliding' can only be used inside a loop!",
                                kwTok.getLine()),
                        "Semantic Check: Rejected stray continue");
            } else {
                emit("goto", "", "", loopStack.peek().continueLabel);
            }
            expectStatementTerminator();
        }
    }

    private ExprAttr parseReturnVal() {
        if (EXPR_STARTERS.contains(lookahead().getType())) {
            // 42. <ReturnVal> -> <Expr>
            applyProduction(42, "<ReturnVal>", "<Expr>");
            return parseExpr();
        }
        // 43. <ReturnVal> -> ε
        applyProduction(43, "<ReturnVal>");
        return null;
    }

    // =========================================================================
    // Section 8: Function Definitions and Parameters (Productions 44-51)
    // =========================================================================

    private void parseFuncDef() {
        // 44. <FuncDef> -> 'bestie' ID '<:' <ParamsOpt> ':>' <RetTypeOpt> <Block>
        applyProduction(44, "<FuncDef>", "'bestie'", "ID", "'<:'", "<ParamsOpt>", "':>'", "<RetTypeOpt>", "<Block>");
        Token bestieTok = match(TokenType.KW_BESTIE, "'bestie'");

        if (symbolTable.getCurrentScopeLevel() > 0) {
            reportSemanticError(bestieTok,
                    String.format("Clingy bestie (Line %d): Nested functions are not allowed; define 'bestie' at global level!",
                            bestieTok.getLine()),
                    "Semantic Check: Rejected nested function definition");
        }

        String funcName = "_anon";
        int funcLine = lookahead().getLine();
        if (lookahead().getType() == TokenType.ID) {
            Token fnTok = match(TokenType.ID, "ID");
            funcName = fnTok.getLexeme();
            funcLine = fnTok.getLine();
        } else {
            reportSyntaxError(lookahead(),
                    String.format("Nameless bestie (Line %d): Expected function name after 'bestie'.",
                            lookahead().getLine()),
                    "Phrase-Level: Assumed placeholder name");
            popVirtualTerminal("ID");
        }

        expectDelimiter(TokenType.ARGO, "'<:'");

        // Enter function scope so parameters are scoped properly
        symbolTable.enterScope();
        List<String> paramNames = new ArrayList<>();
        List<String> paramTypes = new ArrayList<>();
        parseParamsOpt(paramNames, paramTypes);

        expectClosingArgList();
        String retType = parseRetTypeOpt();

        symbolTable.declareFunction(funcName, retType, paramTypes, funcLine);

        boolean prevMode = emittingToFunction;
        String prevRetType = currentFuncReturnType;
        emittingToFunction = true;
        currentFuncReturnType = retType;
        emit("func", funcName, String.valueOf(paramNames.size()), "");
        for (String pName : paramNames) {
            emit("recv", "", "", pName);
        }

        if (lookahead().getType() == TokenType.BLKO) {
            parseBlock(false);
        } else {
            reportSyntaxError(lookahead(),
                    String.format("Missing block (Line %d): Expected '<<' to start function '%s' body.",
                            lookahead().getLine(), funcName),
                    "Panic Mode: Skipped to synchronizing token");
            panicSkipToSync(false);
        }

        emit("endfunc", "", "", "");
        emittingToFunction = prevMode;
        currentFuncReturnType = prevRetType;
        symbolTable.exitScope();
    }

    private String parseRetTypeOpt() {
        if (lookahead().getType() == TokenType.ARROW) {
            // 45. <RetTypeOpt> -> '->' <Type>
            applyProduction(45, "<RetTypeOpt>", "'->'", "<Type>");
            match(TokenType.ARROW, "'->'");
            return parseType();
        }
        // 46. <RetTypeOpt> -> ε
        applyProduction(46, "<RetTypeOpt>");
        return "void";
    }

    private void parseParamsOpt(List<String> paramNames, List<String> paramTypes) {
        TokenType t = lookahead().getType();
        if (t == TokenType.KW_VIBE || t == TokenType.KW_TEA || t == TokenType.KW_DECIMAL
                || t == TokenType.KW_MOOD || t == TokenType.ID) {
            // 47. <ParamsOpt> -> <ParamList>
            applyProduction(47, "<ParamsOpt>", "<ParamList>");
            parseParamList(paramNames, paramTypes);
        } else {
            // 48. <ParamsOpt> -> ε
            applyProduction(48, "<ParamsOpt>");
        }
    }

    private void parseParamList(List<String> paramNames, List<String> paramTypes) {
        // 49. <ParamList> -> <Type> ID <ParamTail>
        applyProduction(49, "<ParamList>", "<Type>", "ID", "<ParamTail>");
        String pType = parseParamTypeWithRecovery();
        if (lookahead().getType() == TokenType.ID) {
            Token pTok = match(TokenType.ID, "ID");
            paramNames.add(pTok.getLexeme());
            paramTypes.add(pType);
            symbolTable.declareParameter(pTok.getLexeme(), pType, pTok.getLine());
        } else {
            reportSyntaxError(lookahead(),
                    String.format("Missing parameter name (Line %d): Expected identifier after '%s'.",
                            lookahead().getLine(), pType),
                    "Phrase-Level: Inserted virtual ID");
            popVirtualTerminal("ID");
        }
        parseParamTail(paramNames, paramTypes);
    }

    private void parseParamTail(List<String> paramNames, List<String> paramTypes) {
        if (lookahead().getType() == TokenType.SEP) {
            // 50. <ParamTail> -> '~' <Type> ID <ParamTail>
            applyProduction(50, "<ParamTail>", "'~'", "<Type>", "ID", "<ParamTail>");
            match(TokenType.SEP, "'~'");
            String pType = parseParamTypeWithRecovery();
            if (lookahead().getType() == TokenType.ID) {
                Token pTok = match(TokenType.ID, "ID");
                paramNames.add(pTok.getLexeme());
                paramTypes.add(pType);
                symbolTable.declareParameter(pTok.getLexeme(), pType, pTok.getLine());
            } else {
                reportSyntaxError(lookahead(),
                        String.format("Missing parameter name (Line %d): Expected identifier after '%s'.",
                                lookahead().getLine(), pType),
                        "Phrase-Level: Inserted virtual ID");
                popVirtualTerminal("ID");
            }
            parseParamTail(paramNames, paramTypes);
        } else {
            // 51. <ParamTail> -> ε
            applyProduction(51, "<ParamTail>");
        }
    }

    private String parseParamTypeWithRecovery() {
        Token la = lookahead();
        if (la.getType() == TokenType.ID) {
            // Case u: Missing parameter type (bestie f <: x :>)
            reportSyntaxError(la,
                    String.format("Mystery parameter (Line %d): Expected type before parameter '%s'.",
                            la.getLine(), la.getLexeme()),
                    "Phrase-Level: Assumed type 'vibe'");
            popVirtualNonTerminal("<Type>");
            return "vibe";
        }
        return parseType();
    }

    // =========================================================================
    // Section 9: Expressions and Operator Precedence (Productions 52-93)
    // =========================================================================

    private ExprAttr parseExpr() {
        // 52. <Expr> -> <OrExpr>
        applyProduction(52, "<Expr>", "<OrExpr>");
        return parseOrExpr();
    }

    private ExprAttr parseOrExpr() {
        // 53. <OrExpr> -> <AndExpr> <OrTail>
        applyProduction(53, "<OrExpr>", "<AndExpr>", "<OrTail>");
        ExprAttr left = parseAndExpr();
        if (lookahead().getType() == TokenType.OR) {
            Token opTok = lookahead();
            checkLogicalOperand(opTok, "||", left);
            String lTrue = newLabel();
            String lEnd = newLabel();
            String res = newTemp();
            emit("ifgoto", left.place, "", lTrue);
            parseOrTail(lTrue);
            emit("=", "flop", "", res);
            emit("goto", "", "", lEnd);
            emit("label", "", "", lTrue);
            emit("=", "slay", "", res);
            emit("label", "", "", lEnd);
            return new ExprAttr(res, "mood");
        }
        // 55. <OrTail> -> ε
        applyProduction(55, "<OrTail>");
        return left;
    }

    private void parseOrTail(String lTrue) {
        if (lookahead().getType() == TokenType.OR) {
            // 54. <OrTail> -> '||' <AndExpr> <OrTail>
            applyProduction(54, "<OrTail>", "'||'", "<AndExpr>", "<OrTail>");
            Token opTok = match(TokenType.OR, "'||'");
            ExprAttr right = parseAndExpr();
            checkLogicalOperand(opTok, "||", right);
            emit("ifgoto", right.place, "", lTrue);
            parseOrTail(lTrue);
        } else {
            // 55. <OrTail> -> ε
            applyProduction(55, "<OrTail>");
        }
    }

    private ExprAttr parseAndExpr() {
        // 56. <AndExpr> -> <EqExpr> <AndTail>
        applyProduction(56, "<AndExpr>", "<EqExpr>", "<AndTail>");
        ExprAttr left = parseEqExpr();
        if (lookahead().getType() == TokenType.AND) {
            Token opTok = lookahead();
            checkLogicalOperand(opTok, "&&", left);
            String lFalse = newLabel();
            String lEnd = newLabel();
            String res = newTemp();
            emit("ifFalse", left.place, "", lFalse);
            parseAndTail(lFalse);
            emit("=", "slay", "", res);
            emit("goto", "", "", lEnd);
            emit("label", "", "", lFalse);
            emit("=", "flop", "", res);
            emit("label", "", "", lEnd);
            return new ExprAttr(res, "mood");
        }
        // 58. <AndTail> -> ε
        applyProduction(58, "<AndTail>");
        return left;
    }

    private void parseAndTail(String lFalse) {
        if (lookahead().getType() == TokenType.AND) {
            // 57. <AndTail> -> '&&' <EqExpr> <AndTail>
            applyProduction(57, "<AndTail>", "'&&'", "<EqExpr>", "<AndTail>");
            Token opTok = match(TokenType.AND, "'&&'");
            ExprAttr right = parseEqExpr();
            checkLogicalOperand(opTok, "&&", right);
            emit("ifFalse", right.place, "", lFalse);
            parseAndTail(lFalse);
        } else {
            // 58. <AndTail> -> ε
            applyProduction(58, "<AndTail>");
        }
    }

    private ExprAttr parseEqExpr() {
        // 59. <EqExpr> -> <RelExpr> <EqTail>
        applyProduction(59, "<EqExpr>", "<RelExpr>", "<EqTail>");
        ExprAttr left = parseRelExpr();
        return parseEqTail(left);
    }

    private ExprAttr parseEqTail(ExprAttr left) {
        Token la = lookahead();
        if (la.getType() == TokenType.EQ) {
            // 60. <EqTail> -> '==' <RelExpr>
            applyProduction(60, "<EqTail>", "'=='", "<RelExpr>");
            Token opTok = match(TokenType.EQ, "'=='");
            ExprAttr right = parseRelExpr();
            checkNonAssocChain(TokenType.EQ, TokenType.NE, "Equality");
            return emitEquality("==", opTok, left, right);
        } else if (la.getType() == TokenType.NE) {
            // 61. <EqTail> -> '!=' <RelExpr>
            applyProduction(61, "<EqTail>", "'!='", "<RelExpr>");
            Token opTok = match(TokenType.NE, "'!='");
            ExprAttr right = parseRelExpr();
            checkNonAssocChain(TokenType.EQ, TokenType.NE, "Equality");
            return emitEquality("!=", opTok, left, right);
        }
        // 62. <EqTail> -> ε
        applyProduction(62, "<EqTail>");
        return left;
    }

    private ExprAttr parseRelExpr() {
        // 63. <RelExpr> -> <AddExpr> <RelTail>
        applyProduction(63, "<RelExpr>", "<AddExpr>", "<RelTail>");
        ExprAttr left = parseAddExpr();
        return parseRelTail(left);
    }

    private ExprAttr parseRelTail(ExprAttr left) {
        Token la = lookahead();
        TokenType t = la.getType();
        if (t == TokenType.LT || t == TokenType.GT || t == TokenType.LE || t == TokenType.GE) {
            int prodNum = (t == TokenType.LT) ? 64 : (t == TokenType.GT) ? 65 : (t == TokenType.LE) ? 66 : 67;
            String opSym = la.getLexeme();
            // 64-67. <RelTail> -> relop <AddExpr>
            applyProduction(prodNum, "<RelTail>", "'" + opSym + "'", "<AddExpr>");
            Token opTok = match(t, "'" + opSym + "'");
            ExprAttr right = parseAddExpr();

            // Case f: Chained comparison (e.g., a < b < c)
            TokenType next = lookahead().getType();
            if (next == TokenType.LT || next == TokenType.GT || next == TokenType.LE || next == TokenType.GE) {
                Token bad = lookahead();
                reportSyntaxError(bad,
                        String.format("Delulu Alert (Line %d): Relational operators cannot be chained. Pick one vibe!",
                                bad.getLine()),
                        "Panic Mode: Skipped to 'nfs'");
                suppressInCurrentStmt = true;
                panicSkipToNfs();
            }
            return emitRelational(opSym, opTok, left, right);
        }
        // 68. <RelTail> -> ε
        applyProduction(68, "<RelTail>");
        return left;
    }

    private void checkNonAssocChain(TokenType op1, TokenType op2, String label) {
        TokenType next = lookahead().getType();
        if (next == op1 || next == op2) {
            Token bad = lookahead();
            reportSyntaxError(bad,
                    String.format("Delulu Alert (Line %d): %s operators cannot be chained. Pick one vibe!",
                            bad.getLine(), label),
                    "Panic Mode: Skipped to 'nfs'");
            suppressInCurrentStmt = true;
            panicSkipToNfs();
        }
    }

    private ExprAttr parseAddExpr() {
        // 69. <AddExpr> -> <MulExpr> <AddTail>
        applyProduction(69, "<AddExpr>", "<MulExpr>", "<AddTail>");
        ExprAttr left = parseMulExpr();
        return parseAddTail(left);
    }

    private ExprAttr parseAddTail(ExprAttr left) {
        Token la = lookahead();
        if (la.getType() == TokenType.PLUS) {
            // 70. <AddTail> -> '+' <MulExpr> <AddTail>
            applyProduction(70, "<AddTail>", "'+'", "<MulExpr>", "<AddTail>");
            Token opTok = match(TokenType.PLUS, "'+'");
            ExprAttr right = parseMulExpr();
            ExprAttr combined = emitArithmetic("+", opTok, left, right);
            return parseAddTail(combined);
        } else if (la.getType() == TokenType.MINUS) {
            // 71. <AddTail> -> '-' <MulExpr> <AddTail>
            applyProduction(71, "<AddTail>", "'-'", "<MulExpr>", "<AddTail>");
            Token opTok = match(TokenType.MINUS, "'-'");
            ExprAttr right = parseMulExpr();
            ExprAttr combined = emitArithmetic("-", opTok, left, right);
            return parseAddTail(combined);
        }
        // 72. <AddTail> -> ε
        applyProduction(72, "<AddTail>");
        return left;
    }

    private ExprAttr parseMulExpr() {
        // 73. <MulExpr> -> <Unary> <MulTail>
        applyProduction(73, "<MulExpr>", "<Unary>", "<MulTail>");
        ExprAttr left = parseUnary();
        return parseMulTail(left);
    }

    private ExprAttr parseMulTail(ExprAttr left) {
        Token la = lookahead();
        if (la.getType() == TokenType.STAR) {
            // 74. <MulTail> -> '*' <Unary> <MulTail>
            applyProduction(74, "<MulTail>", "'*'", "<Unary>", "<MulTail>");
            Token opTok = match(TokenType.STAR, "'*'");
            ExprAttr right = parseUnary();
            return parseMulTail(emitArithmetic("*", opTok, left, right));
        } else if (la.getType() == TokenType.SLASH) {
            // 75. <MulTail> -> '/' <Unary> <MulTail>
            applyProduction(75, "<MulTail>", "'/'", "<Unary>", "<MulTail>");
            Token opTok = match(TokenType.SLASH, "'/'");
            ExprAttr right = parseUnary();
            return parseMulTail(emitArithmetic("/", opTok, left, right));
        } else if (la.getType() == TokenType.PCT) {
            // 76. <MulTail> -> '%' <Unary> <MulTail>
            applyProduction(76, "<MulTail>", "'%'", "<Unary>", "<MulTail>");
            Token opTok = match(TokenType.PCT, "'%'");
            ExprAttr right = parseUnary();
            return parseMulTail(emitArithmetic("%", opTok, left, right));
        }
        // 77. <MulTail> -> ε
        applyProduction(77, "<MulTail>");
        return left;
    }

    private ExprAttr parseUnary() {
        Token la = lookahead();
        if (la.getType() == TokenType.NOT) {
            // 78. <Unary> -> '!' <Unary>
            applyProduction(78, "<Unary>", "'!'", "<Unary>");
            Token opTok = match(TokenType.NOT, "'!'");
            ExprAttr sub = parseUnary();
            if (!"_err".equals(sub.type) && !"mood".equals(sub.type)) {
                reportSemanticError(opTok,
                        String.format("Type Mismatch (Line %d): Unary '!' requires 'mood', found '%s'!",
                                opTok.getLine(), sub.type),
                        "Semantic Check: Invalid operand for '!'");
            }
            String tmp = newTemp();
            emit("not", sub.place, "", tmp);
            return new ExprAttr(tmp, "mood");
        } else if (la.getType() == TokenType.MINUS) {
            // 79. <Unary> -> '-' <Unary>
            applyProduction(79, "<Unary>", "'-'", "<Unary>");
            Token opTok = match(TokenType.MINUS, "'-'");
            ExprAttr sub = parseUnary();
            if (!"_err".equals(sub.type) && !isNumericType(sub.type)) {
                reportSemanticError(opTok,
                        String.format("Type Mismatch (Line %d): Unary '-' requires 'vibe' or 'decimal', found '%s'!",
                                opTok.getLine(), sub.type),
                        "Semantic Check: Invalid operand for unary '-'");
            }
            String tmp = newTemp();
            emit("neg", sub.place, "", tmp);
            return new ExprAttr(tmp, sub.type);
        }
        // 80. <Unary> -> <Primary>
        applyProduction(80, "<Unary>", "<Primary>");
        return parsePrimary();
    }

    private ExprAttr parsePrimary() {
        Token la = lookahead();
        switch (la.getType()) {
            case ID: {
                // 81. <Primary> -> ID <CallTail>
                applyProduction(81, "<Primary>", "ID", "<CallTail>");
                Token idTok = match(TokenType.ID, "ID");
                return parseCallTail(idTok);
            }
            case INT_LIT:
                // 82. <Primary> -> INT_LIT
                applyProduction(82, "<Primary>", "INT_LIT");
                return new ExprAttr(match(TokenType.INT_LIT, "INT_LIT").getLexeme(), "vibe");
            case DEC_LIT:
                // 83. <Primary> -> DEC_LIT
                applyProduction(83, "<Primary>", "DEC_LIT");
                return new ExprAttr(match(TokenType.DEC_LIT, "DEC_LIT").getLexeme(), "decimal");
            case STR_LIT:
                // 84. <Primary> -> STR_LIT
                applyProduction(84, "<Primary>", "STR_LIT");
                return new ExprAttr(match(TokenType.STR_LIT, "STR_LIT").getLexeme(), "tea");
            case KW_SLAY:
                // 85. <Primary> -> 'slay'
                applyProduction(85, "<Primary>", "'slay'");
                match(TokenType.KW_SLAY, "'slay'");
                return new ExprAttr("slay", "mood");
            case KW_FLOP:
                // 86. <Primary> -> 'flop'
                applyProduction(86, "<Primary>", "'flop'");
                match(TokenType.KW_FLOP, "'flop'");
                return new ExprAttr("flop", "mood");
            case KW_GHOSTED:
                // 87. <Primary> -> 'ghosted'
                applyProduction(87, "<Primary>", "'ghosted'");
                match(TokenType.KW_GHOSTED, "'ghosted'");
                return new ExprAttr("ghosted", "ghosted");
            case LBR: {
                // 88. <Primary> -> '[' <Expr> ']'
                applyProduction(88, "<Primary>", "'['", "<Expr>", "']'");
                match(TokenType.LBR, "'['");
                ExprAttr inner = parseExpr();
                if (lookahead().getType() == TokenType.RBR) {
                    match(TokenType.RBR, "']'");
                } else {
                    Token bad = lookahead();
                    reportSyntaxError(bad,
                            String.format("Unclosed bracket (Line %d): Expected ']' before '%s'.",
                                    bad.getLine(), bad.getLexeme()),
                            "Phrase-Level: Inserted virtual ']'");
                    popVirtualTerminal("']'");
                }
                return inner;
            }
            case KW_TEA_TIME: {
                // 89. <Primary> -> 'tea_time' '<:' ':>'
                applyProduction(89, "<Primary>", "'tea_time'", "'<:'", "':>'");
                match(TokenType.KW_TEA_TIME, "'tea_time'");
                expectDelimiter(TokenType.ARGO, "'<:'");
                expectClosingArgList();
                String tmp = newTemp();
                emit("input", "", "", tmp);
                return new ExprAttr(tmp, "tea");
            }
            case KW_TO_VIBE:
                // 92. <Primary> -> 'to_vibe' '<:' <Expr> ':>'
                return parseConversion(92, TokenType.KW_TO_VIBE, "'to_vibe'", "s2i", "vibe");
            case KW_TO_DECIMAL:
                // 93. <Primary> -> 'to_decimal' '<:' <Expr> ':>'
                return parseConversion(93, TokenType.KW_TO_DECIMAL, "'to_decimal'", "s2f", "decimal");
            default:
                if (!suppressInCurrentStmt) {
                    reportSyntaxError(la,
                            String.format("Expected expression (Line %d, Col %d): Found '%s' instead.",
                                    la.getLine(), la.getColumn(), la.getLexeme()),
                            "Panic Mode: Skipped to 'nfs'");
                    suppressInCurrentStmt = true;
                }
                panicSkipToNfs();
                return new ExprAttr("_err", "vibe");
        }
    }

    private ExprAttr parseCallTail(Token idTok) {
        String name = idTok.getLexeme();
        if (lookahead().getType() == TokenType.ARGO) {
            // 90. <CallTail> -> '<:' <ArgsOpt> ':>'
            applyProduction(90, "<CallTail>", "'<:'", "<ArgsOpt>", "':>'");
            match(TokenType.ARGO, "'<:'");
            List<ExprAttr> args = parseArgsOptWithTypes();
            expectClosingArgList();
            checkFunctionCall(idTok, args);
            for (ExprAttr a : args) {
                emit("param", a.place, "", "");
            }
            String tmp = newTemp();
            emit("call", name, String.valueOf(args.size()), tmp);
            SymbolTable.SymbolEntry fn = symbolTable.lookup(name);
            String retType = (fn != null && "Function".equals(fn.getKind()) && !"void".equals(fn.getType()))
                    ? fn.getType()
                    : "_err";
            if (fn != null && "Function".equals(fn.getKind()) && "void".equals(fn.getType())) {
                reportSemanticError(idTok,
                        String.format("Void bestie (Line %d): Function '%s' returns nothing and cannot be used inside an expression!",
                                idTok.getLine(), name),
                        "Semantic Check: Rejected void call in expression");
            }
            return new ExprAttr(tmp, retType);
        }
        // 91. <CallTail> -> ε
        applyProduction(91, "<CallTail>");
        SymbolTable.SymbolEntry sym = symbolTable.lookup(name);
        if (sym == null) {
            if (!suppressInCurrentStmt) {
                reportSemanticError(idTok,
                        String.format("Ghosted Symbol (Line %d): Variable '%s' is not declared!",
                                idTok.getLine(), name),
                        "Semantic Check: Rejected undeclared identifier");
            }
            return new ExprAttr(name, "_err");
        }
        if ("Function".equals(sym.getKind())) {
            reportSemanticError(idTok,
                    String.format("Missing call syntax (Line %d): Function '%s' requires '<: ... :>'!",
                            idTok.getLine(), name),
                    "Semantic Check: Rejected bare function reference");
            return new ExprAttr(name, "_err");
        }
        return new ExprAttr(name, sym.getType());
    }

    private ExprAttr parseConversion(int prodNum, TokenType kwType, String kwLabel,
                                     String tacOp, String targetType) {
        applyProduction(prodNum, "<Primary>", kwLabel, "'<:'", "<Expr>", "':>'");
        Token kwTok = match(kwType, kwLabel);

        if (lookahead().getType() != TokenType.ARGO) {
            // Case o: Typecast missing '<:' (e.g., to_vibe s nfs)
            Token bad = lookahead();
            reportSyntaxError(bad,
                    String.format("Missing wrapper (Line %d): Expected '<:' after 'to_vibe'/'to_decimal'.",
                            bad.getLine()),
                    "Panic Mode: Skipped to 'nfs'");
            suppressInCurrentStmt = true;
            popVirtualTerminal("'<:'");
            popVirtualNonTerminal("<Expr>");
            popVirtualTerminal("':>'");
            panicSkipToNfs();
            return new ExprAttr("_err", targetType);
        }

        match(TokenType.ARGO, "'<:'");
        ExprAttr inner = parseExpr();
        if (!"_err".equals(inner.type) && !"tea".equals(inner.type) && !isNumericType(inner.type)) {
            reportSemanticError(kwTok,
                    String.format("Type Mismatch (Line %d): '%s' expects 'tea' (string), found '%s'!",
                            kwTok.getLine(), kwTok.getLexeme(), inner.type),
                    "Semantic Check: Invalid conversion input type");
        }

        if (lookahead().getType() == TokenType.ARGC) {
            match(TokenType.ARGC, "':>'");
        } else {
            // Case n: Typecast missing ':>' (e.g., to_vibe <: s nfs)
            Token bad = lookahead();
            reportSyntaxError(bad,
                    String.format("Unclosed conversion (Line %d): Expected ':>' to close 'to_vibe'/'to_decimal'.",
                            bad.getLine()),
                    "Phrase-Level: Inserted virtual ':>'");
            popVirtualTerminal("':>'");
        }

        String tmp = newTemp();
        emit(tacOp, inner.place, "", tmp);
        return new ExprAttr(tmp, targetType);
    }

    // =========================================================================
    // Error Recovery Helpers & Expectation Checks
    // =========================================================================

    private void expectStatementTerminator() {
        Token la = lookahead();
        if (la.getType() == TokenType.KW_NFS) {
            match(TokenType.KW_NFS, "'nfs'");
            return;
        }
        if (suppressInCurrentStmt) {
            popVirtualTerminal("'nfs'");
            return;
        }
        if (la.getType() == TokenType.SWAP) {
            // Case m: Swap in expression (e.g., vibe x <~ a <=> b nfs)
            reportSyntaxError(la,
                    String.format("Not the vibe (Line %d): '<=>' swap is a statement, not an expression!", la.getLine()),
                    "Panic Mode: Skipped to 'nfs'");
            suppressInCurrentStmt = true;
            popVirtualTerminal("'nfs'");
            panicSkipToNfs();
            return;
        }
        // Case g: Missing 'nfs' (e.g., vibe x <~ 5 vibe y <~ 6 nfs)
        reportSyntaxError(la,
                String.format("No cap, finish your thought (Line %d): Expected 'nfs' before '%s'.",
                        la.getLine(), la.getLexeme()),
                "Phrase-Level: Inserted virtual 'nfs'");
        popVirtualTerminal("'nfs'");
    }

    private void expectClosingArgList() {
        Token la = lookahead();
        if (la.getType() == TokenType.ARGC) {
            match(TokenType.ARGC, "':>'");
            return;
        }
        // Case s: Missing ':>' in call
        reportSyntaxError(la,
                String.format("Missing delimiter (Line %d): Expected ':>' before '%s'.",
                        la.getLine(), la.getLexeme()),
                "Phrase-Level: Inserted virtual ':>'");
        popVirtualTerminal("':>'");
    }

    private void expectDelimiter(TokenType expected, String symbolLabel) {
        if (lookahead().getType() == expected) {
            match(expected, symbolLabel);
        } else {
            Token bad = lookahead();
            reportSyntaxError(bad,
                    String.format("Missing delimiter (Line %d): Expected %s before '%s'.",
                            bad.getLine(), symbolLabel, bad.getLexeme()),
                    "Phrase-Level: Inserted virtual " + symbolLabel);
            popVirtualTerminal(symbolLabel);
        }
    }

    private void panicSkipToNfs() {
        while (lookahead().getType() != TokenType.EOF) {
            TokenType t = lookahead().getType();
            if (t == TokenType.KW_NFS) {
                advanceToken(); // consume 'nfs' to finish statement cleanly
                return;
            }
            if (SYNC.contains(t)) {
                return; // stop before next statement starter or block boundary
            }
            advanceToken();
        }
    }

    private void panicSkipToBlockOrSync() {
        while (lookahead().getType() != TokenType.EOF) {
            TokenType t = lookahead().getType();
            if (t == TokenType.BLKO || t == TokenType.BLKC) {
                return;
            }
            if (t == TokenType.KW_NFS) {
                advanceToken();
                return;
            }
            advanceToken();
        }
    }

    private void panicSkipToSync(boolean consumeNfs) {
        while (lookahead().getType() != TokenType.EOF) {
            TokenType t = lookahead().getType();
            if (SYNC.contains(t)) {
                if (consumeNfs && t == TokenType.KW_NFS) {
                    advanceToken();
                }
                return;
            }
            advanceToken();
        }
    }

    // =========================================================================
    // LL(1) Stack Trace & Token Stream Management
    // =========================================================================

    private Token lookahead() {
        if (pos >= tokens.size()) {
            return tokens.get(tokens.size() - 1);
        }
        return tokens.get(pos);
    }

    private void advanceToken() {
        if (pos < tokens.size() - 1) {
            pos++;
        }
    }

    private Token match(TokenType expected, String terminalLabel) {
        Token tok = lookahead();
        traceMatch(tok, terminalLabel);
        if (!parseStack.isEmpty()) {
            parseStack.pop();
        }
        advanceToken();
        return tok;
    }

    private void applyProduction(int prodNum, String lhs, String... rhsSymbols) {
        String stackBefore = snapshotStack();
        if (!parseStack.isEmpty() && lhs.equals(parseStack.peek())) {
            parseStack.pop();
        }
        for (int i = rhsSymbols.length - 1; i >= 0; i--) {
            parseStack.push(rhsSymbols[i]);
        }
        trace.add(new ParseTraceEntry(
                ++stepCounter,
                "Expand (P" + prodNum + ")",
                stackBefore,
                lookahead().getLexeme(),
                "P" + prodNum + ": " + PRODUCTIONS[prodNum]
        ));
    }

    private void traceMatch(Token tok, String terminalLabel) {
        trace.add(new ParseTraceEntry(
                ++stepCounter,
                "Match " + terminalLabel,
                snapshotStack(),
                tok.getLexeme(),
                "Matched token " + tok.getType()
        ));
    }

    private void popVirtualTerminal(String terminalLabel) {
        if (!parseStack.isEmpty() && terminalLabel.equals(parseStack.peek())) {
            parseStack.pop();
        }
    }

    private void popVirtualNonTerminal(String nonTerminalLabel) {
        if (!parseStack.isEmpty() && nonTerminalLabel.equals(parseStack.peek())) {
            parseStack.pop();
        }
    }

    private void reportSyntaxError(Token tok, String message, String recoveryStrategy) {
        syntaxErrors.add(new SyntaxError(tok.getLine(), tok.getColumn(), message, recoveryStrategy));
        trace.add(new ParseTraceEntry(
                ++stepCounter,
                "Error & Recover",
                snapshotStack(),
                tok.getLexeme(),
                recoveryStrategy
        ));
    }

    private String snapshotStack() {
        List<String> items = new ArrayList<>(parseStack);
        int limit = Math.min(items.size(), 6);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < limit; i++) {
            if (i > 0) sb.append(" ");
            sb.append(items.get(i));
        }
        if (items.size() > limit) {
            sb.append(" ...");
        }
        return sb.toString();
    }

    // =========================================================================
    // L-Attributed TAC Emission Helpers
    // =========================================================================

    private String newTemp() {
        return "t" + (++tempCounter);
    }

    private String newLabel() {
        return "L" + (++labelCounter);
    }

    private void emit(String op, String arg1, String arg2, String result) {
        List<TACInstruction> target = emittingToFunction ? functionTac : mainTac;
        target.add(new TACInstruction(target.size() + 1, op, arg1, arg2, result));
    }

    private void reportSemanticError(Token tok, String message, String recoveryStrategy) {
        semanticErrors.add(new SemanticError(tok.getLine(), tok.getColumn(), message, recoveryStrategy));
    }

    private static boolean isNumericType(String type) {
        return "vibe".equals(type) || "decimal".equals(type);
    }

    private String checkAssignmentType(Token tok, String targetName, String targetType, ExprAttr rhs) {
        if (targetType == null || rhs == null || "_err".equals(rhs.type)) {
            return rhs != null ? rhs.place : "_err";
        }
        if ("ghosted".equals(rhs.type)) {
            if (!"tea".equals(targetType)) {
                reportSemanticError(tok,
                        String.format("Type Mismatch (Line %d): 'ghosted' (null) is only valid for 'tea', not '%s' ('%s')!",
                                tok.getLine(), targetType, targetName),
                        "Semantic Check: Rejected invalid ghosted assignment");
            }
            return rhs.place;
        }
        if (targetType.equals(rhs.type)) {
            return rhs.place;
        }
        if ("decimal".equals(targetType) && "vibe".equals(rhs.type)) {
            String widened = newTemp();
            emit("i2f", rhs.place, "", widened);
            return widened;
        }
        reportSemanticError(tok,
                String.format("Type Mismatch (Line %d): Cannot assign '%s' to '%s' ('%s')! Only 'vibe' -> 'decimal' widening is allowed.",
                        tok.getLine(), rhs.type, targetType, targetName),
                "Semantic Check: Rejected incompatible assignment & disabled TAC");
        return rhs.place;
    }

    private void checkSwapTypes(Token leftTok, Token rightTok, Token swapTok) {
        SymbolTable.SymbolEntry leftSym = symbolTable.lookup(leftTok.getLexeme());
        SymbolTable.SymbolEntry rightSym = symbolTable.lookup(rightTok.getLexeme());
        if (leftSym == null) {
            reportSemanticError(leftTok,
                    String.format("Ghosted Symbol (Line %d): Variable '%s' in swap is not declared!",
                            leftTok.getLine(), leftTok.getLexeme()),
                    "Semantic Check: Rejected undeclared swap variable");
            return;
        }
        if (rightSym == null) {
            reportSemanticError(rightTok,
                    String.format("Ghosted Symbol (Line %d): Variable '%s' in swap is not declared!",
                            rightTok.getLine(), rightTok.getLexeme()),
                    "Semantic Check: Rejected undeclared swap variable");
            return;
        }
        if ("Function".equals(leftSym.getKind()) || "Function".equals(rightSym.getKind())) {
            reportSemanticError(swapTok,
                    String.format("Invalid Swap (Line %d): Cannot swap function names; both sides must be variables!",
                            swapTok.getLine()),
                    "Semantic Check: Rejected function in swap");
            return;
        }
        if (!leftSym.getType().equals(rightSym.getType())) {
            reportSemanticError(swapTok,
                    String.format("Swap Mismatch (Line %d): Cannot swap '%s' (%s) with '%s' (%s)!",
                            swapTok.getLine(), leftTok.getLexeme(), leftSym.getType(),
                            rightTok.getLexeme(), rightSym.getType()),
                    "Semantic Check: Both sides of '<=>' must share the exact same type");
        }
    }

    private void checkConditionMood(Token tok, String construct, ExprAttr cond) {
        if (cond == null || "_err".equals(cond.type) || suppressInCurrentStmt) {
            return;
        }
        if (!"mood".equals(cond.type)) {
            reportSemanticError(tok,
                    String.format("Condition Flop (Line %d): '%s' condition must be 'mood' (boolean), found '%s'!",
                            tok.getLine(), construct, cond.type),
                    "Semantic Check: Condition must evaluate to 'mood'");
        }
    }

    private void checkLogicalOperand(Token tok, String op, ExprAttr operand) {
        if (operand == null || "_err".equals(operand.type) || suppressInCurrentStmt) {
            return;
        }
        if (!"mood".equals(operand.type)) {
            reportSemanticError(tok,
                    String.format("Type Mismatch (Line %d): Operator '%s' requires 'mood' operands, found '%s'!",
                            tok.getLine(), op, operand.type),
                    "Semantic Check: Logical operator requires 'mood'");
        }
    }

    private void checkFunctionCall(Token idTok, List<ExprAttr> args) {
        String name = idTok.getLexeme();
        SymbolTable.SymbolEntry fn = symbolTable.lookup(name);
        if (fn == null || !"Function".equals(fn.getKind())) {
            if (!suppressInCurrentStmt) {
                reportSemanticError(idTok,
                        String.format("Unknown Bestie (Line %d): Function '%s' is not defined!",
                                idTok.getLine(), name),
                        "Semantic Check: Rejected call to undefined function");
            }
            return;
        }
        List<String> expectedParams = fn.getParamTypes();
        if (args.size() != expectedParams.size()) {
            reportSemanticError(idTok,
                    String.format("Wrong Vibes (Line %d): Function '%s' expects %d argument(s), got %d!",
                            idTok.getLine(), name, expectedParams.size(), args.size()),
                    "Semantic Check: Argument count mismatch");
            return;
        }
        for (int i = 0; i < expectedParams.size(); i++) {
            String expectedType = expectedParams.get(i);
            ExprAttr actual = args.get(i);
            String checkedPlace = checkAssignmentType(idTok, "arg #" + (i + 1) + " of " + name, expectedType, actual);
            if (!checkedPlace.equals(actual.place)) {
                args.set(i, new ExprAttr(checkedPlace, expectedType));
            }
        }
    }

    private ExprAttr emitArithmetic(String op, Token opTok, ExprAttr left, ExprAttr right) {
        if ("_err".equals(left.type) || "_err".equals(right.type)) {
            String tmp = newTemp();
            emit(op, left.place, right.place, tmp);
            return new ExprAttr(tmp, "_err");
        }
        if ("+".equals(op) && "tea".equals(left.type) && "tea".equals(right.type)) {
            String tmp = newTemp();
            emit(op, left.place, right.place, tmp);
            return new ExprAttr(tmp, "tea");
        }
        if ("%".equals(op)) {
            if (!"vibe".equals(left.type) || !"vibe".equals(right.type)) {
                reportSemanticError(opTok,
                        String.format("Type Mismatch (Line %d): Operator '%%' requires 'vibe' operands, found '%s' %% '%s'!",
                                opTok.getLine(), left.type, right.type),
                        "Semantic Check: '%' is valid for 'vibe' only");
            }
            String tmp = newTemp();
            emit(op, left.place, right.place, tmp);
            return new ExprAttr(tmp, "vibe");
        }
        if (!isNumericType(left.type) || !isNumericType(right.type)) {
            reportSemanticError(opTok,
                    String.format("Type Mismatch (Line %d): Operator '%s' cannot combine '%s' and '%s'!",
                            opTok.getLine(), op, left.type, right.type),
                    "Semantic Check: Incompatible operand types for '" + op + "'");
            String tmp = newTemp();
            emit(op, left.place, right.place, tmp);
            return new ExprAttr(tmp, "_err");
        }

        String lPlace = left.place;
        String rPlace = right.place;
        String resType = left.type;

        // Implicit numeric widening (i2f) when vibe meets decimal
        if ("decimal".equals(left.type) && "vibe".equals(right.type)) {
            String widened = newTemp();
            emit("i2f", rPlace, "", widened);
            rPlace = widened;
            resType = "decimal";
        } else if ("vibe".equals(left.type) && "decimal".equals(right.type)) {
            String widened = newTemp();
            emit("i2f", lPlace, "", widened);
            lPlace = widened;
            resType = "decimal";
        }

        String tmp = newTemp();
        emit(op, lPlace, rPlace, tmp);
        return new ExprAttr(tmp, resType);
    }

    private ExprAttr emitRelational(String op, Token opTok, ExprAttr left, ExprAttr right) {
        if (!"_err".equals(left.type) && !"_err".equals(right.type)
                && (!isNumericType(left.type) || !isNumericType(right.type))) {
            reportSemanticError(opTok,
                    String.format("Type Mismatch (Line %d): Operator '%s' requires numeric operands, found '%s' and '%s'!",
                            opTok.getLine(), op, left.type, right.type),
                    "Semantic Check: Relational operator requires numeric operands");
        }
        return emitBinary(op, left, right, "mood");
    }

    private ExprAttr emitEquality(String op, Token opTok, ExprAttr left, ExprAttr right) {
        if (!"_err".equals(left.type) && !"_err".equals(right.type)) {
            boolean bothNumeric = isNumericType(left.type) && isNumericType(right.type);
            boolean teaWithGhosted = ("tea".equals(left.type) && "ghosted".equals(right.type))
                    || ("ghosted".equals(left.type) && "tea".equals(right.type));
            if (!left.type.equals(right.type) && !bothNumeric && !teaWithGhosted) {
                reportSemanticError(opTok,
                        String.format("Type Mismatch (Line %d): Cannot compare '%s' with '%s' using '%s'!",
                                opTok.getLine(), left.type, right.type, op),
                        "Semantic Check: Both sides of '" + op + "' must have compatible types");
            }
        }
        return emitBinary(op, left, right, "mood");
    }

    private ExprAttr emitBinary(String op, ExprAttr left, ExprAttr right, String resType) {
        String lPlace = left.place;
        String rPlace = right.place;

        if ("decimal".equals(left.type) && "vibe".equals(right.type)) {
            String widened = newTemp();
            emit("i2f", rPlace, "", widened);
            rPlace = widened;
        } else if ("vibe".equals(left.type) && "decimal".equals(right.type)) {
            String widened = newTemp();
            emit("i2f", lPlace, "", widened);
            lPlace = widened;
        }

        String tmp = newTemp();
        emit(op, lPlace, rPlace, tmp);
        return new ExprAttr(tmp, resType);
    }

    private void assembleFinalTac() {
        finalTac.clear();
        int idx = 1;
        for (TACInstruction ins : functionTac) {
            finalTac.add(ins.withIndex(idx++));
        }
        if (!mainTac.isEmpty()) {
            finalTac.add(new TACInstruction(idx++, "label", "", "", "main"));
            for (TACInstruction ins : mainTac) {
                finalTac.add(ins.withIndex(idx++));
            }
        }
    }

    // =========================================================================
    // TAC Interpreter (Executes Valid L-Attributed TAC for the Output Console)
    // =========================================================================

    private static class TacFrame {
        final Map<String, Object> vars = new HashMap<>();
        final int returnPc;
        final String returnTarget;
        final Deque<Object> incomingArgs = new ArrayDeque<>();
        final List<Object> outgoingParams = new ArrayList<>();

        TacFrame(int returnPc, String returnTarget) {
            this.returnPc = returnPc;
            this.returnTarget = returnTarget;
        }
    }

    /**
     * Executes a valid list of TAC instructions, streaming 'spill' outputs
     * and requesting 'tea_time' inputs via the supplied callbacks.
     */
    public static void executeTac(List<TACInstruction> code,
                                  Supplier<String> inputSupplier,
                                  Consumer<String> outputConsumer) {
        if (code == null || code.isEmpty()) {
            outputConsumer.accept("[Program finished — no executable TAC statements in main]");
            return;
        }

        Map<String, Integer> labels = new HashMap<>();
        Map<String, Integer> funcs = new HashMap<>();
        for (int i = 0; i < code.size(); i++) {
            TACInstruction ins = code.get(i);
            if ("label".equals(ins.getOp())) {
                labels.put(ins.getResult(), i);
            } else if ("func".equals(ins.getOp())) {
                funcs.put(ins.getArg1(), i);
            }
        }

        Integer mainPc = labels.get("main");
        if (mainPc == null) {
            outputConsumer.accept("[Program contains only function definitions — no top-level main statements]");
            return;
        }

        Deque<TacFrame> stack = new ArrayDeque<>();
        TacFrame globalFrame = new TacFrame(-1, "");
        stack.push(globalFrame);

        int pc = mainPc + 1;
        int steps = 0;
        final int MAX_STEPS = 100_000;

        while (pc >= 0 && pc < code.size()) {
            if (++steps > MAX_STEPS) {
                throw new RuntimeException("Infinite loop guard triggered after " + MAX_STEPS + " TAC steps.");
            }

            TACInstruction ins = code.get(pc);
            TacFrame cur = stack.peek();
            String op = ins.getOp();

            switch (op) {
                case "label":
                    pc++;
                    break;
                case "func":
                    pc++;
                    break;
                case "recv":
                    cur.vars.put(ins.getResult(), cur.incomingArgs.isEmpty() ? null : cur.incomingArgs.pollFirst());
                    pc++;
                    break;
                case "endfunc":
                case "return": {
                    Object retVal = ("return".equals(op) && !ins.getArg1().isEmpty())
                            ? evalOperand(ins.getArg1(), cur, globalFrame)
                            : null;
                    if (stack.size() <= 1) {
                        pc = code.size(); // return from main
                    } else {
                        TacFrame finished = stack.pop();
                        TacFrame caller = stack.peek();
                        if (!finished.returnTarget.isEmpty()) {
                            storeVar(finished.returnTarget, retVal, caller, globalFrame, stack.size() == 1);
                        }
                        pc = finished.returnPc;
                    }
                    break;
                }
                case "goto": {
                    Integer target = labels.get(ins.getResult());
                    if (target == null) throw new RuntimeException("Unknown label: " + ins.getResult());
                    pc = target + 1;
                    break;
                }
                case "ifgoto": {
                    Object cond = evalOperand(ins.getArg1(), cur, globalFrame);
                    if (isTruthy(cond)) {
                        Integer target = labels.get(ins.getResult());
                        if (target == null) throw new RuntimeException("Unknown label: " + ins.getResult());
                        pc = target + 1;
                    } else {
                        pc++;
                    }
                    break;
                }
                case "ifFalse": {
                    Object cond = evalOperand(ins.getArg1(), cur, globalFrame);
                    if (!isTruthy(cond)) {
                        Integer target = labels.get(ins.getResult());
                        if (target == null) throw new RuntimeException("Unknown label: " + ins.getResult());
                        pc = target + 1;
                    } else {
                        pc++;
                    }
                    break;
                }
                case "param":
                    cur.outgoingParams.add(evalOperand(ins.getArg1(), cur, globalFrame));
                    pc++;
                    break;
                case "call": {
                    String fnName = ins.getArg1();
                    int nArgs = Integer.parseInt(ins.getArg2());
                    Integer fnIdx = funcs.get(fnName);
                    if (fnIdx == null) {
                        throw new RuntimeException("Undefined function '" + fnName + "' called.");
                    }
                    TacFrame nextFrame = new TacFrame(pc + 1, ins.getResult());
                    int startIdx = Math.max(0, cur.outgoingParams.size() - nArgs);
                    for (int i = startIdx; i < cur.outgoingParams.size(); i++) {
                        nextFrame.incomingArgs.addLast(cur.outgoingParams.get(i));
                    }
                    cur.outgoingParams.subList(startIdx, cur.outgoingParams.size()).clear();
                    stack.push(nextFrame);
                    pc = fnIdx + 1;
                    break;
                }
                case "print": {
                    Object v = evalOperand(ins.getArg1(), cur, globalFrame);
                    outputConsumer.accept(formatValue(v));
                    pc++;
                    break;
                }
                case "input": {
                    String raw = inputSupplier != null ? inputSupplier.get() : "";
                    if (raw == null) raw = "";
                    storeVar(ins.getResult(), raw, cur, globalFrame, stack.size() == 1);
                    pc++;
                    break;
                }
                case "=": {
                    Object v = evalOperand(ins.getArg1(), cur, globalFrame);
                    storeVar(ins.getResult(), v, cur, globalFrame, stack.size() == 1);
                    pc++;
                    break;
                }
                case "neg": {
                    Object v = evalOperand(ins.getArg1(), cur, globalFrame);
                    if (v instanceof Double) {
                        storeVar(ins.getResult(), -((Double) v), cur, globalFrame, stack.size() == 1);
                    } else {
                        storeVar(ins.getResult(), -asLong(v), cur, globalFrame, stack.size() == 1);
                    }
                    pc++;
                    break;
                }
                case "not": {
                    Object v = evalOperand(ins.getArg1(), cur, globalFrame);
                    storeVar(ins.getResult(), !isTruthy(v), cur, globalFrame, stack.size() == 1);
                    pc++;
                    break;
                }
                case "s2i": {
                    Object v = evalOperand(ins.getArg1(), cur, globalFrame);
                    String s = formatValue(v).trim();
                    try {
                        storeVar(ins.getResult(), Long.parseLong(s), cur, globalFrame, stack.size() == 1);
                    } catch (NumberFormatException ex) {
                        throw new RuntimeException("to_vibe failed: '" + s + "' is not a valid integer.");
                    }
                    pc++;
                    break;
                }
                case "s2f": {
                    Object v = evalOperand(ins.getArg1(), cur, globalFrame);
                    String s = formatValue(v).trim();
                    try {
                        storeVar(ins.getResult(), Double.parseDouble(s), cur, globalFrame, stack.size() == 1);
                    } catch (NumberFormatException ex) {
                        throw new RuntimeException("to_decimal failed: '" + s + "' is not a valid decimal.");
                    }
                    pc++;
                    break;
                }
                case "i2f": {
                    Object v = evalOperand(ins.getArg1(), cur, globalFrame);
                    storeVar(ins.getResult(), asDouble(v), cur, globalFrame, stack.size() == 1);
                    pc++;
                    break;
                }
                default: {
                    Object a = evalOperand(ins.getArg1(), cur, globalFrame);
                    Object b = evalOperand(ins.getArg2(), cur, globalFrame);
                    Object r = evalBinaryOp(op, a, b);
                    storeVar(ins.getResult(), r, cur, globalFrame, stack.size() == 1);
                    pc++;
                    break;
                }
            }
        }
    }

    private static void storeVar(String name, Object val, TacFrame cur, TacFrame global, boolean isMain) {
        if (isMain || cur.vars.containsKey(name) || !global.vars.containsKey(name)) {
            cur.vars.put(name, val);
        } else {
            global.vars.put(name, val);
        }
    }

    private static Object evalOperand(String token, TacFrame cur, TacFrame global) {
        if (token == null || token.isEmpty()) return null;
        if ("slay".equals(token)) return Boolean.TRUE;
        if ("flop".equals(token)) return Boolean.FALSE;
        if ("ghosted".equals(token)) return null;
        if (token.startsWith("\"") && token.endsWith("\"") && token.length() >= 2) {
            return unescapeString(token.substring(1, token.length() - 1));
        }
        if (cur.vars.containsKey(token)) return cur.vars.get(token);
        if (global.vars.containsKey(token)) return global.vars.get(token);
        try {
            if (token.contains(".")) return Double.parseDouble(token);
            return Long.parseLong(token);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static Object evalBinaryOp(String op, Object a, Object b) {
        switch (op) {
            case "+":
                if (a instanceof String || b instanceof String) {
                    return formatValue(a) + formatValue(b);
                }
                if (a instanceof Double || b instanceof Double) return asDouble(a) + asDouble(b);
                return asLong(a) + asLong(b);
            case "-":
                if (a instanceof Double || b instanceof Double) return asDouble(a) - asDouble(b);
                return asLong(a) - asLong(b);
            case "*":
                if (a instanceof Double || b instanceof Double) return asDouble(a) * asDouble(b);
                return asLong(a) * asLong(b);
            case "/":
                if (a instanceof Double || b instanceof Double) {
                    double dv = asDouble(b);
                    if (dv == 0.0) throw new RuntimeException("Division by zero!");
                    return asDouble(a) / dv;
                } else {
                    long lv = asLong(b);
                    if (lv == 0L) throw new RuntimeException("Division by zero!");
                    return asLong(a) / lv;
                }
            case "%": {
                long lv = asLong(b);
                if (lv == 0L) throw new RuntimeException("Modulo by zero!");
                return asLong(a) % lv;
            }
            case "<":
                return compareValues(a, b) < 0;
            case "<=":
                return compareValues(a, b) <= 0;
            case ">":
                return compareValues(a, b) > 0;
            case ">=":
                return compareValues(a, b) >= 0;
            case "==":
                return valuesEqual(a, b);
            case "!=":
                return !valuesEqual(a, b);
            default:
                return null;
        }
    }

    private static int compareValues(Object a, Object b) {
        if (a instanceof Number && b instanceof Number) {
            return Double.compare(asDouble(a), asDouble(b));
        }
        return formatValue(a).compareTo(formatValue(b));
    }

    private static boolean valuesEqual(Object a, Object b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        if (a instanceof Number && b instanceof Number) {
            return Double.compare(asDouble(a), asDouble(b)) == 0;
        }
        return a.equals(b);
    }

    private static boolean isTruthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof Number) return ((Number) v).doubleValue() != 0.0;
        if (v instanceof String) return !((String) v).isEmpty();
        return true;
    }

    private static long asLong(Object v) {
        if (v instanceof Number) return ((Number) v).longValue();
        if (v instanceof Boolean) return ((Boolean) v) ? 1L : 0L;
        return 0L;
    }

    private static double asDouble(Object v) {
        if (v instanceof Number) return ((Number) v).doubleValue();
        if (v instanceof Boolean) return ((Boolean) v) ? 1.0 : 0.0;
        return 0.0;
    }

    private static String formatValue(Object v) {
        if (v == null) return "ghosted";
        if (v instanceof Boolean) return ((Boolean) v) ? "slay" : "flop";
        return String.valueOf(v);
    }

    private static String unescapeString(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(i + 1);
                if (n == 'n') { sb.append('\n'); i++; continue; }
                if (n == 't') { sb.append('\t'); i++; continue; }
                if (n == '"') { sb.append('"'); i++; continue; }
                if (n == '\\') { sb.append('\\'); i++; continue; }
            }
            sb.append(c);
        }
        return sb.toString();
    }
}
