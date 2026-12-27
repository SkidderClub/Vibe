package dev.vibe.fabric.render;

import java.util.Arrays;

/** The selectable knives, with the point the fist holds and the point they spin around on a finger. */
public enum KnifeType implements Weapon {
    BUTTERFLY("Butterfly", 29, 1, 32, 1),
    KARAMBIT("Karambit", 23, -1.5f, 36.2f, -7.2f),
    M9_BAYONET("M9 Bayonet", 23, 0, 8, 0),
    FLIP("Flip Knife", 24, -1.5f, 24, -1.5f),
    HUNTSMAN("Huntsman", 23, 0, 8, 0),
    TALON("Talon", 23, -1.5f, 35.6f, -7),
    SKELETON("Skeleton", 24, -.4f, 6, -.4f);

    private final String label;
    final float gripX, gripY, spinX, spinY;
    private KnifeModel model;

    KnifeType(String label, float gripX, float gripY, float spinX, float spinY) {
        this.label = label;
        this.gripX = gripX;
        this.gripY = gripY;
        this.spinX = spinX;
        this.spinY = spinY;
    }

    @Override public String label() { return label; }

    KnifeModel model() {
        if (model == null) model = KnifeModel.create(this);
        return model;
    }

    public static String[] labels() { return Arrays.stream(values()).map(type -> type.label).toArray(String[]::new); }

    public static KnifeType of(String label) {
        for (var type : values()) if (type.label.equalsIgnoreCase(label)) return type;
        return BUTTERFLY;
    }
}
