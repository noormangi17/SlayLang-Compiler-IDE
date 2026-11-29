package slaylang.interp;

import slaylang.ir.Quadruple;
import slaylang.ir.TacOp;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Direct interpreter for SlayLang Three-Address Code ({@link Quadruple}) programs.
 * Supports recursive functions, short-circuit jumps, prompted console I/O, and runtime checks.
 */
public final class TacInterpreter {
    /** Distinct sentinel representing SlayLang's {@code ghosted} literal for {@code tea}. */
    public static final Object GHOSTED_VALUE = new Object() {
        @Override
        public String toString() {
            return "ghosted";
        }
    };

    public static final class SlayRuntimeException extends RuntimeException {
        private final int sourceLine;

        public SlayRuntimeException(int sourceLine, String message) {
            super("Line " + sourceLine + ": runtime error: " + message);
            this.sourceLine = sourceLine;
        }

        public int sourceLine() {
            return sourceLine;
        }
    }

    private static final class Frame {
        final String functionName;
        final int returnPc;
        final String returnTarget;
        final Map<String, Object> locals = new LinkedHashMap<>();

        Frame(String functionName, int returnPc, String returnTarget) {
            this.functionName = functionName;
            this.returnPc = returnPc;
            this.returnTarget = returnTarget;
        }
    }

    private final List<Quadruple> code;
    private final Map<String, Integer> labelPc = new HashMap<>();
    private final Map<String, Integer> funcPc = new HashMap<>();
    private int mainPc = 0;

    public TacInterpreter(List<Quadruple> code) {
        this.code = code == null ? List.of() : List.copyOf(code);
        indexTargets();
    }

    private void indexTargets() {
        boolean sawFunc = false;
        for (int i = 0; i < code.size(); i++) {
            Quadruple q = code.get(i);
            switch (q.op()) {
                case LABEL -> labelPc.put(q.arg1(), i);
                case FUNC -> {
                    sawFunc = true;
                    funcPc.put(q.arg1(), i);
                }
                case MAIN_LABEL -> mainPc = i + 1;
                default -> {
                }
            }
        }
        if (!sawFunc) {
            mainPc = 0;
        }
    }

