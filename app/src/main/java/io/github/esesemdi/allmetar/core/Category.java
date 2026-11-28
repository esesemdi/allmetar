package io.github.esesemdi.allmetar.core;

/** Flight category of a report: VFR, MVFR, IFR or LIFR, by ceiling and visibility. */
public final class Category {
    public static final int UNKNOWN = 0;
    public static final int VFR = 1;
    public static final int MVFR = 2;
    public static final int IFR = 3;
    public static final int LIFR = 4;

    private Category() {
    }

    /**
     * LIFR: ceiling below 500 ft or visibility below 1 SM. IFR: below 1,000 ft or below 3 SM.
     * MVFR: 3,000 ft or lower, or 5 SM or less. VFR: better than that.
     * When only one of the two is reported the category is given only if it cannot be any better.
     */
    public static int of(Conditions c) {
        if (c == null) {
            return UNKNOWN;
        }
        boolean ceilingKnown = c.ceilingFt != Conditions.UNKNOWN;
        boolean visKnown = c.visibilityKnown();
        int byCeiling = !ceilingKnown ? UNKNOWN : !c.hasCeiling() ? VFR
                : c.ceilingFt < 500 ? LIFR : c.ceilingFt < 1000 ? IFR : c.ceilingFt <= 3000 ? MVFR : VFR;
        int byVis = !visKnown ? UNKNOWN
                : c.visibilitySm < 1.0 ? LIFR : c.visibilitySm < 3.0 ? IFR : c.visibilitySm <= 5.0 ? MVFR : VFR;
        if (ceilingKnown && visKnown) {
            return Math.max(byCeiling, byVis);
        }
        return Math.max(byCeiling, byVis) == LIFR ? LIFR : UNKNOWN;
    }

    public static int ofMetar(String raw) {
        try {
            return of(Conditions.ofMetar(raw));
        } catch (RuntimeException e) {
            return UNKNOWN;
        }
    }

    public static String name(int category) {
        switch (category) {
            case VFR:
                return "VFR";
            case MVFR:
                return "MVFR";
            case IFR:
                return "IFR";
            case LIFR:
                return "LIFR";
            default:
                return "";
        }
    }
}
