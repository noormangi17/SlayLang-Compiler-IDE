package slaylang.ide;

import slaylang.grammar.FirstFollowCalculator;
import slaylang.grammar.LL1TableBuilder;
import slaylang.grammar.NonTerminal;
import slaylang.grammar.Production;
import slaylang.grammar.SlayGrammar;
import slaylang.interp.InputProvider;
import slaylang.interp.OutputSink;
import slaylang.interp.TacInterpreter;
import slaylang.ir.Quadruple;
import slaylang.lexer.Lexer;
import slaylang.lexer.Token;
import slaylang.lexer.TokenType;
import slaylang.parser.LL1Parser;
import slaylang.parser.ParseTraceStep;
import slaylang.semantic.SymbolEntry;
import slaylang.util.Diagnostic;
import slaylang.util.DiagnosticCollector;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextPane;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;
import javax.swing.text.Element;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * Dark-themed SlayLang Compiler IDE matching the original SlayLang Compiler IDE layout:
 * - Two-row toolbar (Preset selector, Compile &amp; Run, Run All Phases, Open/Save/Clear, 4 Phase buttons)
 * - Left: Line-numbered syntax-highlighted .slay Editor + Slay Status Banner
 * - Right: 4 Phase Inspector Tabs (1. Lexical Analysis, 2. LL(1) Syntax Trace &amp; Grammar,
 *   3. Symbol Table, 4. Intermediate Code (TAC) split Readable + Quadruples)
 * - Bottom: Dual Console (Diagnostics &amp; Error Recovery Table + Interactive cmd-style Output Console)
 */
public final class MainFrame extends JFrame {

    // ---- Dark IDE Color Palette ----
    private static final Color BG_WINDOW     = new Color(0x0F, 0x17, 0x2A);
    private static final Color BG_PANEL      = new Color(0x1E, 0x29, 0x3B);
    private static final Color BG_EDITOR     = new Color(0x0B, 0x11, 0x20);
    private static final Color BG_ROW_ALT    = new Color(0x16, 0x20, 0x33);
    private static final Color BG_GUTTER     = new Color(0x13, 0x1C, 0x2E);
    private static final Color BORDER_SUBTLE = new Color(0x33, 0x41, 0x55);
    private static final Color TEXT_PRIMARY  = new Color(0xF1, 0xF5, 0xF9);
    private static final Color TEXT_MUTED    = new Color(0x94, 0xA3, 0xB8);

    // ---- Live Syntax Highlighting Colors ----
    private static final Color HL_DATATYPE   = new Color(0x38, 0xBD, 0xF8); // Sky Cyan (vibe, tea, decimal, mood)
    private static final Color HL_KEYWORD    = new Color(0xC0, 0x84, 0xFC); // Purple (clock, era, bestie, spill, etc.)
    private static final Color HL_LITERAL_KW = new Color(0xFB, 0xBF, 0x24); // Amber (slay, flop, ghosted)
    private static final Color HL_DELIMITER  = new Color(0x34, 0xD3, 0x99); // Emerald Mint (<<, >>, ::, <~, <=>, etc.)
    private static final Color HL_OPERATOR   = new Color(0xFB, 0x71, 0x85); // Rose (+, -, *, /, ==, &&, etc.)
    private static final Color HL_STRING     = new Color(0xA3, 0xE6, 0x35); // Lime Green ("...")
    private static final Color HL_NUMBER     = new Color(0xFB, 0x92, 0x3C); // Orange (12, 3.14)
    private static final Color HL_COMMENT    = new Color(0x64, 0x74, 0x8B); // Slate Italic (## ...)

    private static final Color ACCENT_EXEC   = new Color(0x05, 0x96, 0x69); // Emerald Run Button
    private static final Color ACCENT_RUN    = new Color(0x63, 0x66, 0xF1); // Indigo Run All Phases
    private static final Color ACCENT_PHASE  = new Color(0x28, 0x35, 0x48);
    private static final Color ACCENT_CLEAR  = new Color(0x47, 0x55, 0x69);

    private static final Color BANNER_IDLE_BG    = new Color(0x1E, 0x29, 0x3B);
    private static final Color BANNER_IDLE_FG    = new Color(0xCB, 0xD5, 0xE1);
    private static final Color BANNER_OK_BG      = new Color(0x06, 0x4E, 0x3B);
    private static final Color BANNER_OK_BORDER  = new Color(0x10, 0xB9, 0x81);
    private static final Color BANNER_OK_FG      = new Color(0xA7, 0xF3, 0xD0);
    private static final Color BANNER_ERR_BG     = new Color(0x7F, 0x1D, 0x1D);
    private static final Color BANNER_ERR_BORDER = new Color(0xF8, 0x71, 0x71);
    private static final Color BANNER_ERR_FG     = new Color(0xFE, 0xCA, 0xCA);

    private static final Font UI_FONT_BOLD = new Font("SansSerif", Font.BOLD, 12);
    private static final Font UI_FONT      = new Font("SansSerif", Font.PLAIN, 12);
    private static final Font CODE_FONT    = new Font("Monospaced", Font.PLAIN, 14);

    // ---- Preset Names & Source Programs ----
    private static final String[] PRESET_NAMES = {
            "1. Case Study (Sec 7.4): maxOf, Swap & main_character Loop",
            "2. Prompted Input & Multi-Item spill (Appendix E.2)",
            "3. Numeric Input & Addition (tea_time + to_vibe)",
            "4. Recursion (fact) & Short-Circuit era Loop",
            "5. Invalid Lexical Icks (=, @, unterminated string, 3.)",
            "6. Invalid Syntax & Semantic Recovery Showcase"
    };

