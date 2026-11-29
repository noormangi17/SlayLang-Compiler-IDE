import slaylang.grammar.FirstFollowCalculator;
import slaylang.grammar.LL1TableBuilder;
import slaylang.grammar.NonTerminal;
import slaylang.grammar.SlayGrammar;
import slaylang.ide.CompilerService;
import slaylang.interp.OutputSink;
import slaylang.interp.TacInterpreter;
import slaylang.ir.TacEmitter;
import slaylang.lexer.Lexer;
import slaylang.lexer.Token;
import slaylang.lexer.TokenType;
import slaylang.parser.LL1Parser;
import slaylang.util.Diagnostic;
import slaylang.util.DiagnosticCollector;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Standalone verification suite validating every lexical, LL(1) grammar, error-recovery,
 * semantic, TAC codegen, and runtime rule specified in the SlayLang PDF Report.
 */
public final class SlayLangTestSuite {
    private static int passed = 0;

    public static void main(String[] args) {
        testLexerKeywordsAndLookahead();
        testLexerErrorsAndMalformedDecimal();
        testGrammarAndZeroConflicts();
        testParserTraceForSwap();
        testErrorRecoverySuite();
        testSemanticDiagnosticsS1ToS18();
        testExactCaseStudy74();
        testRecursionAndControlFlow();
        testPromptedInputAndMultiItemOutput();
        testInvalidConversionRuntimeError();
        System.out.println("ALL " + passed + " TEST SUITES PASSED.");
    }

    private static void testLexerKeywordsAndLookahead() {
        String src = "vibe tea decimal mood spill tea_time to_vibe to_decimal clock plot_twist "
                + "era main_character im_out keep_sliding periodt bestie slay flop ghosted nfs "
                + "tea_timer to_vibes << <: <~ <=> <= < >> >= > :: :> == != && || ! + - -> * / % [ ] ~";
        DiagnosticCollector d = new DiagnosticCollector();
        List<Token> toks = new Lexer(src, d).tokenize();
        assertTrue(!d.hasErrors(), "Unexpected lex error on valid tokens");
        assertEq(TokenType.ID, toks.get(20).type(), "tea_timer should be ID");
        assertEq(TokenType.ID, toks.get(21).type(), "to_vibes should be ID");
        assertEq(TokenType.BLKO, toks.get(22).type(), "<<");
        assertEq(TokenType.ARGO, toks.get(23).type(), "<:");
        assertEq(TokenType.ASSIGN, toks.get(24).type(), "<~");
        assertEq(TokenType.SWAP, toks.get(25).type(), "<=>");
        assertEq(TokenType.LE, toks.get(26).type(), "<=");
        assertEq(TokenType.LT, toks.get(27).type(), "<");
        assertEq(TokenType.ARROW, toks.get(40).type(), "->");
        passed++;
    }

    private static void testLexerErrorsAndMalformedDecimal() {
        String src = "vibe x = 5 nfs\nvibe y <~ 3. nfs\nspill :: \"open\n@ & | :";
        DiagnosticCollector d = new DiagnosticCollector();
        new Lexer(src, d).tokenize();
        assertTrue(d.all().stream().anyMatch(x -> x.message().contains("assignment in SlayLang is '<~'")), "lone = msg");
        assertTrue(d.all().stream().anyMatch(x -> x.severity() == Diagnostic.Severity.WARNING
                && x.message().contains("Malformed decimal literal")), "3. warning");
        assertTrue(d.all().stream().anyMatch(x -> x.message().contains("Unterminated string literal")), "unterminated str");
        assertTrue(d.all().stream().anyMatch(x -> x.message().contains("'@'")), "@ error");
        assertTrue(d.all().stream().anyMatch(x -> x.message().contains("'&'")), "& error");
        assertTrue(d.all().stream().anyMatch(x -> x.message().contains("'|'")), "| error");
        assertTrue(d.all().stream().anyMatch(x -> x.message().contains("':'")), ": error");
        passed++;
    }

    private static void testGrammarAndZeroConflicts() {
        SlayGrammar g = SlayGrammar.get();
        assertEq(97, g.productions().size(), "Grammar must have 97 productions");
        LL1TableBuilder tbl = LL1TableBuilder.get();
        FirstFollowCalculator ff = tbl.firstFollow();
        assertTrue(ff.isNullable(NonTerminal.PRINT_TAIL), "PrintTail nullable");
        assertTrue(ff.isNullable(NonTerminal.PROMPT_OPT), "PromptOpt nullable");
        assertTrue(ff.firstOf(NonTerminal.PRINT_TAIL).contains(TokenType.SEP), "FIRST(PrintTail) has ~");
        assertTrue(ff.followOf(NonTerminal.PRINT_TAIL).contains(TokenType.COND), "FOLLOW(PrintTail) has ::");
        assertTrue(ff.followOf(NonTerminal.PROMPT_OPT).contains(TokenType.ARGC), "FOLLOW(PromptOpt) has :>");
        passed++;
    }