    public void execute(InputProvider input, OutputSink output) {
        if (code.isEmpty()) {
            return;
        }
        Map<String, Object> globals = new LinkedHashMap<>();
        Deque<Frame> callStack = new ArrayDeque<>();
        callStack.push(new Frame("<main>", -1, null));

        Deque<Object> pendingParams = new ArrayDeque<>();
        Deque<Object> recvQueue = new ArrayDeque<>();
        int pc = mainPc;
        int steps = 0;
        final int maxSteps = 2_000_000;

        while (pc >= 0 && pc < code.size()) {
            if (++steps > maxSteps) {
                throw new SlayRuntimeException(code.get(pc).sourceLine(), "Execution step limit exceeded (possible infinite loop)");
            }
            Quadruple q = code.get(pc);
            Frame frame = callStack.peek();

            switch (q.op()) {
                case MAIN_LABEL, LABEL, ENDFUNC -> {
                    if (q.op() == TacOp.ENDFUNC) {
                        if (callStack.size() <= 1) {
                            return;
                        }
                        Frame finished = callStack.pop();
                        pc = finished.returnPc;
                        continue;
                    }
                    pc++;
                }
                case FUNC -> pc++;
                case RECV -> {
                    Object val = recvQueue.isEmpty() ? 0 : recvQueue.pollFirst();
                    frame.locals.put(q.arg1(), val);
                    pc++;
                }
                case ASSIGN -> {
                    assign(callStack, globals, q.result(), eval(q.arg1(), frame, globals, q.sourceLine()));
                    pc++;
                }
                case ADD -> {
                    Object a = eval(q.arg1(), frame, globals, q.sourceLine());
                    Object b = eval(q.arg2(), frame, globals, q.sourceLine());
                    if (a instanceof String || b instanceof String || a == GHOSTED_VALUE || b == GHOSTED_VALUE) {
                        assign(callStack, globals, q.result(), formatValue(a) + formatValue(b));
                    } else if (a instanceof Double || b instanceof Double) {
                        assign(callStack, globals, q.result(), asDouble(a, q.sourceLine()) + asDouble(b, q.sourceLine()));
                    } else {
                        assign(callStack, globals, q.result(), asInt(a, q.sourceLine()) + asInt(b, q.sourceLine()));
                    }
                    pc++;
                }
                case SUB -> {
                    Object a = eval(q.arg1(), frame, globals, q.sourceLine());
                    Object b = eval(q.arg2(), frame, globals, q.sourceLine());
                    if (a instanceof Double || b instanceof Double) {
                        assign(callStack, globals, q.result(), asDouble(a, q.sourceLine()) - asDouble(b, q.sourceLine()));
                    } else {
                        assign(callStack, globals, q.result(), asInt(a, q.sourceLine()) - asInt(b, q.sourceLine()));
                    }
                    pc++;
                }
                case MUL -> {
                    Object a = eval(q.arg1(), frame, globals, q.sourceLine());
                    Object b = eval(q.arg2(), frame, globals, q.sourceLine());
                    if (a instanceof Double || b instanceof Double) {
                        assign(callStack, globals, q.result(), asDouble(a, q.sourceLine()) * asDouble(b, q.sourceLine()));
                    } else {
                        assign(callStack, globals, q.result(), asInt(a, q.sourceLine()) * asInt(b, q.sourceLine()));
                    }
                    pc++;
                }
                case DIV -> {
                    Object a = eval(q.arg1(), frame, globals, q.sourceLine());
                    Object b = eval(q.arg2(), frame, globals, q.sourceLine());
                    if (a instanceof Double || b instanceof Double) {
                        double denom = asDouble(b, q.sourceLine());
                        if (denom == 0.0) {
                            throw new SlayRuntimeException(q.sourceLine(), "Division by zero");
                        }
                        assign(callStack, globals, q.result(), asDouble(a, q.sourceLine()) / denom);
                    } else {
                        int denom = asInt(b, q.sourceLine());
                        if (denom == 0) {
                            throw new SlayRuntimeException(q.sourceLine(), "Division by zero");
                        }
                        assign(callStack, globals, q.result(), asInt(a, q.sourceLine()) / denom);
                    }
                    pc++;
                }
                case MOD -> {
                    int a = asInt(eval(q.arg1(), frame, globals, q.sourceLine()), q.sourceLine());
                    int b = asInt(eval(q.arg2(), frame, globals, q.sourceLine()), q.sourceLine());
                    if (b == 0) {
                        throw new SlayRuntimeException(q.sourceLine(), "Modulo by zero");
                    }
                    assign(callStack, globals, q.result(), a % b);
                    pc++;
                }
                case NEG -> {
                    Object v = eval(q.arg1(), frame, globals, q.sourceLine());
                    if (v instanceof Double d) {
                        assign(callStack, globals, q.result(), -d);
                    } else {
                        assign(callStack, globals, q.result(), -asInt(v, q.sourceLine()));
                    }
                    pc++;
                }
                case NOT -> {
                    Object v = eval(q.arg1(), frame, globals, q.sourceLine());
                    assign(callStack, globals, q.result(), !asBool(v, q.sourceLine()));
                    pc++;
                }
                case LT, GT, LE, GE -> {
                    double l = asDouble(eval(q.arg1(), frame, globals, q.sourceLine()), q.sourceLine());
                    double r = asDouble(eval(q.arg2(), frame, globals, q.sourceLine()), q.sourceLine());
                    boolean res = switch (q.op()) {
                        case LT -> l < r;
                        case GT -> l > r;
                        case LE -> l <= r;
                        default -> l >= r;
                    };
                    assign(callStack, globals, q.result(), res);
                    pc++;
                }
                case EQ, NE -> {
                    Object l = eval(q.arg1(), frame, globals, q.sourceLine());
                    Object r = eval(q.arg2(), frame, globals, q.sourceLine());
                    boolean eq = valuesEqual(l, r);
                    assign(callStack, globals, q.result(), q.op() == TacOp.EQ ? eq : !eq);
                    pc++;
                }
                case I2F -> {
                    int v = asInt(eval(q.arg1(), frame, globals, q.sourceLine()), q.sourceLine());
                    assign(callStack, globals, q.result(), (double) v);
                    pc++;
                }
                case S2I -> {
                    String s = formatValue(eval(q.arg1(), frame, globals, q.sourceLine())).trim();
                    try {
                        assign(callStack, globals, q.result(), Integer.parseInt(s));
                    } catch (NumberFormatException ex) {
                        throw new SlayRuntimeException(q.sourceLine(), "to_vibe could not parse integer from \"" + s + "\"");
                    }
                    pc++;
                }
                case S2F -> {
                    String s = formatValue(eval(q.arg1(), frame, globals, q.sourceLine())).trim();
                    try {
                        assign(callStack, globals, q.result(), Double.parseDouble(s));
                    } catch (NumberFormatException ex) {
                        throw new SlayRuntimeException(q.sourceLine(), "to_decimal could not parse decimal from \"" + s + "\"");
                    }
                    pc++;
                }
                case GOTO -> pc = jumpTarget(q.result(), q.sourceLine());
                case IF_TRUE -> {
                    boolean cond = asBool(eval(q.arg1(), frame, globals, q.sourceLine()), q.sourceLine());
                    pc = cond ? jumpTarget(q.result(), q.sourceLine()) : pc + 1;
                }
                case IF_FALSE -> {
                    boolean cond = asBool(eval(q.arg1(), frame, globals, q.sourceLine()), q.sourceLine());
                    pc = !cond ? jumpTarget(q.result(), q.sourceLine()) : pc + 1;
                }
                case PARAM -> {
                    pendingParams.addLast(eval(q.arg1(), frame, globals, q.sourceLine()));
                    pc++;
                }
                case CALL -> {
                    int argc = Integer.parseInt(q.arg2());
                    List<Object> args = new ArrayList<>(argc);
                    for (int i = 0; i < argc; i++) {
                        args.add(pendingParams.isEmpty() ? 0 : pendingParams.removeFirst());
                    }
                    // Extract args in FIFO order
                    Integer targetPc = funcPc.get(q.arg1());
                    if (targetPc == null) {
                        throw new SlayRuntimeException(q.sourceLine(), "Undefined function '" + q.arg1() + "'");
                    }
                    recvQueue.clear();
                    for (Object arg : args) {
                        recvQueue.addLast(arg);
                    }
                    callStack.push(new Frame(q.arg1(), pc + 1, q.result()));
                    pc = targetPc + 1;
                }
                case RETURN -> {
                    Object retVal = (q.arg1() == null || q.arg1().isEmpty())
                            ? null
                            : eval(q.arg1(), frame, globals, q.sourceLine());
                    Frame finished = callStack.pop();
                    if (callStack.isEmpty()) {
                        return;
                    }
                    if (finished.returnTarget != null && !finished.returnTarget.isEmpty()) {
                        assign(callStack, globals, finished.returnTarget, retVal);
                    }
                    pc = finished.returnPc;
                }
                case PRINT -> {
                    Object v = eval(q.arg1(), frame, globals, q.sourceLine());
                    output.writeln(formatValue(v));
                    pc++;
                }
                case WRITE -> {
                    Object v = eval(q.arg1(), frame, globals, q.sourceLine());
                    output.write(formatValue(v));
                    pc++;
                }
                case NEWLINE -> {
                    output.newline();
                    pc++;
                }
                case INPUT -> {
                    String line = input != null ? input.readLine() : "";
                    if (line == null) {
                        line = "";
                    }
                    assign(callStack, globals, q.result(), line);
                    pc++;
                }
            }
        }
    }

