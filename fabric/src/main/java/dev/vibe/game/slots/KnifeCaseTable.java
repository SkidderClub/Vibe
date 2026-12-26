package dev.vibe.game.slots;

import dev.vibe.fabric.render.KnifeSkin;
import dev.vibe.game.slots.VibeCaseTable.Rarity;
import java.security.SecureRandom;
import java.util.List;
import java.util.Set;

/** A fixed price case that always holds a knife skin. A skin you already own pays tokens instead. */
public final class KnifeCaseTable {
    public static final int PRICE = 100;
    private static final int TOTAL_WEIGHT = 1000;
    private static final List<List<KnifeSkin>> SKINS = List.of(
            List.of(KnifeSkin.RUST, KnifeSkin.PIXEL_CAMO, KnifeSkin.BLUED, KnifeSkin.CARBON, KnifeSkin.CONTOUR, KnifeSkin.REPTILE),
            List.of(KnifeSkin.WAVES, KnifeSkin.GLACIER, KnifeSkin.KOI, KnifeSkin.MALACHITE, KnifeSkin.CIRCUIT, KnifeSkin.DAMASCUS),
            List.of(KnifeSkin.HEAT_TINT, KnifeSkin.OIL_SLICK, KnifeSkin.MAGMA, KnifeSkin.KINTSUGI),
            List.of(KnifeSkin.NEBULA, KnifeSkin.AURORA));
    private static final int[] DUPLICATE = {25, 75, 150, 1000};

    private KnifeCaseTable() { }

    public record Result(KnifeSkin skin, Rarity rarity, boolean duplicate) {
        /** The id to add to the wallet, or null for a skin that is already there. */
        public String prize() { return duplicate ? null : skin.name(); }
        public long payout() { return duplicate ? DUPLICATE[rarity.ordinal()] : 0; }
        public String label() { return "Knife Case: " + rarity.title + " " + skin.label() + (duplicate ? " again" : ""); }
    }

    public static Result open(Set<String> owned, SecureRandom random) {
        KnifeSkin skin = draw(random);
        return new Result(skin, rarity(skin), owned.contains(skin.name()));
    }

    /** One skin at the published odds. Also fills the reel around the real result. */
    public static KnifeSkin draw(java.util.Random random) {
        int target = random.nextInt(TOTAL_WEIGHT);
        for (Rarity rarity : Rarity.values()) {
            target -= rarity.weight;
            if (target < 0) {
                var skins = SKINS.get(rarity.ordinal());
                return skins.get(random.nextInt(skins.size()));
            }
        }
        throw new IllegalStateException("Rarity weights must add up to " + TOTAL_WEIGHT);
    }

    /** Every skin from common to prismatic. */
    public static List<KnifeSkin> skins() { return SKINS.stream().flatMap(List::stream).toList(); }

    public static Rarity rarity(KnifeSkin skin) {
        for (Rarity rarity : Rarity.values()) if (SKINS.get(rarity.ordinal()).contains(skin)) return rarity;
        throw new IllegalArgumentException(skin + " is not in the case");
    }

    public static String odds() {
        var parts = new java.util.ArrayList<String>();
        for (Rarity rarity : Rarity.values()) {
            double percent = rarity.weight * 100.0 / TOTAL_WEIGHT;
            parts.add(rarity.title + " " + (percent == Math.rint(percent) ? String.valueOf((int)percent) : String.valueOf(percent)) + "%");
        }
        return String.join("     ", parts);
    }

    /** Tokens returned per token spent once every skin is owned. */
    public static double expectedReturn() {
        double result = 0;
        for (Rarity rarity : Rarity.values()) result += (double)rarity.weight / TOTAL_WEIGHT * DUPLICATE[rarity.ordinal()];
        return result / PRICE;
    }

    static void validate() {
        if (expectedReturn() >= 1) throw new IllegalStateException("Knife Case requires a virtual house edge");
    }
}