    private static final String[] PRESET_CODES = {
            // Preset 1
            "## Case Study (Section 7.4): maxOf, Swap & main_character Loop\n"
                    + "bestie maxOf <: vibe x ~ vibe y :> -> vibe <<\n"
                    + "    clock :: x > y :: <<\n"
                    + "        periodt x nfs\n"
                    + "    >> plot_twist <<\n"
                    + "        periodt y nfs\n"
                    + "    >>\n"
                    + ">>\n\n"
                    + "vibe a <~ 3 nfs\n"
                    + "vibe b <~ 7 nfs\n"
                    + "clock :: a < b :: << a <=> b nfs >>\n"
                    + "vibe total <~ 0 nfs\n"
                    + "main_character :: vibe i <~ 1 ~ i <= 3 ~ i <~ i + 1 :: <<\n"
                    + "    total <~ total + maxOf <: a ~ i * 2 :> nfs\n"
                    + ">>\n"
                    + "spill :: total :: nfs\n",

            // Preset 2
            "## Appendix E.2: Prompted tea_time Input & Multi-Item spill Output\n"
                    + "vibe age <~ to_vibe <: tea_time <: \"Enter your age: \" :> :> nfs\n"
                    + "tea name <~ tea_time <: \"Enter your name: \" :> nfs\n"
                    + "spill :: \"Bestie \" ~ name ~ \" is \" ~ age ~ \" years old!\" :: nfs\n",

            // Preset 3
            "## Numeric Input & Addition (tea_time + to_vibe)\n"
                    + "spill :: \"Enter first number:\" :: nfs\n"
                    + "tea raw1 <~ tea_time <: :> nfs\n"
                    + "spill :: \"Enter second number:\" :: nfs\n"
                    + "tea raw2 <~ tea_time <: :> nfs\n\n"
                    + "vibe num1 <~ to_vibe <: raw1 :> nfs\n"
                    + "vibe num2 <~ to_vibe <: raw2 :> nfs\n"
                    + "vibe sum <~ num1 + num2 nfs\n"
                    + "decimal avg <~ sum / 2.0 nfs\n\n"
                    + "spill :: \"Sum = \" ~ sum ~ \" | Avg = \" ~ avg :: nfs\n",

            // Preset 4
            "## Recursion (fact) & Short-Circuit era Loop\n"
                    + "bestie fact <: vibe n :> -> vibe <<\n"
                    + "    clock :: n <= 1 :: <<\n"
                    + "        periodt 1 nfs\n"
                    + "    >>\n"
                    + "    periodt n * fact <: n - 1 :> nfs\n"
                    + ">>\n\n"
                    + "vibe count <~ 5 nfs\n"
                    + "mood active <~ slay nfs\n"
                    + "era :: count > 0 && active :: <<\n"
                    + "    clock :: count == 2 :: <<\n"
                    + "        count <~ count - 1 nfs\n"
                    + "        keep_sliding nfs\n"
                    + "    >>\n"
                    + "    vibe f <~ fact <: count :> nfs\n"
                    + "    spill :: f :: nfs\n"
                    + "    count <~ count - 1 nfs\n"
                    + "    clock :: count == 0 :: <<\n"
                    + "        active <~ flop nfs\n"
                    + "        im_out nfs\n"
                    + "    >>\n"
                    + ">>\n",

            // Preset 5
            "## Invalid Lexical Icks (=, @, unterminated string, 3.)\n"
                    + "vibe score = 100 nfs\n"
                    + "vibe bonus @ 5 nfs\n"
                    + "decimal ratio <~ 3. nfs\n"
                    + "tea msg <~ \"slay all day\n"
                    + "spill :: score :: nfs\n",

            // Preset 6
            "## Invalid Syntax & Semantic Recovery Showcase\n"
                    + "vibe a <~ 3 nfs\n"
                    + "vibe b <~ 5 nfs\n"
                    + "vibe c <~ 9 nfs\n\n"
                    + "mood chk <~ a < b < c nfs\n"
                    + "vibe age nfs\n"
                    + "age <~ \"Faryal\" nfs\n"
                    + "vibe z <~ a <=> b nfs\n"
                    + "vibe n <~ to_vibe <: \"42\" nfs\n"
                    + "plot_twist <<\n"
                    + "    spill :: a :: nfs\n"
                    + ">>\n"
    };

    private final Path workspaceRoot;
    private Path currentFilePath = null;

    // ---- UI Components ----
    private JComboBox<String> presetCombo;
    private JTextPane codeEditor;
    private JLabel statusBanner;
    private JTabbedPane phaseTabs;

    private JLabel tokenCountBadge;
    private JLabel traceCountBadge;
    private JLabel symbolCountBadge;
    private JLabel tacBadge;
    private JLabel diagBadge;
    private JLabel outputBadge;

    private DefaultTableModel tokenTableModel;
    private DefaultTableModel traceTableModel;
    private DefaultTableModel symbolTableModel;
    private DefaultTableModel quadTableModel;
    private DefaultTableModel diagTableModel;
    private JTextArea readableTacArea;
    private JTextArea outputConsoleArea;
    private JTable diagTable;

    private volatile boolean isHighlighting = false;
    private volatile boolean highlightQueued = false;

    private final AtomicInteger vmRunSequence = new AtomicInteger(0);
    private volatile Thread activeVmThread = null;
    private volatile BlockingQueue<String> activeInputQueue = null;
    private volatile int inputPromptStartOffset = -1;
    private boolean programmaticConsoleWrite = false;

    public MainFrame(Path workspaceRoot) {
        super("SlayLang Compiler IDE — LL(1) Predictive Parser, TAC Generator & Runtime Console");
        this.workspaceRoot = workspaceRoot.toAbsolutePath().normalize();

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1360, 860);
        setMinimumSize(new Dimension(1024, 680));
        setLocationRelativeTo(null);
        getContentPane().setBackground(BG_WINDOW);
        setLayout(new BorderLayout(0, 0));

        add(buildToolbar(), BorderLayout.NORTH);

