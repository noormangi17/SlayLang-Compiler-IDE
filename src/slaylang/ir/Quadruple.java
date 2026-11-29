package slaylang.ir;

/**
 * Single Three-Address Code quadruple (Report Section 5.1).
 */
public record Quadruple(
        TacOp op,
        String arg1,
        String arg2,
        String result,
        int sourceLine
) {
    public String format() {
        return switch (op) {
            case ASSIGN -> result + " = " + arg1;
            case ADD -> result + " = " + arg1 + " + " + arg2;
            case SUB -> result + " = " + arg1 + " - " + arg2;
            case MUL -> result + " = " + arg1 + " * " + arg2;
            case DIV -> result + " = " + arg1 + " / " + arg2;
            case MOD -> result + " = " + arg1 + " % " + arg2;
            case NEG -> result + " = -" + arg1;
            case NOT -> result + " = !" + arg1;
            case LT -> result + " = " + arg1 + " < " + arg2;
            case GT -> result + " = " + arg1 + " > " + arg2;
            case LE -> result + " = " + arg1 + " <= " + arg2;
            case GE -> result + " = " + arg1 + " >= " + arg2;
            case EQ -> result + " = " + arg1 + " == " + arg2;
            case NE -> result + " = " + arg1 + " != " + arg2;
            case I2F -> result + " = i2f " + arg1;
            case S2I -> result + " = s2i " + arg1;
            case S2F -> result + " = s2f " + arg1;
            case LABEL -> arg1 + ":";
            case GOTO -> "goto " + result;
            case IF_TRUE -> "if " + arg1 + " goto " + result;
            case IF_FALSE -> "ifFalse " + arg1 + " goto " + result;
            case PARAM -> "param " + arg1;
            case CALL -> (result == null || result.isEmpty())
                    ? "call " + arg1 + ", " + arg2
                    : result + " = call " + arg1 + ", " + arg2;
            case FUNC -> "func " + arg1 + ", " + arg2;
            case RECV -> "recv " + arg1;
            case RETURN -> (arg1 == null || arg1.isEmpty()) ? "return" : "return " + arg1;
            case ENDFUNC -> "endfunc";
            case MAIN_LABEL -> "main:";
            case PRINT -> "print " + arg1;
            case WRITE -> "write " + arg1;
            case NEWLINE -> "newline";
            case INPUT -> result + " = input";
        };
    }

    @Override
    public String toString() {
        return format();
    }
}