    private static void testParserTraceForSwap() {
        CompilerService.CompilationResult res = CompilerService.compile("vibe a <~ 1 nfs\nvibe b <~ 2 nfs\na <=> b nfs\n");
        assertTrue(!res.hasErrors(), "Valid swap should compile cleanly");
        assertTrue(res.trace().stream().anyMatch(s -> s.action().contains("<=>")), "Trace contains swap rule 24");
        passed++;
    }

    private static void testErrorRecoverySuite() {
        assertDiag("vibe x <~ 1 < 2 < 3 nfs", "Relational operators cannot be chained");
        assertDiag("vibe x <~ 5\nvibe y <~ 6 nfs", "Expected 'nfs'");
        assertDiag("plot_twist << >>", "'plot_twist' without matching 'clock'");
        assertDiag("clock (slay) << >>", "Expected '::' after 'clock'");
        assertDiag("vibe a <~ 1 nfs\na <=> 5 nfs", "Expected identifier after '<=>'");
        assertDiag("vibe a <~ 1 nfs\nvibe b <~ 2 nfs\nvibe c <~ 3 nfs\na <=> b <=> c nfs", "swap cannot be chained");
        assertDiag("vibe x <~ 1 nfs\nmain_character :: vibe i <~ 0 ~ i < 3 ~ i <=> x :: << >>", "Expected '<~' in for-loop update");
        assertDiag("vibe a <~ 1 nfs\nvibe b <~ 2 nfs\nvibe x <~ a <=> b nfs", "swap is a statement");
        assertDiag("tea s <~ \"5\" nfs\nvibe x <~ to_vibe <: s nfs", "Expected ':>'");
        assertDiag("tea s <~ \"5\" nfs\nvibe x <~ to_vibe s nfs", "Expected '<:' after 'to_vibe'");
        assertDiag("clock :: slay << spill :: 1 :: nfs >>", "Expected '::' before '<<'");
        assertDiag("bestie f <: vibe a ~ vibe b :> << >>\nf <: 1 ~ 2 nfs", "Expected ':>'");
        assertDiag("<<\nvibe x <~ 1 nfs", "Unclosed block");
        assertDiag("bestie f <: x :> << >>", "Expected a type before parameter 'x'");
        assertDiag("spill :: \"a\" \"b\" :: nfs", "Expected '~' or '::' between items");
        assertDiag("spill :: \"a\" ~ :: nfs", "Expected an expression after '~'");
        assertDiag("tea x <~ tea_time <: \"a\" ~ \"b\" :> nfs", "tea_time takes at most one prompt");
        passed++;
    }

    private static void testSemanticDiagnosticsS1ToS18() {
        assertDiag("z <~ 5 nfs", "undeclared identifier 'z'");
        assertDiag("vibe a <~ 1 nfs\nvibe a <~ 2 nfs", "redeclaration of 'a'");
        assertDiag("vibe a <~ \"bad\" nfs", "cannot initialise vibe with tea");
        assertDiag("vibe a <~ 3.5 nfs", "cannot initialise vibe with decimal");
        assertDiag("vibe a <~ ghosted nfs", "ghosted is tea only");
        assertDiag("vibe x <~ 1 nfs\nclock :: x :: << >>", "condition of clock must be mood");
        assertDiag("vibe a <~ 1 nfs\ntea b <~ \"hi\" nfs\na <=> b nfs", "cannot swap vibe with tea");
        assertDiag("vibe a <~ to_vibe <: 5 :> nfs", "to_vibe needs tea, got vibe");
        assertDiag("decimal x <~ 3.5 % 2.0 nfs", "operands of % must be vibe");
        assertDiag("vibe x <~ 5 + \"a\" nfs", "cannot add vibe and tea");
        assertDiag("bestie add <: vibe x ~ vibe y :> -> vibe << periodt x + y nfs >>\nvibe r <~ add <: 1 :> nfs", "expects 2 arguments, got 1");
        assertDiag("bestie add <: vibe x ~ vibe y :> -> vibe << periodt x + y nfs >>\nvibe r <~ add <: 1 ~ \"no\" :> nfs", "argument 2 of add");
        assertDiag("periodt 5 nfs", "periodt outside a function");
        assertDiag("bestie f <: :> -> vibe << periodt nfs >>", "function must return a value");
        assertDiag("im_out nfs", "im_out outside a loop");
        assertDiag("clock :: slay :: << bestie inner <: :> << >> >>", "global level");
        assertDiag("bestie fn <: :> -> vibe << periodt 1 nfs >>\nvibe x <~ fn nfs", "used without a call");
        assertDiag("bestie show <: :> << >>\nvibe x <~ show <: :> nfs", "void function 'show' used in an expression");
        assertDiag("tea x <~ tea_time <: 5 :> nfs", "tea_time prompt must be tea, got vibe");
        // Verify zero TAC emitted on errors
        CompilerService.CompilationResult errRes = CompilerService.compile("vibe a <~ \"wrong\" nfs");
        assertTrue(errRes.hasErrors() && errRes.tac().isEmpty(), "No TAC allowed on error");
        passed++;
    }

