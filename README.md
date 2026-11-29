# SlayLang Compiler & Studio IDE

A clean, dependency-free Java 17+ implementation of the **SlayLang** compiler, Three-Address Code (TAC) interpreter, CLI runner, and Swing Studio IDE built directly from the specification *"SlayLang: Language Design and Compiler Processing"* (97-production LL(1) grammar with Prompted Input and Multi-Item Output).

---

## Project Structure

```text
Compiler/
├── src/slaylang/
│   ├── Main.java                     # CLI entry (compile, --tokens, --tac, --table, --no-run)
│   ├── IdeMain.java                  # Desktop IDE entry (SlayLang Studio)
│   ├── util/
│   │   ├── Diagnostic.java           # Structured line/col error & warning records
│   │   └── DiagnosticCollector.java  # Diagnostic accumulator across phases
│   ├── lexer/
│   │   ├── TokenType.java            # 20 reserved keywords, operators, delimiters, literals
│   │   ├── Token.java                # Immutable token & synthetic virtual-token builder
│   │   └── Lexer.java                # Maximal-munch scanner + lookahead '<' family
│   ├── grammar/
│   │   ├── GrammarSymbol.java        # Terminal / NonTerminal / ActionSymbol union
│   │   ├── TerminalSymbol.java
│   │   ├── NonTerminal.java          # All 44 non-terminals
│   │   ├── ActionSymbol.java         # L-attributed SDT action markers
│   │   ├── Production.java           # Numbered CFG productions
│   │   ├── SlayGrammar.java          # Exact 97 productions (Sec 3.1 + Appendix E.2)
│   │   ├── FirstFollowCalculator.java# Computed NULLABLE, FIRST, and FOLLOW sets
│   │   └── LL1TableBuilder.java      # Table M[A, a] with startup LL(1) conflict check
│   ├── parser/
│   │   ├── ParseTraceStep.java       # Predictive stack step snapshot
│   │   └── LL1Parser.java            # Explicit-stack LL(1) parser + recovery + SDT driver
│   ├── semantic/
│   │   ├── SlayType.java             # vibe, decimal, tea, mood, void, ERR + widening
│   │   ├── SymbolKind.java           # variable, parameter, function
│   │   ├── SymbolEntry.java          # Symbol metadata & signatures
│   │   └── SymbolTable.java          # Nested block/loop/function scopes
│   ├── ir/
│   │   ├── TacOp.java                # TAC opcodes (i2f, s2i, s2f, write, newline, etc.)
│   │   ├── Quadruple.java            # 4-tuple instruction & listing formatter
│   │   └── TacEmitter.java           # Temp/label allocator & function/main code layout
│   ├── interp/
│   │   ├── InputProvider.java        # Console input abstraction
│   │   ├── OutputSink.java           # Output abstraction
│   │   ├── ConsoleOutputSink.java    # CLI stdout sink
│   │   └── TacInterpreter.java       # TAC virtual machine (recursion, strict casts, checks)
│   └── ide/
│       ├── CompilerService.java      # Shared compile facade for IDE phases
│       └── MainFrame.java            # Dark SlayLang IDE (Editor, 4 Phase Tabs, Diagnostics & Console)
├── examples/                         # Ready-to-run .slay sample programs
├── tests/
│   └── SlayLangTestSuite.java        # Automated verification suite for all PDF rules
├── out/                              # Compiled bytecode output (VS Code default)
├── SlayLang.jar                      # Runnable JAR (root directory; IDE + CLI)
├── .vscode/                          # Launch & Java source path settings
├── build.bat                         # Compiles src/ -> out/ and builds SlayLang.jar
└── run-ide.bat                       # Launches SlayLang Compiler IDE
```

---

## Build & Run (Zero External Dependencies / No Maven)

Requires **Java 17+** (`javac`, `java`, `jar`).

### Compile & Package (`SlayLang.jar`)
```bat
build.bat
```
This compiles `src/` into `out/` and creates `SlayLang.jar` directly in the project root folder (`Compiler\SlayLang.jar`).

### Launch Desktop IDE
- **Double-click** `SlayLang.jar` or `run-ide.bat`, OR run:
```bat
java -jar SlayLang.jar
```
- Or press **F5** in VS Code (`Run SlayLang IDE`).

