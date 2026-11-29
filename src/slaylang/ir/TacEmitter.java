package slaylang.ir;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Manages temporary names (t1, t2, ...), labels (L1, L2, ...), per-function TAC buffers,
 * and final assembled TAC listing (Report Sections 5.2, 5.3, 7.4).
 */
public final class TacEmitter {
    private int tempCounter = 0;
    private int labelCounter = 0;

    private final List<List<Quadruple>> functionBlocks = new ArrayList<>();
    private final List<Quadruple> mainCode = new ArrayList<>();
    private List<Quadruple> activeBuffer = mainCode;

    public String newTemp() {
        tempCounter++;
        return "t" + tempCounter;
    }

    public String newLabel() {
        labelCounter++;
        return "L" + labelCounter;
    }

    public void beginFunctionBlock() {
        activeBuffer = new ArrayList<>();
    }

    public void endFunctionBlock(String funcName, int paramCount, List<String> paramNames, int headerLine, int endLine) {
        List<Quadruple> header = new ArrayList<>();
        header.add(new Quadruple(TacOp.FUNC, funcName, Integer.toString(paramCount), null, headerLine));
        for (String paramName : paramNames) {
            header.add(new Quadruple(TacOp.RECV, paramName, null, null, headerLine));
        }
        activeBuffer.addAll(0, header);
        activeBuffer.add(new Quadruple(TacOp.ENDFUNC, funcName, null, null, endLine));
        functionBlocks.add(Collections.unmodifiableList(activeBuffer));
        activeBuffer = mainCode;
    }

    public void emit(TacOp op, String arg1, String arg2, String result, int line) {
        activeBuffer.add(new Quadruple(op, arg1, arg2, result, line));
    }

    public void emitLabel(String label, int line) {
        activeBuffer.add(new Quadruple(TacOp.LABEL, label, null, null, line));
    }

    public List<Quadruple> assemble(boolean hasErrors) {
        if (hasErrors) {
            return Collections.emptyList();
        }
        List<Quadruple> all = new ArrayList<>();
        for (List<Quadruple> fn : functionBlocks) {
            all.addAll(fn);
        }
        if (!functionBlocks.isEmpty()) {
            int line = mainCode.isEmpty() ? 1 : mainCode.get(0).sourceLine();
            all.add(new Quadruple(TacOp.MAIN_LABEL, "main", null, null, line));
        }
        all.addAll(mainCode);
        return Collections.unmodifiableList(all);
    }

    public static String formatListing(List<Quadruple> quadruples) {
        StringBuilder sb = new StringBuilder();
        for (Quadruple q : quadruples) {
            boolean labelLike = q.op() == TacOp.LABEL || q.op() == TacOp.FUNC
                    || q.op() == TacOp.ENDFUNC || q.op() == TacOp.MAIN_LABEL;
            if (!labelLike) {
                sb.append("    ");
            }
            sb.append(q.format()).append('\n');
        }
        return sb.toString();
    }
}
