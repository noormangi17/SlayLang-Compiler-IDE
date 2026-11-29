package slaylang;

import slaylang.grammar.LL1TableBuilder;
import slaylang.interp.ConsoleOutputSink;
import slaylang.interp.TacInterpreter;
import slaylang.ir.Quadruple;
import slaylang.ir.TacEmitter;
import slaylang.lexer.Lexer;
import slaylang.lexer.Token;
import slaylang.parser.LL1Parser;
import slaylang.util.Diagnostic;
import slaylang.util.DiagnosticCollector;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Command-line compiler and runner for SlayLang programs.
 * Usage: {@code java -cp out slaylang.Main <program.slay> [--tokens --tac --table --no-run]}
 */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        if (args.length == 0) {
            IdeMain.main(args);
            return;
        }

        Path file = Path.of(args[0]);
        boolean showTokens = false;
        boolean showTac = false;
        boolean showTable = false;
        boolean noRun = false;

        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
                case "--tokens" -> showTokens = true;
                case "--tac" -> showTac = true;
                case "--table" -> showTable = true;
                case "--no-run" -> noRun = true;
                default -> {
                    System.err.println("Unknown option: " + args[i]);
                    System.exit(1);
                }
            }
        }

        if (showTable) {
            System.out.println("=== LL(1) PARSING TABLE ===");
            System.out.println(LL1TableBuilder.get().formatTable());
        }

        String source;
        try {
            source = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            System.err.println("Error reading file '" + file + "': " + ex.getMessage());
            System.exit(1);
            return;
        }

        DiagnosticCollector diagnostics = new DiagnosticCollector();
        List<Token> tokens = new Lexer(source, diagnostics).tokenize();

        if (showTokens) {
            System.out.println("=== TOKENS ===");
            for (Token t : tokens) {
                System.out.println("  " + t);
            }
        }

        LL1Parser.ParseResult result = new LL1Parser(tokens, diagnostics).parse();

        for (Diagnostic d : result.diagnostics()) {
            if (d.isWarning()) {
                System.out.println(d);
            } else {
                System.err.println(d);
            }
        }

        if (result.hasErrors()) {
            System.err.println("Compilation failed with " + diagnostics.errorCount() + " error(s).");
            System.exit(2);
            return;
        }

        List<Quadruple> tac = result.quadruples();
        if (showTac) {
            System.out.println("=== THREE-ADDRESS CODE ===");
            System.out.print(TacEmitter.formatListing(tac));
        }

        if (!noRun) {
            BufferedReader reader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
            TacInterpreter interpreter = new TacInterpreter(tac);
            try {
                interpreter.execute(() -> {
                    try {
                        return reader.readLine();
                    } catch (IOException e) {
                        return "";
                    }
                }, new ConsoleOutputSink());
            } catch (TacInterpreter.SlayRuntimeException rt) {
                System.err.println(rt.getMessage());
                System.exit(3);
            }
        }
    }
}