    private int jumpTarget(String label, int line) {
        Integer target = labelPc.get(label);
        if (target == null) {
            throw new SlayRuntimeException(line, "Missing jump label '" + label + "'");
        }
        return target;
    }

    private static void assign(Deque<Frame> callStack, Map<String, Object> globals, String target, Object value) {
        if (callStack.size() == 1) {
            globals.put(target, value);
        } else {
            Frame top = callStack.peek();
            if (globals.containsKey(target) && !top.locals.containsKey(target) && !isTempName(target)) {
                globals.put(target, value);
            } else {
                top.locals.put(target, value);
            }
        }
    }

    private static boolean isTempName(String s) {
        if (s.length() < 2 || s.charAt(0) != 't') {
            return false;
        }
        for (int i = 1; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private Object eval(String operand, Frame frame, Map<String, Object> globals, int line) {
        if (operand == null || operand.isEmpty()) {
            return 0;
        }
        if ("slay".equals(operand)) {
            return Boolean.TRUE;
        }
        if ("flop".equals(operand)) {
            return Boolean.FALSE;
        }
        if ("ghosted".equals(operand)) {
            return GHOSTED_VALUE;
        }
        if (operand.length() >= 2 && operand.startsWith("\"") && operand.endsWith("\"")) {
            return unescapeString(operand.substring(1, operand.length() - 1));
        }
        if (operand.startsWith("\"")) {
            return unescapeString(operand.substring(1));
        }
        if (Character.isDigit(operand.charAt(0))) {
            if (operand.contains(".")) {
                return Double.parseDouble(operand);
            }
            return Integer.parseInt(operand);
        }
        if (frame.locals.containsKey(operand)) {
            return frame.locals.get(operand);
        }
        if (globals.containsKey(operand)) {
            return globals.get(operand);
        }
        // Uninitialized declared variable fallback
        return 0;
    }

    private static String unescapeString(String raw) {
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' && i + 1 < raw.length()) {
                char next = raw.charAt(++i);
                switch (next) {
                    case 'n' -> sb.append('\n');
                    case 't' -> sb.append('\t');
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    default -> sb.append(next);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static boolean valuesEqual(Object l, Object r) {
        if (l instanceof Number && r instanceof Number) {
            return Double.compare(((Number) l).doubleValue(), ((Number) r).doubleValue()) == 0;
        }
        return l == null ? r == null : l.equals(r);
    }

    private static int asInt(Object v, int line) {
        if (v instanceof Integer i) {
            return i;
        }
        if (v instanceof Number n) {
            return n.intValue();
        }
        throw new SlayRuntimeException(line, "Expected integer value, got " + formatValue(v));
    }

    private static double asDouble(Object v, int line) {
        if (v instanceof Number n) {
            return n.doubleValue();
        }
        throw new SlayRuntimeException(line, "Expected numeric value, got " + formatValue(v));
    }

    private static boolean asBool(Object v, int line) {
        if (v instanceof Boolean b) {
            return b;
        }
        throw new SlayRuntimeException(line, "Expected mood (boolean) value, got " + formatValue(v));
    }

    public static String formatValue(Object v) {
        if (v == null) {
            return "ghosted";
        }
        if (v instanceof Boolean b) {
            return b ? "slay" : "flop";
        }
        if (v instanceof Double d) {
            if (d == Math.rint(d) && !Double.isInfinite(d)) {
                return String.format("%.1f", d);
            }
            return Double.toString(d);
        }
        return v.toString();
    }

    public List<Quadruple> code() {
        return Collections.unmodifiableList(code);
    }
}
