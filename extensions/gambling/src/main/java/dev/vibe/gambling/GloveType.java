package dev.vibe.gambling;

/** The gloves. All of them have to be won. */
public enum GloveType implements Weapon {
    SPORT("Sport Gloves"),
    DRIVER("Driver Gloves"),
    WRAPS("Hand Wraps"),
    MOTO("Moto Gloves"),
    SPECIALIST("Specialist Gloves"),
    BLOODHOUND("Bloodhound Gloves");

    private final String label;
    private KnifeMesh mesh;

    GloveType(String label) { this.label = label; }

    @Override public String label() { return label; }
    @Override public Kind kind() { return Kind.GLOVES; }

    /** The right glove. The left one is its mirror image. */
    KnifeMesh mesh() {
        if (mesh == null) mesh = GloveModel.create(this);
        return mesh;
    }

    static GloveType of(String label) {
        for (var type : values()) if (type.label.equalsIgnoreCase(label)) return type;
        return SPORT;
    }
}