    private static void testExactCaseStudy74() {
        String code = """
                bestie maxOf <: vibe x ~ vibe y :> -> vibe <<
                    clock :: x > y :: << periodt x nfs >>
                    plot_twist << periodt y nfs >>
                >>
                vibe a <~ 3 nfs
                vibe b <~ 7 nfs
                clock :: a < b :: << a <=> b nfs >>
                vibe total <~ 0 nfs
                main_character :: vibe i <~ 1 ~ i <= 3 ~ i <~ i + 1 :: <<
                    total <~ total + maxOf <: a ~ i * 2 :> nfs
                >>
                spill :: total :: nfs
                """;
        CompilerService.CompilationResult res = CompilerService.compile(code);
        assertTrue(!res.hasErrors(), "Case study 7.4 compiled with errors: " + res.diagnostics());
        String expectedTac = """
                func maxOf, 2
                    recv x
                    recv y
                    t1 = x > y
                    ifFalse t1 goto L1
                    return x
                    goto L2
                L1:
                    return y
                L2:
                endfunc
                main:
                    a = 3
                    b = 7
                    t2 = a < b
                    ifFalse t2 goto L3
                    t3 = a
                    a = b
                    b = t3
                L3:
                    total = 0
                    i = 1
                L5:
                    t4 = i <= 3
                    ifFalse t4 goto L8
                    goto L7
                L6:
                    t5 = i + 1
                    i = t5
                    goto L5
                L7:
                    t6 = i * 2
                    param a
                    param t6
                    t7 = call maxOf, 2
                    t8 = total + t7
                    total = t8
                    goto L6
                L8:
                    print total
                """;
        assertEq(normalize(expectedTac), normalize(TacEmitter.formatListing(res.tac())), "Exact Case Study 7.4 TAC mismatch");
        assertEq("21\n", run(res, List.of()), "Case Study 7.4 output");
        passed++;
    }

    private static void testRecursionAndControlFlow() {
        String fact = """
                bestie fact <: vibe n :> -> vibe <<
                    clock :: n <= 1 :: << periodt 1 nfs >>
                    periodt n * fact <: n - 1 :> nfs
                >>
                main_character :: vibe k <~ 1 ~ k <= 3 ~ k <~ k + 1 :: <<
                    spill :: fact <: k :> :: nfs
                >>
                """;
        CompilerService.CompilationResult res = CompilerService.compile(fact);
        assertTrue(!res.hasErrors(), "Recursion test errors: " + res.diagnostics());
        assertEq("1\n2\n6\n", run(res, List.of()), "fact(1..3)");
        passed++;
    }

    private static void testPromptedInputAndMultiItemOutput() {
        String ioProg = """
                vibe age <~ to_vibe <: tea_time <: "Age: " :> :> nfs
                tea name <~ tea_time <: "Name: " :> nfs
                spill :: name ~ " is " ~ age :: nfs
                """;
        CompilerService.CompilationResult res = CompilerService.compile(ioProg);
        assertTrue(!res.hasErrors(), "Prompted IO compile errors: " + res.diagnostics());
        assertEq("Age: Name: Faryal is 20\n", run(res, List.of("20", "Faryal")), "Prompted I/O execution");
        passed++;
    }

    private static void testInvalidConversionRuntimeError() {
        String prog = "vibe age <~ to_vibe <: tea_time <: :> :> nfs";
        CompilerService.CompilationResult res = CompilerService.compile(prog);
        assertTrue(!res.hasErrors(), "Compile ok");
        boolean threw = false;
        try {
            run(res, List.of("noor"));
        } catch (TacInterpreter.SlayRuntimeException ex) {
            threw = ex.getMessage().contains("to_vibe could not parse integer");
        }
        assertTrue(threw, "Invalid integer conversion must raise runtime error instead of silently returning 0");
        passed++;
    }

    private static void assertDiag(String source, String expectedSubstring) {
        CompilerService.CompilationResult res = CompilerService.compile(source);
        boolean found = res.diagnostics().stream()
                .anyMatch(d -> d.message().toLowerCase().contains(expectedSubstring.toLowerCase()));
        assertTrue(found, "Expected diagnostic containing '" + expectedSubstring + "' for:\n"
                + source + "\nGot: " + res.diagnostics());
    }

    private static String run(CompilerService.CompilationResult res, List<String> inputs) {
        Deque<String> q = new ArrayDeque<>(inputs);
        StringBuilder out = new StringBuilder();
        new TacInterpreter(res.tac()).execute(
                () -> q.isEmpty() ? "" : q.pollFirst(),
                new OutputSink() {
                    @Override public void write(String text) { out.append(text); }
                    @Override public void writeln(String text) { out.append(text).append('\n'); }
                }
        );
        return out.toString();
    }

    private static String normalize(String s) {
        return s.replace("\r\n", "\n").trim();
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError(msg);
        }
    }

    private static void assertEq(Object expected, Object actual, String msg) {
        if (!expected.equals(actual)) {
            throw new AssertionError(msg + " — expected:\n" + expected + "\nactual:\n" + actual);
        }
    }
}
