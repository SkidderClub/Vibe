package dev.vibe.game.slots;

import static dev.vibe.gambling.KnifeSkin.*;

import dev.vibe.gambling.KnifeSkin;
import dev.vibe.gambling.Weapon;
import dev.vibe.game.slots.VibeCaseTable.Rarity;
import java.security.SecureRandom;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/** A fixed price case that always holds one finish for one weapon or pair of gloves. One you already own pays tokens instead. */
public enum WeaponCase {
    WEAPONS("Weapon Case", Weapon.all().stream().filter(weapon -> !weapon.locked()).toList(),
            List.of(RUST, PIXEL_CAMO, BLUED, CARBON, CONTOUR, REPTILE),
            List.of(WAVES, GLACIER, KOI, MALACHITE, CIRCUIT, DAMASCUS),
            List.of(HEAT_TINT, OIL_SLICK, MAGMA, KINTSUGI),
            List.of(NEBULA, AURORA)),
    GLOVES("Glove Case", Weapon.all().stream().filter(weapon -> weapon.kind() == Weapon.Kind.GLOVES).toList(),
            List.of(PIXEL_CAMO, CARBON, CONTOUR, REPTILE),
            List.of(WAVES, KOI, MALACHITE, CIRCUIT),
            List.of(MAGMA, KINTSUGI, OIL_SLICK),
            List.of(NEBULA)),
    VALORANT("Valorant Case", Weapon.all().stream().filter(Weapon::valorant).toList(),
            List.of(RECON, SAKURA, MAGEPUNK),
            List.of(ION, GLITCHPOP),
            List.of(PRIME, ONI),
            List.of(REAVER));

    public static final int PRICE = 15;
    private static final int TOTAL_WEIGHT = 1000;
    private static final int[] DUPLICATE = {4, 11, 22, 150};

    public final String title;
    public final List<Weapon> weapons;
    private final List<List<KnifeSkin>> skins;

    @SafeVarargs WeaponCase(String title, List<Weapon> weapons, List<KnifeSkin>... skins) {
        this.title = title;
        this.weapons = weapons;
        this.skins = List.of(skins);
    }

    /** One finish on one weapon. */
    public record Item(Weapon weapon, KnifeSkin skin) {
        public String id() { return weapon.id(skin); }
        public String label() { return skin == VANILLA ? weapon.label() : weapon.label() + " " + skin.label(); }
        /** Null for the plain weapon, which no case holds. */
        public Rarity rarity() { return skin == VANILLA ? null : WeaponCase.rarity(skin); }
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
                var finishes = skins.get(rarity.ordinal());
                return new Item(weapons.get(random.nextInt(weapons.size())), finishes.get(random.nextInt(finishes.size())));
            }
        }
        throw new IllegalStateException("Rarity weights must add up to " + TOTAL_WEIGHT);
    }

    /** The case of a saved round. Knives and guns had their own cases before. */
    public static WeaponCase of(String title) {
        if ("Knife Case".equals(title) || "Gun Case".equals(title)) return WEAPONS;
        for (var box : values()) if (box.title.equals(title)) return box;
        return null;
    }

    public static WeaponCase of(Weapon weapon) {
        for (var box : values()) if (box.weapons.contains(weapon)) return box;
        throw new IllegalArgumentException(weapon + " is in no case");
    }

    /** Every finish of this case from common to prismatic. */
    public List<KnifeSkin> skins() { return skins.stream().flatMap(List::stream).toList(); }

    /** The wallet entries of everything the cases hold. */
    public static List<String> everything() {
        return Stream.of(values()).flatMap(box -> box.weapons.stream().flatMap(weapon -> box.skins().stream().map(weapon::id))).toList();
    }

    public static Rarity rarity(KnifeSkin skin) {
        for (var box : values()) for (Rarity rarity : Rarity.values()) if (box.skins.get(rarity.ordinal()).contains(skin)) return rarity;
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
