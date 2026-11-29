package slaylang.ide;

import slaylang.grammar.FirstFollowCalculator;
import slaylang.grammar.LL1TableBuilder;
import slaylang.grammar.SlayGrammar;
import slaylang.ir.Quadruple;
import slaylang.ir.TacEmitter;
import slaylang.lexer.Lexer;
import slaylang.lexer.Token;
import slaylang.parser.LL1Parser;
import slaylang.parser.ParseTraceStep;
import slaylang.semantic.SymbolEntry;
import slaylang.util.Diagnostic;
import slaylang.util.DiagnosticCollector;

import java.util.List;

/**
 * Facade connecting the pure compiler core ({@link Lexer}, {@link LL1TableBuilder},
 * {@link LL1Parser}) to the Desktop IDE and background checks.
 */
public final class CompilerService {
    private CompilerService() {
    }

    public record CompilationResult(
            String source,
            List<Token> tokens,
            List<Diagnostic> diagnostics,
            List<ParseTraceStep> trace,
            List<SymbolEntry> symbols,
            List<Quadruple> tac,
            String formattedTac,
            boolean hasErrors,
            long elapsedMillis
    ) {
        public long errorCount() {
            return diagnostics.stream().filter(Diagnostic::isError).count();
        }

        public long warningCount() {
            return diagnostics.stream().filter(Diagnostic::isWarning).count();
        }
    }

    public static CompilationResult compile(String source) {
        long startNs = System.nanoTime();
        DiagnosticCollector diagnostics = new DiagnosticCollector();
        List<Token> tokens = new Lexer(source, diagnostics).tokenize();
        LL1Parser.ParseResult parsed = new LL1Parser(LL1TableBuilder.get(), tokens, diagnostics).parse();
        String formattedTac = parsed.hasErrors() ? "" : TacEmitter.formatListing(parsed.quadruples());
        long elapsedMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
        return new CompilationResult(
                source,
                tokens,
                parsed.diagnostics(),
                parsed.trace(),
                parsed.symbols(),
                parsed.quadruples(),
                formattedTac,
                parsed.hasErrors(),
                elapsedMs
        );
    }

    public static SlayGrammar grammar() {
        return SlayGrammar.get();
    }

    public static FirstFollowCalculator firstFollow() {
        return LL1TableBuilder.get().firstFollow();
    }

    public static LL1TableBuilder ll1Table() {
        return LL1TableBuilder.get();
    }
}
