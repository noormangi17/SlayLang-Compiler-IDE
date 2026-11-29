package slaylang.semantic;

/**
 * Primitive and internal types of SlayLang (Report Section 6.1).
 */
public enum SlayType {
    VIBE("vibe"),
    DECIMAL("decimal"),
    TEA("tea"),
    MOOD("mood"),
    VOID("void"),
    ERR("<error>");

    private final String label;

    SlayType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public boolean isNumeric() {
        return this == VIBE || this == DECIMAL;
    }

    public boolean isError() {
        return this == ERR;
    }

    /** True iff a value of {@code source} may be assigned to a target of {@code target}. */
    public static boolean isAssignable(SlayType target, SlayType source) {
        if (target == ERR || source == ERR) {
            return true;
        }
        if (target == VOID || source == VOID) {
            return false;
        }
        if (target == source) {
            return true;
        }
        return target == DECIMAL && source == VIBE;
    }

    /** Numeric widening for mixed vibe/decimal binary operations (Report Section 6.2). */
    public static SlayType widenNumeric(SlayType left, SlayType right) {
        if (left == ERR || right == ERR) {
            return ERR;
        }
        if (left == VIBE && right == VIBE) {
            return VIBE;
        }
        if (left.isNumeric() && right.isNumeric()) {
            return DECIMAL;
        }
        return ERR;
    }
}
