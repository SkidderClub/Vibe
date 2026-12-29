package dev.vibe.game.slots;

import dev.vibe.gambling.KnifeSkin;
import dev.vibe.gambling.Weapon;
import dev.vibe.game.slots.VibeCaseTable.Rarity;
import java.security.SecureRandom;
import java.util.List;
import java.util.Set;

/** A fixed price case that always holds one finish for one knife or gun. One you already own pays tokens instead. */
public enum WeaponCase {
    WEAPONS("Weapon Case", Weapon.all());

    public static final int PRICE = 15;
    private static final int TOTAL_WEIGHT = 1000;
    private static final List<List<KnifeSkin>> SKINS = List.of(
            List.of(KnifeSkin.RUST, KnifeSkin.PIXEL_CAMO, KnifeSkin.BLUED, KnifeSkin.CARBON, KnifeSkin.CONTOUR, KnifeSkin.REPTILE),
            List.of(KnifeSkin.WAVES, KnifeSkin.GLACIER, KnifeSkin.KOI, KnifeSkin.MALACHITE, KnifeSkin.CIRCUIT, KnifeSkin.DAMASCUS),
            List.of(KnifeSkin.HEAT_TINT, KnifeSkin.OIL_SLICK, KnifeSkin.MAGMA, KnifeSkin.KINTSUGI),
            List.of(KnifeSkin.NEBULA, KnifeSkin.AURORA));
    private static final int[] DUPLICATE = {4, 11, 22, 150};

    public final String title;
    public final List<Weapon> weapons;

    WeaponCase(String title, List<Weapon> weapons) {
        this.title = title;
        this.weapons = List.copyOf(weapons);
    }

    /** One finish on one weapon. */
    public record Item(Weapon weapon, KnifeSkin skin) {
        public String id() { return weapon.id(skin); }
        public String label() { return weapon.label() + " " + skin.label(); }
        public Rarity rarity() { return WeaponCase.rarity(skin); }
    }

    public record Result(WeaponCase box, Item item, boolean duplicate) {
        /** The id to add to the wallet, or null for a finish that is already there. */
        public String prize() { return duplicate ? null : item.id(); }
        public long payout() { return duplicate ? DUPLICATE[item.rarity().ordinal()] : 0; }
        public String label() { return box.title + ": " + item.rarity().title + " " + item.label() + (duplicate ? " again" : ""); }
    }

    public Result open(Set<String> owned, SecureRandom random) {
        var item = draw(random);
        return new Result(this, item, owned.contains(item.id()));
    }

    /** One finish at the published odds on any weapon of the case. Also fills the strip around the real result. */
    public Item draw(java.util.Random random) {
        int target = random.nextInt(TOTAL_WEIGHT);
        for (Rarity rarity : Rarity.values()) {
            target -= rarity.weight;
            if (target < 0) {
                var skins = SKINS.get(rarity.ordinal());
                return new Item(weapons.get(random.nextInt(weapons.size())), skins.get(random.nextInt(skins.size())));
            }
        }
        throw new IllegalStateException("Rarity weights must add up to " + TOTAL_WEIGHT);
    }

    /** The case of a saved round. Knives and guns had their own cases before. */
    public static WeaponCase of(String title) {
        return WEAPONS.title.equals(title) || "Knife Case".equals(title) || "Gun Case".equals(title) ? WEAPONS : null;
    }

    /** Every finish from common to prismatic. */
    public static List<KnifeSkin> skins() { return SKINS.stream().flatMap(List::stream).toList(); }

    /** The wallet entries of everything the cases hold. */
    public static List<String> everything() {
        return Weapon.all().stream().flatMap(weapon -> skins().stream().map(weapon::id)).toList();
    }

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

    /** Tokens returned per token spent once everything is owned. */
    public static double expectedReturn() {
        double result = 0;
        for (Rarity rarity : Rarity.values()) result += (double)rarity.weight / TOTAL_WEIGHT * DUPLICATE[rarity.ordinal()];
        return result / PRICE;
    }

    static void validate() {
        if (expectedReturn() >= 1) throw new IllegalStateException("Weapon cases require a virtual house edge");
    }
}
