package dev.vibe.fabric.render;

import java.util.Arrays;

/** The guns a bow can turn into. Points are {x, y} on the model: the muzzle looks to -X and the grip starts near 0. */
public enum GunType implements Weapon {
    HEAVY_PISTOL("Heavy Pistol", .0105f, 7, new float[]{3.5f, -5}, new float[]{2, -8}, new float[]{4, -14}, new float[]{4, 5}, new float[]{-27, 4.4f}),
    SMG("SMG", .0108f, 6, new float[]{4, -5}, new float[]{-24, -4}, new float[]{-10, -13}, new float[]{-14, 7}, new float[]{-42, 4}),
    RIFLE("Rifle", .0108f, 7, new float[]{6, -6}, new float[]{-32, 0}, new float[]{-13, -13}, new float[]{-8, 6.2f}, new float[]{-67, 4}),
    BULLPUP("Bullpup Rifle", .0108f, 6, new float[]{-4, -7}, new float[]{-27, 0}, new float[]{21, -10}, new float[]{-22, 7.5f}, new float[]{-56, 4}),
    SHOTGUN("Shotgun", .0108f, 11, new float[]{7, -4}, new float[]{-34, 0}, new float[]{-12, -5}, new float[]{-34, 0}, new float[]{-66, 4.6f}),
    SNIPER("Sniper Rifle", .0108f, 9, new float[]{9, -5}, new float[]{-26, 0}, new float[]{-11, -8}, new float[]{8, 5}, new float[]{-82, 4.6f});

    private final String label;
    final float scale, travel;
    /** Where the hands go, where the shot leaves, and how far the moving part slides back. */
    final float[] grip, fore, magazine, handle, muzzle;
    private GunModel model;

    GunType(String label, float scale, float travel, float[] grip, float[] fore, float[] magazine, float[] handle, float[] muzzle) {
        this.label = label;
        this.scale = scale;
        this.travel = travel;
        this.grip = grip;
        this.fore = fore;
        this.magazine = magazine;
        this.handle = handle;
        this.muzzle = muzzle;
    }

    @Override public String label() { return label; }
    /** The front hand works the slide of a shotgun, so it moves with it. */
    boolean pump() { return this == SHOTGUN; }

    GunModel model() {
        if (model == null) model = GunModel.create(this);
        return model;
    }

    public static String[] labels() { return Arrays.stream(values()).map(type -> type.label).toArray(String[]::new); }

    public static GunType of(String label) {
        for (var type : values()) if (type.label.equalsIgnoreCase(label)) return type;
        return RIFLE;
    }
}
