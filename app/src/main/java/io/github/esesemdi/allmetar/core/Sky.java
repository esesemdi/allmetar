package io.github.esesemdi.allmetar.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The cloud layers of a METAR, lowest first, with the one that makes the ceiling pointed out. */
public final class Sky {
    private static final Pattern LAYER = Pattern.compile("^(FEW|SCT|BKN|OVC)(\\d{3})(CB|TCU)?$");
    private static final Pattern VERTICAL = Pattern.compile("^VV(\\d{3}|///)$");

    public static final class Layer {
        /** FEW, SCT, BKN, OVC, or VV for a sky that cannot be seen (vertical visibility). */
        public final String cover;
        /** Feet above the aerodrome. */
        public final int baseFt;
        /** CB, TCU or "". */
        public final String type;
        public final boolean ceiling;

        Layer(String cover, int baseFt, String type, boolean ceiling) {
            this.cover = cover;
            this.baseFt = baseFt;
            this.type = type;
            this.ceiling = ceiling;
        }

        /** Eighths of the sky this amount of cloud is drawn as: 2, 4, 6 or all 8. */
        public int oktas() {
            switch (cover) {
                case "FEW":
                    return 2;
                case "SCT":
                    return 4;
                case "BKN":
                    return 6;
                default:
                    return 8;
            }
        }

        public String coverName() {
            switch (cover) {
                case "FEW":
                    return "FEW";
                case "SCT":
                    return "SCATTERED";
                case "BKN":
                    return "BROKEN";
                case "OVC":
                    return "OVERCAST";
                default:
                    return "SKY OBSCURED";
            }
        }
    }

    public final List<Layer> layers;
    /** True when the report says there is no cloud to speak of (SKC, CLR, NSC, NCD, CAVOK). */
    public final boolean clear;
    /** False when the report says nothing about the sky. */
    public final boolean reported;

    private Sky(List<Layer> layers, boolean clear, boolean reported) {
        this.layers = Collections.unmodifiableList(layers);
        this.clear = clear;
        this.reported = reported;
    }

    public Layer ceiling() {
        for (Layer l : layers) {
            if (l.ceiling) {
                return l;
            }
        }
        return null;
    }

    public static Sky of(String raw) {
        List<Layer> layers = new ArrayList<>();
        boolean clear = false;
        boolean reported = false;
        try {
            String[] w = Conditions.split(raw == null ? "" : raw);
            Conditions c = Conditions.ofMetar(w);
            for (int i : c.skyWords) {
                String t = Conditions.clean(w[i]);
                reported = true;
                Matcher m = LAYER.matcher(t);
                if (m.matches()) {
                    layers.add(new Layer(m.group(1), Integer.parseInt(m.group(2)) * 100,
                            m.group(3) == null ? "" : m.group(3), i == c.ceilingWord));
                    continue;
                }
                m = VERTICAL.matcher(t);
                if (m.matches()) {
                    layers.add(new Layer("VV", m.group(1).equals("///") ? 0 : Integer.parseInt(m.group(1)) * 100, "",
                            i == c.ceilingWord));
                    continue;
                }
                clear = true;
            }
        } catch (RuntimeException e) {
            // nothing usable about the sky
        }
        Collections.sort(layers, new Comparator<Layer>() {
            @Override
            public int compare(Layer a, Layer b) {
                return Integer.compare(a.baseFt, b.baseFt);
            }
        });
        return new Sky(layers, clear && layers.isEmpty(), reported);
    }
}
