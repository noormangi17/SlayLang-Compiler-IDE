# SlayLang Compiler IDE

A modular Java (JDK 17+) compiler and interactive Swing IDE for **SlayLang**, implementing lexical analysis, predictive LL(1) syntax analysis (93 productions), panic-mode and phrase-level error recovery, scoped semantic type checking, L-attributed Three-Address Code (TAC) generation, and an inline TAC runtime console.

---

## Project Structure

```text
Compiler/
├── .vscode/
│   ├── launch.json               # VS Code Run/Debug configuration (Main)
│   └── settings.json             # Sets sourcePaths=src and outputPath=out
├── src/
│   ├── TokenType.java            # Enum of all 20 reserved words, delimiters, operators, and literals
│   ├── Token.java                # Token data model (type, lexeme, line, column, category)
│   ├── Lexer.java                # Maximal-munch scanner, 2-char lookahead (<=>), and lexical recovery
│   ├── SymbolTable.java          # Scoped symbol table tracking variables, parameters, functions & defaults
│   ├── TACInstruction.java       # Quadruple IR model (op, arg1, arg2, result) and readable TAC formatter
│   ├── ParserAndCodeGen.java     # 93-production LL(1) parser, recovery, semantic type checker, TAC & VM
│   ├── CompilerGUI.java          # Dark IDE Swing interface with inline CMD-style output/input console
│   └── Main.java                 # Application entry point
├── out/                          # Compiled .class files (Java 17 bytecode)
├── examples/                     # Sample .slay test programs (valid & invalid)
├── .gitignore
└── README.md
```

---

## Build & Run

### 1. Run Compiled Classes (Terminal)
From the project root (`Compiler/`):
```powershell
java -cp out Main
```

### 2. Run Executable JAR
```powershell
java -jar dist\SlayLang.jar
```

### 3. Recompile from Source & Rebuild JAR
```powershell
javac --release 17 -encoding UTF-8 -d out src\*.java
jar cfm dist\SlayLang.jar dist\manifest.txt -C out .
```

### 4. Run in VS Code / IntelliJ IDEA
- **VS Code:** Open the `Compiler/` folder and press `F5` (uses `.vscode/launch.json` and `.vscode/settings.json`). If VS Code shows a cached classpath error, run **`Java: Clean Java Language Server Workspace`** once.
- **IntelliJ IDEA:** Open `Compiler/`, mark `src/` as **Sources Root**, and run `Main.main()`.
