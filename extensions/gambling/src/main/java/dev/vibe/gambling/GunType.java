package dev.vibe.gambling;

/** The guns a bow can turn into. Points are {x, y} on the model: the muzzle looks to -X and the grip starts near 0. */
public enum GunType implements Weapon {
    HEAVY_PISTOL("Heavy Pistol", .0105f, 7, new float[]{3.5f, -5}, new float[]{2, -8}, new float[]{4, -14}, new float[]{4, 5}, new float[]{-27, 4.4f}),
    SMG("SMG", .0108f, 6, new float[]{4, -5}, new float[]{-24, -4}, new float[]{-10, -13}, new float[]{-14, 7}, new float[]{-42, 4}),
    RIFLE("Rifle", .0108f, 7, new float[]{6, -6}, new float[]{-32, 0}, new float[]{-13, -13}, new float[]{-8, 6.2f}, new float[]{-67, 4}),
    BULLPUP("Bullpup Rifle", .0108f, 6, new float[]{-4, -7}, new float[]{-27, 0}, new float[]{21, -10}, new float[]{-22, 7.5f}, new float[]{-56, 4}),
    SHOTGUN("Shotgun", .0108f, 11, new float[]{7, -4}, new float[]{-34, 0}, new float[]{-12, -5}, new float[]{-34, 0}, new float[]{-66, 4.6f}, null, 1.35f),
    SNIPER("Sniper Rifle", .0108f, 9, new float[]{9, -5}, new float[]{-26, 0}, new float[]{-11, -8}, new float[]{8, 5}, new float[]{-82, 4.6f}, null, 1.35f),
    GHOST("Ghost", .0105f, 7, new float[]{3.5f, -5}, new float[]{2, -8}, new float[]{4, -14}, new float[]{4, 5}, new float[]{-41, 4.4f}, HEAVY_PISTOL, .6f),
    SHERIFF("Sheriff", .0105f, 1.6f, new float[]{4.5f, -5}, new float[]{2.5f, -8}, new float[]{4, -14}, new float[]{10, 6}, new float[]{-34, 5}, HEAVY_PISTOL, 1.25f),
    SPECTRE("Spectre", .0108f, 6, new float[]{4, -5}, new float[]{-23, -3}, new float[]{-10, -13}, new float[]{-14, 7}, new float[]{-50, 4}, SMG, .6f),
    PHANTOM("Phantom", .0108f, 7, new float[]{6, -6}, new float[]{-30, 0}, new float[]{-12, -13}, new float[]{-8, 6.2f}, new float[]{-72, 4}, RIFLE, .6f),
    VANDAL("Vandal", .0108f, 7, new float[]{6, -6}, new float[]{-32, 0}, new float[]{-13, -13}, new float[]{-8, 6.2f}, new float[]{-66, 4}, RIFLE, 1.1f),
    JUDGE("Judge", .0108f, 7, new float[]{5, -6}, new float[]{-27, -1}, new float[]{-11, -10}, new float[]{-12, 7}, new float[]{-48, 4}, SMG, 1.35f),
    OPERATOR("Operator", .0108f, 9, new float[]{9, -5}, new float[]{-28, 0}, new float[]{-11, -9}, new float[]{8, 5}, new float[]{-88, 4.6f}, SNIPER, 1.35f);

    private final String label;
    final float scale, travel;
    /** Where the hands go, where the shot leaves, and how far the moving part slides back. */
    final float[] grip, fore, magazine, handle, muzzle;
    /** Whose animations it uses, and how big the muzzle flash is. */
    final GunType motion;
    final float blast;
    private final boolean valorant;
    private GunModel model;

    GunType(String label, float scale, float travel, float[] grip, float[] fore, float[] magazine, float[] handle, float[] muzzle) {
        this(label, scale, travel, grip, fore, magazine, handle, muzzle, null, 1);
    }

    GunType(String label, float scale, float travel, float[] grip, float[] fore, float[] magazine, float[] handle, float[] muzzle, GunType motion, float blast) {
        this.motion = motion == null ? this : motion;
        this.blast = blast;
        valorant = motion != null;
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
    @Override public Kind kind() { return Kind.GUN; }
    @Override public boolean valorant() { return valorant; }
    /** The front hand works the slide of a shotgun, so it moves with it. */
    boolean pump() { return this == SHOTGUN; }
    boolean bolt() { return motion == SNIPER; }
    boolean pistol() { return motion == HEAVY_PISTOL; }

    GunModel model() {
        if (model == null) model = GunModel.create(this);
        return model;
    }

    public static GunType of(String label) {
        for (var type : values()) if (type.label.equalsIgnoreCase(label)) return type;
        return RIFLE;
    }
}
