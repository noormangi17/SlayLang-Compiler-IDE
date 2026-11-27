/**
 * Data model for Three-Address Code (TAC) quadruples and readable TAC strings.
 * Supports all SlayLang L-attributed TAC operations including s2i, s2f, i2f,
 * short-circuit jumps, function headers/calls, I/O, and loop labels.
 */
public class TACInstruction {
    private final int index;
    private final String op;
    private final String arg1;
    private final String arg2;
    private final String result;

    public TACInstruction(int index, String op, String arg1, String arg2, String result) {
        this.index = index;
        this.op = op == null ? "" : op;
        this.arg1 = arg1 == null ? "" : arg1;
        this.arg2 = arg2 == null ? "" : arg2;
        this.result = result == null ? "" : result;
    }

    public TACInstruction withIndex(int newIndex) {
        return new TACInstruction(newIndex, op, arg1, arg2, result);
    }

    public int getIndex() { return index; }
    public String getOp() { return op; }
    public String getArg1() { return arg1; }
    public String getArg2() { return arg2; }
    public String getResult() { return result; }

    public String getDisplayArg1() { return arg1.isEmpty() ? "—" : arg1; }
    public String getDisplayArg2() { return arg2.isEmpty() ? "—" : arg2; }
    public String getDisplayResult() { return result.isEmpty() ? "—" : result; }

    /**
     * Formats this quadruple as human-readable Three-Address Code.
     */
    public String toReadableString() {
        switch (op) {
            case "label":
                return result + ":";
            case "func":
                return "func " + arg1 + ", " + arg2;
            case "recv":
                return "    recv " + result;
            case "endfunc":
                return "endfunc";
            case "goto":
                return "    goto " + result;
            case "ifgoto":
                return "    if " + arg1 + " goto " + result;
            case "ifFalse":
                return "    ifFalse " + arg1 + " goto " + result;
            case "param":
                return "    param " + arg1;
            case "call":
                if (result.isEmpty()) {
                    return "    call " + arg1 + ", " + arg2;
                }
                return "    " + result + " = call " + arg1 + ", " + arg2;
            case "return":
                return arg1.isEmpty() ? "    return" : "    return " + arg1;
            case "print":
                return "    print " + arg1;
            case "input":
                return "    " + result + " = input";
            case "=":
                return "    " + result + " = " + arg1;
            case "neg":
            case "not":
            case "s2i":
            case "s2f":
            case "i2f":
                return "    " + result + " = " + op + " " + arg1;
            default:
                return "    " + result + " = " + arg1 + " " + op + " " + arg2;
        }
    }

    @Override
    public String toString() {
        return toReadableString();
    }
}