### Run from CLI
```bat
java -jar SlayLang.jar examples\01_case_study_maxOf.slay --tac
```
CLI flags: `--tokens`, `--tac`, `--table`, `--no-run`.

---

## IDE Overview (`SlayLang Compiler IDE`)

- **Two-Row Dark Toolbar**: Preset switcher (6 built-in `.slay` examples), `Compile & Run Program`, `Run All Phases`, `Open .slay`, `Save .slay`, `Clear`, and quick buttons for phases 1–4.
- **Left Panel**: Line-numbered `.slay` code editor with live syntax highlighting (`Cyan: Types`, `Emerald: Delimiters`, `Purple: Keywords`, `Lime: Strings`, `Orange: Numbers`) and Slay status banner (`[SLAY]` / `[FLOP ERA]`).
- **Right Panel (4 Phase Inspector Tabs)**:
  1. `1. Lexical Analysis` — Token stream (`Line | Col | Lexeme | Token Type | Category`)
  2. `2. LL(1) Syntax Trace` — Predictive stack trace + sub-tabs for **97 Productions**, **FIRST & FOLLOW**, and **LL(1) Table**
  3. `3. Symbol Table` — Scoped variables, parameters, and functions (`Identifier | Type / Signature | Kind | Scope | Level | Line`)
  4. `4. Intermediate Code (TAC)` — Side-by-side **Readable TAC** and **Quadruples Table**
- **Bottom Dual Console**:
  - **Left**: `Diagnostics & Error Recovery Console` (click any Lexical/Syntactic/Semantic row to jump to that line)
  - **Right**: `Output Console (spill / tea_time runtime)` with inline terminal-style `tea_time` input (no modal popup dialog)

### Run Automated Verification Tests
```bat
javac --release 17 -encoding UTF-8 -cp out -d out tests\SlayLangTestSuite.java
java -cp out SlayLangTestSuite
```

---

## Report Section-to-Code Mapping

| Report Section | Topic | Implementation |
| --- | --- | --- |
| **Section 2** | Lexical rules, 20 keywords, `'<'` lookahead, multi-error recovery | `slaylang.lexer.TokenType`, `Lexer` |
| **Section 3 & E.2** | Exact 97 productions, FIRST/FOLLOW, conflict-free LL(1) table, trace | `SlayGrammar`, `FirstFollowCalculator`, `LL1TableBuilder`, `LL1Parser` |
| **Section 4 & E.6** | `SYNC` panic mode + phrase-level insertions `(f)–(u)` & `X1–X4` | `LL1Parser` |
| **Section 5 & E.4–E.5** | L-attributed TAC IR, short-circuit `&&`/`\|\|`, loops, calls, I/O | `LL1Parser`, `TacEmitter`, `Quadruple` |
| **Section 6 & E.4** | Scoped symbol table, widening `i2f`, `ghosted` rules, `S1–S18` errors | `SymbolTable`, `SlayType`, `LL1Parser` |
| **Section 7.4** | Case Study (`maxOf`, swap, `main_character`, exact `t1..t8` / `L1..L8`) | Verified in `tests/SlayLangTestSuite.java` |

---

## Assumptions

1. **`spill` TAC representation:** Per Appendix E.4 ("`print x` from Section 5.1 is kept as an abbreviation of `write x` followed by `newline`"), single-item `spill :: expr :: nfs` emits `print expr` so Section 5.3 and Case Study 7.4 TAC listings match verbatim, while multi-item `spill :: a ~ b :: nfs` emits `write a`, `write b`, `newline`.
2. **Malformed decimal literal (`3.`):** Per Section 4.3(q), `3.` emits a **lexical warning** (does not block TAC generation on `decimal`), repairs `literalValue` to `3.0`, and continues scanning cleanly without emitting a spurious `.` token error.
3. **Runtime casts (`to_vibe`, `to_decimal`):** Non-numeric strings (e.g. `"noor"`) raise an explicit runtime error (`Line X: runtime error: to_vibe could not parse integer...`) rather than silently defaulting to `0`.
4. **Cascade suppression:** Syntax error reporting emits at most one syntax diagnostic per source line/construct during recovery so single mistakes do not flood the Problems view.