        JSplitPane verticalSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT);
        verticalSplit.setResizeWeight(0.66);
        verticalSplit.setDividerSize(6);
        verticalSplit.setBackground(BG_WINDOW);
        verticalSplit.setBorder(null);

        JSplitPane mainHorizontalSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        mainHorizontalSplit.setResizeWeight(0.42);
        mainHorizontalSplit.setDividerSize(6);
        mainHorizontalSplit.setBackground(BG_WINDOW);
        mainHorizontalSplit.setBorder(null);

        mainHorizontalSplit.setLeftComponent(buildEditorPanel());
        mainHorizontalSplit.setRightComponent(buildPhaseInspectorPanel());

        verticalSplit.setTopComponent(mainHorizontalSplit);
        verticalSplit.setBottomComponent(buildBottomConsolePanel());

        add(verticalSplit, BorderLayout.CENTER);

        setEditorText(PRESET_CODES[0]);
        runCompilation(3, false);
    }

    private JPanel buildToolbar() {
        JPanel toolbar = new JPanel(new GridLayout(2, 1, 0, 6));
        toolbar.setBackground(BG_PANEL);
        toolbar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER_SUBTLE),
                new EmptyBorder(8, 12, 8, 12)
        ));

        // Row 1: Branding, Preset selector, Primary Compile & Run, Open/Save/Clear
        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        row1.setOpaque(false);

        JLabel title = new JLabel("SlayLang IDE");
        title.setFont(new Font("SansSerif", Font.BOLD, 16));
        title.setForeground(new Color(0xA5, 0xB4, 0xFC));
        row1.add(title);

        JLabel presetLabel = new JLabel("Preset:");
        presetLabel.setFont(UI_FONT_BOLD);
        presetLabel.setForeground(TEXT_MUTED);
        row1.add(presetLabel);

        presetCombo = new JComboBox<>(new DefaultComboBoxModel<>(PRESET_NAMES));
        presetCombo.setFont(UI_FONT);
        presetCombo.setBackground(BG_EDITOR);
        presetCombo.setForeground(TEXT_PRIMARY);
        presetCombo.setPreferredSize(new Dimension(380, 30));
        presetCombo.addActionListener(e -> {
            int idx = presetCombo.getSelectedIndex();
            if (idx >= 0 && idx < PRESET_CODES.length) {
                currentFilePath = null;
                setEditorText(PRESET_CODES[idx]);
                runCompilation(0, false);
            }
        });
        row1.add(presetCombo);

        JButton compileAndRunBtn = createButton("Compile & Run Program", ACCENT_EXEC, Color.WHITE);
        compileAndRunBtn.addActionListener(e -> runCompilation(3, true));
        row1.add(compileAndRunBtn);

        JButton runAllBtn = createButton("Run All Phases", ACCENT_RUN, Color.WHITE);
        runAllBtn.addActionListener(e -> runCompilation(3, false));
        row1.add(runAllBtn);

        JButton openBtn = createButton("Open .slay", ACCENT_PHASE, TEXT_PRIMARY);
        openBtn.addActionListener(e -> openSlayFile());
        row1.add(openBtn);

        JButton saveBtn = createButton("Save .slay", ACCENT_PHASE, TEXT_PRIMARY);
        saveBtn.addActionListener(e -> saveSlayFile());
        row1.add(saveBtn);

        JButton clearBtn = createButton("Clear", ACCENT_CLEAR, TEXT_PRIMARY);
        clearBtn.addActionListener(e -> clearAll());
        row1.add(clearBtn);

        // Row 2: Phase-by-phase Inspection Buttons + Color Legend
        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        row2.setOpaque(false);

        JLabel phaseLbl = new JLabel("Inspect Phase:");
        phaseLbl.setFont(UI_FONT_BOLD);
        phaseLbl.setForeground(TEXT_MUTED);
        row2.add(phaseLbl);

        JButton lexBtn = createButton("1. Lexical Analysis", ACCENT_PHASE, TEXT_PRIMARY);
        lexBtn.addActionListener(e -> runLexicalOnly());
        row2.add(lexBtn);

        JButton parseBtn = createButton("2. LL(1) Syntax Trace", ACCENT_PHASE, TEXT_PRIMARY);
        parseBtn.addActionListener(e -> runCompilation(1, false));
        row2.add(parseBtn);

        JButton symBtn = createButton("3. Symbol Table", ACCENT_PHASE, TEXT_PRIMARY);
        symBtn.addActionListener(e -> runCompilation(2, false));
        row2.add(symBtn);

        JButton tacBtn = createButton("4. Intermediate Code (TAC)", ACCENT_PHASE, TEXT_PRIMARY);
        tacBtn.addActionListener(e -> runCompilation(3, false));
        row2.add(tacBtn);

        JLabel legend = new JLabel("  Colors: [Cyan: Type] [Emerald: Delimiter] [Purple: Keyword] [Lime: String] [Orange: Number]");
        legend.setFont(new Font("SansSerif", Font.PLAIN, 11));
        legend.setForeground(TEXT_MUTED);
        row2.add(legend);

        toolbar.add(row1);
        toolbar.add(row2);
        return toolbar;
    }

    private JPanel buildEditorPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 0));
        panel.setBackground(BG_WINDOW);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 4, 4));

        JPanel header = createSectionHeader("Source Code Editor (.slay)", "Live Syntax Highlighting Enabled");
        panel.add(header, BorderLayout.NORTH);

        codeEditor = new JTextPane();
        codeEditor.setFont(CODE_FONT);
        codeEditor.setBackground(BG_EDITOR);
        codeEditor.setForeground(TEXT_PRIMARY);
        codeEditor.setCaretColor(HL_DATATYPE);
        codeEditor.setSelectionColor(new Color(0x37, 0x30, 0xA3));
        codeEditor.setSelectedTextColor(Color.WHITE);
        codeEditor.setMargin(new Insets(8, 10, 8, 10));

        JPanel noWrapWrapper = new JPanel(new BorderLayout());
        noWrapWrapper.setBackground(BG_EDITOR);
        noWrapWrapper.add(codeEditor, BorderLayout.CENTER);

        JScrollPane scroll = new JScrollPane(noWrapWrapper);
        scroll.setBorder(BorderFactory.createLineBorder(BORDER_SUBTLE));
        scroll.getViewport().setBackground(BG_EDITOR);
        scroll.setRowHeaderView(new LineNumberGutter(codeEditor));
        scroll.getVerticalScrollBar().setUnitIncrement(16);

        codeEditor.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { scheduleSyntaxHighlight(); }
            @Override public void removeUpdate(DocumentEvent e) { scheduleSyntaxHighlight(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });

        panel.add(scroll, BorderLayout.CENTER);

        statusBanner = new JLabel("  Ready to compile SlayLang — select a preset or write code.");
        statusBanner.setOpaque(true);
        statusBanner.setFont(new Font("SansSerif", Font.BOLD, 13));
        statusBanner.setPreferredSize(new Dimension(100, 36));
        setBannerState(BANNER_IDLE_BG, BORDER_SUBTLE, BANNER_IDLE_FG, statusBanner.getText());
        panel.add(statusBanner, BorderLayout.SOUTH);

        return panel;
    }

    private JPanel buildPhaseInspectorPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(BG_WINDOW);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 4, 4, 8));

        phaseTabs = new JTabbedPane();
        phaseTabs.setFont(UI_FONT_BOLD);
        phaseTabs.setBackground(BG_PANEL);
        phaseTabs.setForeground(TEXT_PRIMARY);

        // Tab 1: Lexical Analysis
        tokenTableModel = createReadOnlyModel(new String[]{"Line", "Col", "Lexeme", "Token Type", "Category"});
        JTable tokenTable = createStyledTable(tokenTableModel);
        setColWidths(tokenTable, 55, 55, 160, 150, 170);
        tokenCountBadge = createBadgeLabel("0 Tokens");
        phaseTabs.addTab("1. Lexical Analysis", wrapTableTab("Token Stream", tokenCountBadge, tokenTable));

        // Tab 2: Syntax Analysis (LL(1) Trace + PDF Grammar / FIRST-FOLLOW / Table)
        phaseTabs.addTab("2. LL(1) Syntax Trace", buildSyntaxAndGrammarTab());

        // Tab 3: Symbol Table
        symbolTableModel = createReadOnlyModel(new String[]{
                "Identifier", "Type / Signature", "Kind", "Scope", "Level", "Line"
        });
        JTable symbolTable = createStyledTable(symbolTableModel);
        setColWidths(symbolTable, 120, 140, 95, 110, 65, 60);
        symbolCountBadge = createBadgeLabel("0 Symbols");
        phaseTabs.addTab("3. Symbol Table", wrapTableTab("Scoped Symbol Table (Global, Blocks, Loops, Functions)", symbolCountBadge, symbolTable));

        // Tab 4: Intermediate Code (TAC)
        phaseTabs.addTab("4. Intermediate Code (TAC)", buildTacTab());

        panel.add(phaseTabs, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildSyntaxAndGrammarTab() {
        JPanel container = new JPanel(new BorderLayout());
        container.setBackground(BG_PANEL);

        traceCountBadge = createBadgeLabel("0 Steps");
        container.add(createHeaderWithBadge("Predictive LL(1) Derivation Trace & 97-Production Grammar", traceCountBadge), BorderLayout.NORTH);

        JTabbedPane subTabs = new JTabbedPane();
        subTabs.setFont(UI_FONT_BOLD);
        subTabs.setBackground(BG_PANEL);
        subTabs.setForeground(TEXT_PRIMARY);

        traceTableModel = createReadOnlyModel(new String[]{
                "Step", "Action", "Stack Snapshot", "Lookahead", "Production (1-97)"
        });
        JTable traceTable = createStyledTable(traceTableModel);
        setColWidths(traceTable, 55, 150, 210, 115, 290);
        JScrollPane traceScroll = new JScrollPane(traceTable);
        traceScroll.getViewport().setBackground(BG_EDITOR);
        traceScroll.setBorder(BorderFactory.createLineBorder(BORDER_SUBTLE));
        subTabs.addTab("LL(1) Trace", traceScroll);

        DefaultTableModel gramModel = createReadOnlyModel(new String[]{"#", "LHS", "RHS"});
        for (Production p : SlayGrammar.get().productions()) {
            gramModel.addRow(new Object[]{p.number(), p.lhs().symbolText(), p.rhsText()});
        }
        JTable gramTable = createStyledTable(gramModel);
        setColWidths(gramTable, 45, 150, 500);
        JScrollPane gramScroll = new JScrollPane(gramTable);
        gramScroll.getViewport().setBackground(BG_EDITOR);
        gramScroll.setBorder(BorderFactory.createLineBorder(BORDER_SUBTLE));
        subTabs.addTab("97 Productions", gramScroll);

        FirstFollowCalculator ff = LL1TableBuilder.get().firstFollow();
        DefaultTableModel ffModel = createReadOnlyModel(new String[]{"NonTerminal", "Nullable", "FIRST", "FOLLOW"});
        for (NonTerminal nt : NonTerminal.values()) {
            ffModel.addRow(new Object[]{
                    nt.symbolText(),
                    ff.isNullable(nt) ? "yes" : "no",
                    ff.firstOf(nt).stream().map(TokenType::representation).sorted().collect(Collectors.joining(" ")),
                    ff.followOf(nt).stream().map(TokenType::representation).sorted().collect(Collectors.joining(" "))
            });
        }
        JTable ffTable = createStyledTable(ffModel);
        setColWidths(ffTable, 140, 70, 250, 250);
        JScrollPane ffScroll = new JScrollPane(ffTable);
        ffScroll.getViewport().setBackground(BG_EDITOR);
        ffScroll.setBorder(BorderFactory.createLineBorder(BORDER_SUBTLE));
        subTabs.addTab("FIRST & FOLLOW", ffScroll);

        DefaultTableModel mModel = createReadOnlyModel(new String[]{"NonTerminal", "Lookahead", "Production"});
        for (NonTerminal nt : NonTerminal.values()) {
            Map<TokenType, Production> row = LL1TableBuilder.get().table().get(nt);
            for (Map.Entry<TokenType, Production> entry : row.entrySet()) {
                mModel.addRow(new Object[]{nt.symbolText(), entry.getKey().representation(), entry.getValue().toString()});
            }
        }
        JTable mTable = createStyledTable(mModel);
        setColWidths(mTable, 150, 100, 450);
        JScrollPane mScroll = new JScrollPane(mTable);
        mScroll.getViewport().setBackground(BG_EDITOR);
        mScroll.setBorder(BorderFactory.createLineBorder(BORDER_SUBTLE));
        subTabs.addTab("LL(1) Table", mScroll);

        container.add(subTabs, BorderLayout.CENTER);
        return container;
    }

    private JPanel buildTacTab() {
        JPanel container = new JPanel(new BorderLayout());
        container.setBackground(BG_PANEL);

        tacBadge = createBadgeLabel("Not Generated");
        container.add(createHeaderWithBadge("L-Attributed Three-Address Code (TAC)", tacBadge), BorderLayout.NORTH);

        readableTacArea = new JTextArea();
        readableTacArea.setEditable(false);
        readableTacArea.setFont(CODE_FONT);
        readableTacArea.setBackground(BG_EDITOR);
        readableTacArea.setForeground(new Color(0x86, 0xEF, 0xAC));
        readableTacArea.setMargin(new Insets(10, 12, 10, 12));

        JScrollPane readableScroll = new JScrollPane(readableTacArea);
        readableScroll.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE),
                "Readable TAC",
                0, 0, UI_FONT_BOLD, TEXT_MUTED));
        readableScroll.setBackground(BG_PANEL);

        quadTableModel = createReadOnlyModel(new String[]{"#", "Op", "Arg1", "Arg2", "Result"});
        JTable quadTable = createStyledTable(quadTableModel);
        setColWidths(quadTable, 45, 90, 110, 110, 110);

        JScrollPane quadScroll = new JScrollPane(quadTable);
        quadScroll.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE),
                "Quadruples Table",
                0, 0, UI_FONT_BOLD, TEXT_MUTED));
        quadScroll.setBackground(BG_PANEL);
        quadScroll.getViewport().setBackground(BG_EDITOR);

        JSplitPane tacSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, readableScroll, quadScroll);
        tacSplit.setResizeWeight(0.45);
        tacSplit.setDividerSize(5);
        tacSplit.setBorder(null);
        tacSplit.setBackground(BG_WINDOW);

        container.add(tacSplit, BorderLayout.CENTER);
        return container;
    }

    private JPanel buildBottomConsolePanel() {
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setBackground(BG_WINDOW);
        wrapper.setBorder(BorderFactory.createEmptyBorder(4, 8, 8, 8));

        // Left: Diagnostics & Error Recovery Console
        JPanel diagPanel = new JPanel(new BorderLayout());
        diagPanel.setBackground(BG_WINDOW);
        diagBadge = createBadgeLabel("0 Issues");
        diagPanel.add(createHeaderWithBadge("Diagnostics & Error Recovery Console (Click row to jump)", diagBadge),
                BorderLayout.NORTH);

        diagTableModel = createReadOnlyModel(new String[]{
                "Phase", "Location", "Error / Warning Message", "Recovery Action"
        });
        diagTable = createStyledTable(diagTableModel);
        setColWidths(diagTable, 95, 70, 340, 260);
        diagTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = diagTable.getSelectedRow();
                if (row >= 0) {
                    jumpEditorToLocation(diagTableModel.getValueAt(row, 1).toString());
                }
            }
        });

        JScrollPane diagScroll = new JScrollPane(diagTable);
        diagScroll.setBorder(BorderFactory.createLineBorder(BORDER_SUBTLE));
        diagScroll.getViewport().setBackground(BG_EDITOR);
        diagPanel.add(diagScroll, BorderLayout.CENTER);

        // Right: Interactive Console (spill & inline tea_time)
        JPanel outputPanel = new JPanel(new BorderLayout());
        outputPanel.setBackground(BG_WINDOW);
        outputBadge = createBadgeLabel("Ready");
        outputPanel.add(createHeaderWithBadge("Output Console (spill / tea_time runtime)", outputBadge),
                BorderLayout.NORTH);

        outputConsoleArea = new JTextArea();
        outputConsoleArea.setEditable(false);
        outputConsoleArea.setFont(CODE_FONT);
        outputConsoleArea.setBackground(BG_EDITOR);
        outputConsoleArea.setForeground(new Color(0xE2, 0xE8, 0xF0));
        outputConsoleArea.setCaretColor(HL_DATATYPE);
        outputConsoleArea.setSelectionColor(new Color(0x37, 0x30, 0xA3));
        outputConsoleArea.setMargin(new Insets(8, 10, 8, 10));
        installInlineConsoleTerminal();
        consoleSetText("// Click 'Compile & Run Program' to execute SlayLang code and see spill output here.\n");

        JScrollPane outputScroll = new JScrollPane(outputConsoleArea);
        outputScroll.setBorder(BorderFactory.createLineBorder(BORDER_SUBTLE));
        outputScroll.getViewport().setBackground(BG_EDITOR);
        outputPanel.add(outputScroll, BorderLayout.CENTER);

        JSplitPane bottomSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, diagPanel, outputPanel);
        bottomSplit.setResizeWeight(0.58);
        bottomSplit.setDividerSize(6);
        bottomSplit.setBorder(null);
        bottomSplit.setBackground(BG_WINDOW);

        wrapper.add(bottomSplit, BorderLayout.CENTER);
        return wrapper;
    }

    // ---- Live Syntax Highlighting ----

    private void setEditorText(String text) {
        isHighlighting = true;
        codeEditor.setText(text);
        codeEditor.setCaretPosition(0);
        isHighlighting = false;
        applySyntaxHighlighting();
    }

    private void scheduleSyntaxHighlight() {
        if (isHighlighting || highlightQueued) return;
        highlightQueued = true;
        SwingUtilities.invokeLater(() -> {
            highlightQueued = false;
            applySyntaxHighlighting();
        });
    }

    private void applySyntaxHighlighting() {
        if (isHighlighting) return;
        isHighlighting = true;
        try {
            StyledDocument doc = codeEditor.getStyledDocument();
            String text = doc.getText(0, doc.getLength());

            SimpleAttributeSet baseAttr = makeStyle(TEXT_PRIMARY, false, false);
            doc.setCharacterAttributes(0, text.length(), baseAttr, true);

            SimpleAttributeSet dtAttr   = makeStyle(HL_DATATYPE, true, false);
            SimpleAttributeSet kwAttr   = makeStyle(HL_KEYWORD, true, false);
            SimpleAttributeSet litAttr  = makeStyle(HL_LITERAL_KW, true, false);
            SimpleAttributeSet delAttr  = makeStyle(HL_DELIMITER, true, false);
            SimpleAttributeSet opAttr   = makeStyle(HL_OPERATOR, false, false);
            SimpleAttributeSet strAttr  = makeStyle(HL_STRING, false, false);
            SimpleAttributeSet numAttr  = makeStyle(HL_NUMBER, false, false);
            SimpleAttributeSet comAttr  = makeStyle(HL_COMMENT, false, true);

            // Comments '##' to EOL
            int idx = 0;
            while (idx < text.length()) {
                int hash = text.indexOf("##", idx);
                if (hash < 0) break;
                int eol = text.indexOf('\n', hash);
                int end = eol < 0 ? text.length() : eol;
                doc.setCharacterAttributes(hash, end - hash, comAttr, true);
                idx = end;
            }

            // Real Lexer token highlighting
            DiagnosticCollector silent = new DiagnosticCollector();
            List<Token> tokens = new Lexer(text, silent).tokenize();
            for (Token t : tokens) {
                if (t.type() == TokenType.EOF) continue;
                int len = Math.min(t.endOffset() - t.startOffset(), text.length() - t.startOffset());
                if (len <= 0) continue;
                SimpleAttributeSet style = switch (t.type()) {
                    case VIBE, TEA, DECIMAL, MOOD -> dtAttr;
                    case BESTIE, CLOCK, PLOT_TWIST, ERA, MAIN_CHARACTER, PERIODT, IM_OUT, KEEP_SLIDING,
                         SPILL, TEA_TIME, TO_VIBE, TO_DECIMAL -> kwAttr;
                    case SLAY, FLOP, GHOSTED -> litAttr;
                    case BLKO, BLKC, COND, ARGO, ARGC, ASSIGN, SWAP, ARROW, SEP, LBR, RBR, NFS -> delAttr;
                    case LT, GT, LE, GE, EQ, NE, AND, OR, NOT, PLUS, MINUS, STAR, SLASH, PCT -> opAttr;
                    case STR_LIT -> strAttr;
                    case INT_LIT, DEC_LIT -> numAttr;
                    default -> baseAttr;
                };
                doc.setCharacterAttributes(t.startOffset(), len, style, true);
            }
        } catch (BadLocationException ignored) {
        } finally {
            isHighlighting = false;
        }
    }

    private SimpleAttributeSet makeStyle(Color fg, boolean bold, boolean italic) {
        SimpleAttributeSet attrs = new SimpleAttributeSet();
        StyleConstants.setForeground(attrs, fg);
        StyleConstants.setBold(attrs, bold);
        StyleConstants.setItalic(attrs, italic);
        return attrs;
    }

    // ---- Compilation & Execution ----

    private void runLexicalOnly() {
        cancelRunningVm();
        String source = codeEditor.getText();
        DiagnosticCollector diags = new DiagnosticCollector();
        List<Token> tokens = new Lexer(source, diags).tokenize();
        List<Diagnostic> lexDiags = diags.all();

        populateTokens(tokens);
        traceTableModel.setRowCount(0);
        traceCountBadge.setText("Run Syntax to populate");
        symbolTableModel.setRowCount(0);
        symbolCountBadge.setText("Run Syntax to populate");
        quadTableModel.setRowCount(0);
        readableTacArea.setText("// Run All Phases or Compile & Run to generate TAC.");
        tacBadge.setText("Pending");

        populateDiagnostics(lexDiags);

        if (!diags.hasErrors() && lexDiags.isEmpty()) {
            setBannerState(BANNER_OK_BG, BANNER_OK_BORDER, BANNER_OK_FG,
                    "  [SLAY] Lexical Scan Clean! " + tokens.size() + " tokens ready for LL(1) parsing.");
        } else {
            setBannerState(BANNER_ERR_BG, BANNER_ERR_BORDER, BANNER_ERR_FG,
                    "  [FLOP] Lexical Icks Found (" + lexDiags.size() + ") — Check Diagnostics Console!");
        }

        phaseTabs.setSelectedIndex(0);
    }

    private void runCompilation(int targetTabIndex, boolean executeProgram) {
        cancelRunningVm();
        String source = codeEditor.getText();

        CompilerService.CompilationResult result = CompilerService.compile(source);
        populateTokens(result.tokens());
        populateTrace(result.trace());
        populateSymbolTable(result.symbols());
        populateDiagnostics(result.diagnostics());

        if (result.hasErrors()) {
            quadTableModel.setRowCount(0);
            readableTacArea.setForeground(BANNER_ERR_FG);
            readableTacArea.setText(
                    "// [FLOP ERA] Intermediate Code Generation Disabled!\n"
                            + "// Fix all lexical, syntax, and semantic errors in the Diagnostics Console\n"
                            + "// so SlayLang can emit verified Three-Address Code."
            );
            tacBadge.setText("Disabled (Errors)");
            long totalErrs = result.errorCount();
            setBannerState(BANNER_ERR_BG, BANNER_ERR_BORDER, BANNER_ERR_FG,
                    "  [FLOP ERA] Errors Detected (" + totalErrs + ") — Code Generation & Execution Ghosted");

            outputConsoleArea.setForeground(BANNER_ERR_FG);
            consoleSetText("[FLOP ERA — Execution Blocked] Fix the " + totalErrs
                    + " error(s) in the Diagnostics Console before running.\n");
            outputBadge.setText("Blocked");
        } else {
            List<Quadruple> tac = result.tac();
            populateTac(tac, result.formattedTac());
            setBannerState(BANNER_OK_BG, BANNER_OK_BORDER, BANNER_OK_FG,
                    "  [SLAY] Compilation Ate & Left No Crumbs — TAC Generated ("
                            + tac.size() + " quadruples)");

            if (executeProgram) {
                executeProgramInConsole(tac);
            } else {
                outputConsoleArea.setForeground(TEXT_MUTED);
                consoleSetText("// [SLAY] Compilation succeeded (" + tac.size()
                        + " TAC quadruples).\n// Click 'Compile & Run Program' above to execute and view spill output.\n");
                outputBadge.setText("Ready to Run");
            }
        }

        if (targetTabIndex >= 0 && targetTabIndex < phaseTabs.getTabCount()) {
            phaseTabs.setSelectedIndex(targetTabIndex);
        }
    }

    // ---- Inline cmd-style Terminal Console ----

    private void installInlineConsoleTerminal() {
        AbstractDocument doc = (AbstractDocument) outputConsoleArea.getDocument();
        doc.setDocumentFilter(new DocumentFilter() {
            @Override
            public void insertString(FilterBypass fb, int offset, String string, AttributeSet attr)
                    throws BadLocationException {
                if (programmaticConsoleWrite) {
                    super.insertString(fb, offset, string, attr);
                    return;
                }
                if (activeInputQueue == null || inputPromptStartOffset < 0) {
                    return;
                }
                int safeOffset = Math.max(offset, inputPromptStartOffset);
                if (string != null && string.contains("\n")) {
                    String beforeEnter = string.replace("\r", "").split("\n", -1)[0];
                    if (!beforeEnter.isEmpty()) {
                        super.insertString(fb, safeOffset, beforeEnter, attr);
                    }
                    submitInlineConsoleInput();
                    return;
                }
                super.insertString(fb, safeOffset, string, attr);
            }

            @Override
            public void replace(FilterBypass fb, int offset, int length, String text, AttributeSet attrs)
                    throws BadLocationException {
                if (programmaticConsoleWrite) {
                    super.replace(fb, offset, length, text, attrs);
                    return;
                }
                if (activeInputQueue == null || inputPromptStartOffset < 0) {
                    return;
                }
                int safeOffset = Math.max(offset, inputPromptStartOffset);
                int safeLength = Math.max(0, (offset + length) - safeOffset);
                if (text != null && text.contains("\n")) {
                    String beforeEnter = text.replace("\r", "").split("\n", -1)[0];
                    super.replace(fb, safeOffset, safeLength, beforeEnter, attrs);
                    submitInlineConsoleInput();
                    return;
                }
                super.replace(fb, safeOffset, safeLength, text, attrs);
            }

            @Override
            public void remove(FilterBypass fb, int offset, int length) throws BadLocationException {
                if (programmaticConsoleWrite) {
                    super.remove(fb, offset, length);
                    return;
                }
                if (activeInputQueue == null || inputPromptStartOffset < 0) {
                    return;
                }
                if (offset + length <= inputPromptStartOffset) {
                    return;
                }
                int safeOffset = Math.max(offset, inputPromptStartOffset);
                int safeLength = (offset + length) - safeOffset;
                if (safeLength > 0) {
                    super.remove(fb, safeOffset, safeLength);
                }
            }
        });

        outputConsoleArea.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "slaylang-console-submit");
        outputConsoleArea.getActionMap().put("slaylang-console-submit", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                submitInlineConsoleInput();
            }
        });

        outputConsoleArea.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (activeInputQueue == null || inputPromptStartOffset < 0) {
                    return;
                }
                if (e.getKeyCode() == KeyEvent.VK_HOME) {
                    e.consume();
                    outputConsoleArea.setCaretPosition(inputPromptStartOffset);
                } else if (e.getKeyCode() == KeyEvent.VK_LEFT
                        && outputConsoleArea.getCaretPosition() <= inputPromptStartOffset) {
                    e.consume();
                } else if (!e.isActionKey() && !e.isControlDown() && !e.isAltDown() && !e.isMetaDown()
                        && outputConsoleArea.getCaretPosition() < inputPromptStartOffset) {
                    outputConsoleArea.setCaretPosition(outputConsoleArea.getDocument().getLength());
                }
            }
        });
    }

    private void submitInlineConsoleInput() {
        BlockingQueue<String> q = activeInputQueue;
        int start = inputPromptStartOffset;
        if (q == null || start < 0) {
            return;
        }
        try {
            int len = outputConsoleArea.getDocument().getLength();
            String typed = len >= start ? outputConsoleArea.getText(start, len - start) : "";
            typed = typed.replace("\r", "").replace("\n", "");
            inputPromptStartOffset = -1;
            activeInputQueue = null;
            outputConsoleArea.setEditable(false);
            consoleAppend("\n");
            q.offer(typed);
        } catch (BadLocationException ignored) {
        }
    }

    private void consoleSetText(String text) {
        programmaticConsoleWrite = true;
        try {
            outputConsoleArea.setText(text);
        } finally {
            programmaticConsoleWrite = false;
        }
    }

    private void consoleAppend(String text) {
        programmaticConsoleWrite = true;
        try {
            outputConsoleArea.append(text);
            outputConsoleArea.setCaretPosition(outputConsoleArea.getDocument().getLength());
        } finally {
            programmaticConsoleWrite = false;
        }
    }

    private void cancelRunningVm() {
        vmRunSequence.incrementAndGet();
        Thread t = activeVmThread;
        if (t != null && t.isAlive()) {
            t.interrupt();
        }
        activeVmThread = null;
        activeInputQueue = null;
        inputPromptStartOffset = -1;
        outputConsoleArea.setEditable(false);
    }

    private void executeProgramInConsole(List<Quadruple> tac) {
        final int myRunId = vmRunSequence.incrementAndGet();
        outputConsoleArea.setForeground(new Color(0x86, 0xEF, 0xAC));
        consoleSetText(">>> SLAY! Compilation Ate & Left No Crumbs (0 errors, "
                + tac.size() + " TAC instructions). Running...\n----------------------------------------\n");
        outputBadge.setText("Running");

        Thread vmThread = new Thread(() -> {
            try {
                TacInterpreter vm = new TacInterpreter(tac);
                InputProvider inputProvider = () -> {
                    if (vmRunSequence.get() != myRunId || Thread.currentThread().isInterrupted()) {
                        return "";
                    }
                    BlockingQueue<String> q = new ArrayBlockingQueue<>(1);
                    SwingUtilities.invokeLater(() -> {
                        if (vmRunSequence.get() != myRunId) return;
                        activeInputQueue = q;
                        // Show clean prompt marker only if line is currently empty at cursor
                        try {
                            int docLen = outputConsoleArea.getDocument().getLength();
                            Element root = outputConsoleArea.getDocument().getDefaultRootElement();
                            Element lastLine = root.getElement(root.getElementCount() - 1);
                            if (lastLine.getStartOffset() == docLen) {
                                consoleAppend("tea_time > ");
                            }
                        } catch (Exception ignored) {
                        }
                        inputPromptStartOffset = outputConsoleArea.getDocument().getLength();
                        outputConsoleArea.setEditable(true);
                        outputConsoleArea.requestFocusInWindow();
                        outputConsoleArea.setCaretPosition(inputPromptStartOffset);
                        outputBadge.setText("Waiting Input (Enter)");
                    });
                    try {
                        String val = q.take();
                        SwingUtilities.invokeLater(() -> {
                            if (vmRunSequence.get() == myRunId) {
                                outputBadge.setText("Running");
                            }
                        });
                        return val;
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException("Execution cancelled");
                    }
                };

                OutputSink sink = new OutputSink() {
                    @Override
                    public void write(String text) {
                        SwingUtilities.invokeLater(() -> {
                            if (vmRunSequence.get() != myRunId) return;
                            consoleAppend(text);
                        });
                    }

                    @Override
                    public void writeln(String text) {
                        SwingUtilities.invokeLater(() -> {
                            if (vmRunSequence.get() != myRunId) return;
                            consoleAppend(text + "\n");
                        });
                    }
                };

                vm.execute(inputProvider, sink);

                if (Thread.currentThread().isInterrupted() || vmRunSequence.get() != myRunId) {
                    return;
                }
                SwingUtilities.invokeLater(() -> {
                    if (vmRunSequence.get() != myRunId) return;
                    activeInputQueue = null;
                    inputPromptStartOffset = -1;
                    outputConsoleArea.setEditable(false);
                    consoleAppend("----------------------------------------\n[Program exited cleanly — Slay!]\n");
                    outputBadge.setText("Executed OK");
                });
            } catch (Exception ex) {
                if (Thread.currentThread().isInterrupted() || vmRunSequence.get() != myRunId) {
                    return;
                }
                SwingUtilities.invokeLater(() -> {
                    if (vmRunSequence.get() != myRunId) return;
                    activeInputQueue = null;
                    inputPromptStartOffset = -1;
                    outputConsoleArea.setEditable(false);
                    outputConsoleArea.setForeground(BANNER_ERR_FG);
                    consoleAppend("\n[FLOP — Runtime Error] " + ex.getMessage() + "\n");
                    outputBadge.setText("Runtime Error");
                });
            }
        }, "SlayLang-Console-VM");
        vmThread.setDaemon(true);
        activeVmThread = vmThread;
        vmThread.start();
    }

    // ---- Table Populators ----

    private void populateTokens(List<Token> tokens) {
        tokenTableModel.setRowCount(0);
        for (Token t : tokens) {
            tokenTableModel.addRow(new Object[]{
                    t.line(), t.column(), t.lexeme(), t.type().name(), t.type().category()
            });
        }
        tokenCountBadge.setText(tokens.size() + " Tokens");
    }

    private void populateTrace(List<ParseTraceStep> entries) {
        traceTableModel.setRowCount(0);
        for (ParseTraceStep e : entries) {
            traceTableModel.addRow(new Object[]{
                    e.stepNumber(),
                    e.action(),
                    e.stackContents(),
                    e.lookahead(),
                    e.productionNumber() > 0 ? "#" + e.productionNumber() + ": " + e.nonTerminal() : e.action()
            });
        }
        traceCountBadge.setText(entries.size() + " Steps");
    }

    private void populateSymbolTable(List<SymbolEntry> entries) {
        symbolTableModel.setRowCount(0);
        for (SymbolEntry s : entries) {
            symbolTableModel.addRow(new Object[]{
                    s.name(), s.signatureText(), s.kind().label(), s.scopeName(), s.scopeLevel(), s.declLine()
            });
        }
        symbolCountBadge.setText(entries.size() + " Symbols");
    }

    private void populateTac(List<Quadruple> instructions, String formattedListing) {
        quadTableModel.setRowCount(0);
        int idx = 1;
        for (Quadruple ins : instructions) {
            quadTableModel.addRow(new Object[]{
                    idx++,
                    ins.op().name(),
                    ins.arg1() == null ? "" : ins.arg1(),
                    ins.arg2() == null ? "" : ins.arg2(),
                    ins.result() == null ? "" : ins.result()
            });
        }
        readableTacArea.setForeground(new Color(0x86, 0xEF, 0xAC));
        readableTacArea.setText(formattedListing.isEmpty() ? "// Empty program — no TAC emitted." : formattedListing);
        readableTacArea.setCaretPosition(0);
        tacBadge.setText(instructions.size() + " Quadruples");
    }

    private void populateDiagnostics(List<Diagnostic> diagnostics) {
        diagTableModel.setRowCount(0);
        for (Diagnostic d : diagnostics) {
            String phaseLabel = switch (d.kind()) {
                case LEXICAL -> d.isWarning() ? "Lexical (Warn)" : "Lexical";
                case SYNTAX -> "Syntactic";
                case SEMANTIC -> "Semantic";
                case RUNTIME -> "Runtime";
            };
            String recovery = d.recoveryAction().isEmpty()
                    ? (d.isWarning() ? "Recovered cleanly" : "Propagated ERR / halted codegen")
                    : d.recoveryAction();
            diagTableModel.addRow(new Object[]{
                    phaseLabel,
                    d.line() + ":" + d.column(),
                    d.message(),
                    recovery
            });
        }
        int total = diagnostics.size();
        diagBadge.setText(total == 0 ? "0 Issues — Clean Vibe" : total + (total == 1 ? " Issue" : " Issues"));
    }

    // ---- File & Utility Actions ----

    private void openSlayFile() {
        JFileChooser fc = new JFileChooser(workspaceRoot.toFile());
        fc.setFileFilter(new FileNameExtensionFilter("SlayLang Source (*.slay)", "slay"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                currentFilePath = fc.getSelectedFile().toPath().toAbsolutePath().normalize();
                String content = Files.readString(currentFilePath, StandardCharsets.UTF_8);
                setEditorText(content);
                runCompilation(0, false);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this, "Could not open file: " + ex.getMessage(), "Open Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void saveSlayFile() {
        Path dest = currentFilePath;
        if (dest == null) {
            JFileChooser fc = new JFileChooser(workspaceRoot.toFile());
            fc.setFileFilter(new FileNameExtensionFilter("SlayLang Source (*.slay)", "slay"));
            if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
                return;
            }
            dest = fc.getSelectedFile().toPath();
            if (!dest.getFileName().toString().endsWith(".slay")) {
                dest = dest.resolveSibling(dest.getFileName() + ".slay");
            }
        }
        try {
            Files.writeString(dest, codeEditor.getText(), StandardCharsets.UTF_8);
            currentFilePath = dest.toAbsolutePath().normalize();
            setBannerState(BANNER_OK_BG, BANNER_OK_BORDER, BANNER_OK_FG,
                    "  [SLAY] Saved file: " + currentFilePath.getFileName());
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Save failed: " + ex.getMessage(), "Save Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void clearAll() {
        cancelRunningVm();
        currentFilePath = null;
        setEditorText("");
        tokenTableModel.setRowCount(0);
        traceTableModel.setRowCount(0);
        symbolTableModel.setRowCount(0);
        quadTableModel.setRowCount(0);
        diagTableModel.setRowCount(0);
        readableTacArea.setText("");
        outputConsoleArea.setForeground(TEXT_MUTED);
        consoleSetText("// Console cleared.\n");
        tokenCountBadge.setText("0 Tokens");
        traceCountBadge.setText("0 Steps");
        symbolCountBadge.setText("0 Symbols");
        tacBadge.setText("Not Generated");
        diagBadge.setText("0 Issues");
        outputBadge.setText("Ready");
        setBannerState(BANNER_IDLE_BG, BORDER_SUBTLE, BANNER_IDLE_FG,
                "  Editor cleared — paste SlayLang code or pick a preset above.");
    }

    private void jumpEditorToLocation(String loc) {
        try {
            String[] parts = loc.split(":");
            int targetLine = Math.max(1, Integer.parseInt(parts[0].trim()));
            Element root = codeEditor.getDocument().getDefaultRootElement();
            int idx = Math.min(targetLine - 1, root.getElementCount() - 1);
            int offset = root.getElement(idx).getStartOffset();
            codeEditor.requestFocusInWindow();
            codeEditor.setCaretPosition(offset);
        } catch (NumberFormatException ignored) {
        }
    }

    // ---- UI Factory Helpers ----

    private JButton createButton(String text, Color bg, Color fg) {
        JButton btn = new JButton(text);
        btn.setFont(UI_FONT_BOLD);
        btn.setBackground(bg);
        btn.setForeground(fg);
        btn.setFocusPainted(false);
        btn.setOpaque(true);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER_SUBTLE),
                new EmptyBorder(6, 12, 6, 12)
        ));
        return btn;
    }

    private JPanel createSectionHeader(String title, String subtitle) {
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(BG_PANEL);
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 1, 0, 1, BORDER_SUBTLE),
                new EmptyBorder(7, 10, 7, 10)
        ));
        JLabel left = new JLabel(title);
        left.setFont(UI_FONT_BOLD);
        left.setForeground(TEXT_PRIMARY);
        JLabel right = new JLabel(subtitle);
        right.setFont(UI_FONT);
        right.setForeground(HL_DELIMITER);
        p.add(left, BorderLayout.WEST);
        p.add(right, BorderLayout.EAST);
        return p;
    }

    private JPanel createHeaderWithBadge(String title, JLabel badge) {
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(BG_PANEL);
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 1, 0, 1, BORDER_SUBTLE),
                new EmptyBorder(6, 10, 6, 10)
        ));
        JLabel left = new JLabel(title);
        left.setFont(UI_FONT_BOLD);
        left.setForeground(TEXT_PRIMARY);
        p.add(left, BorderLayout.WEST);
        p.add(badge, BorderLayout.EAST);
        return p;
    }

    private JLabel createBadgeLabel(String text) {
        JLabel badge = new JLabel(text);
        badge.setFont(UI_FONT_BOLD);
        badge.setForeground(new Color(0x93, 0xC5, 0xFD));
        badge.setBackground(new Color(0x1E, 0x3A, 0x8A));
        badge.setOpaque(true);
        badge.setBorder(new EmptyBorder(2, 8, 2, 8));
        return badge;
    }

    private JPanel wrapTableTab(String headerTitle, JLabel badge, JTable table) {
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(BG_PANEL);
        p.add(createHeaderWithBadge(headerTitle, badge), BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(BORDER_SUBTLE));
        scroll.getViewport().setBackground(BG_EDITOR);
        p.add(scroll, BorderLayout.CENTER);
        return p;
    }

    private DefaultTableModel createReadOnlyModel(String[] cols) {
        return new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    private JTable createStyledTable(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setFont(new Font("Monospaced", Font.PLAIN, 12));
        table.setRowHeight(24);
        table.setBackground(BG_EDITOR);
        table.setForeground(TEXT_PRIMARY);
        table.setGridColor(BORDER_SUBTLE);
        table.setSelectionBackground(new Color(0x31, 0x2E, 0x81));
        table.setSelectionForeground(Color.WHITE);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);

        JTableHeader hdr = table.getTableHeader();
        hdr.setFont(UI_FONT_BOLD);
        hdr.setBackground(BG_PANEL);
        hdr.setForeground(TEXT_PRIMARY);
        hdr.setReorderingAllowed(false);

        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tbl, Object val, boolean isSel,
                                                           boolean hasFocus, int row, int col) {
                Component c = super.getTableCellRendererComponent(tbl, val, isSel, hasFocus, row, col);
                if (!isSel) {
                    c.setBackground(row % 2 == 0 ? BG_EDITOR : BG_ROW_ALT);
                    String str = val == null ? "" : val.toString();
                    if ("Lexical".equals(str) || "Syntactic".equals(str) || "Semantic".equals(str) || "Runtime".equals(str)) {
                        c.setForeground(BANNER_ERR_FG);
                    } else if ("Lexical (Warn)".equals(str)) {
                        c.setForeground(HL_LITERAL_KW);
                    } else {
                        c.setForeground(TEXT_PRIMARY);
                    }
                }
                return c;
            }
        });
        return table;
    }

    private void setColWidths(JTable table, int... widths) {
        for (int i = 0; i < widths.length && i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
    }

    private void setBannerState(Color bg, Color border, Color fg, String text) {
        statusBanner.setBackground(bg);
        statusBanner.setForeground(fg);
        statusBanner.setBorder(BorderFactory.createMatteBorder(1, 1, 1, 1, border));
        statusBanner.setText(text);
    }

    private static final class LineNumberGutter extends JPanel implements DocumentListener {
        private final JTextPane editor;

        LineNumberGutter(JTextPane editor) {
            this.editor = editor;
            setBackground(BG_GUTTER);
            setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, BORDER_SUBTLE));
            editor.getDocument().addDocumentListener(this);
        }

        @Override
        public Dimension getPreferredSize() {
            int lines = Math.max(1, editor.getDocument().getDefaultRootElement().getElementCount());
            int digits = Math.max(3, Integer.toString(lines).length());
            return new Dimension(digits * 9 + 16, Integer.MAX_VALUE);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            g.setFont(CODE_FONT);
            FontMetrics fm = g.getFontMetrics();
            g.setColor(TEXT_MUTED);
            Element root = editor.getDocument().getDefaultRootElement();
            int lines = root.getElementCount();
            Rectangle clip = g.getClipBounds();
            for (int i = 0; i < lines; i++) {
                try {
                    Rectangle r = editor.modelToView2D(root.getElement(i).getStartOffset()).getBounds();
                    if (clip != null && (r.y + r.height < clip.y || r.y > clip.y + clip.height)) {
                        continue;
                    }
                    String num = Integer.toString(i + 1);
                    int x = getPreferredSize().width - fm.stringWidth(num) - 8;
                    g.drawString(num, x, r.y + fm.getAscent());
                } catch (Exception ignored) {
                }
            }
        }

        @Override public void insertUpdate(DocumentEvent e) { SwingUtilities.invokeLater(this::repaint); }
        @Override public void removeUpdate(DocumentEvent e) { SwingUtilities.invokeLater(this::repaint); }
        @Override public void changedUpdate(DocumentEvent e) { }
    }
}
