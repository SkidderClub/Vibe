package dev.vibe.game.slots;

import static dev.vibe.gambling.KnifeSkin.*;

import dev.vibe.gambling.KnifeSkin;
import dev.vibe.gambling.Weapon;
import java.security.SecureRandom;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/** The collections of the one Vibe Case. It always holds one finish for one weapon or pair of gloves. One you already own pays tokens instead. */
public enum WeaponCase {
    WEAPONS("CounterStrike", "Weapon Case", 45, Weapon.all().stream().filter(weapon -> !weapon.locked()).toList(),
            List.of(RUST, PIXEL_CAMO, BLUED, CARBON, CONTOUR, REPTILE),
            List.of(WAVES, GLACIER, KOI, MALACHITE, CIRCUIT, DAMASCUS),
            List.of(HEAT_TINT, OIL_SLICK, MAGMA, KINTSUGI),
            List.of(NEBULA, AURORA)),
    GLOVES("Gloves", "Glove Case", 10, Weapon.all().stream().filter(weapon -> weapon.kind() == Weapon.Kind.GLOVES).toList(),
            List.of(PIXEL_CAMO, CARBON, CONTOUR, REPTILE),
            List.of(WAVES, KOI, MALACHITE, CIRCUIT),
            List.of(MAGMA, KINTSUGI, OIL_SLICK),
            List.of(NEBULA)),
    VALORANT("Valorant", "Valorant Case", 45, Weapon.all().stream().filter(Weapon::valorant).toList(),
            List.of(RECON, SAKURA, MAGEPUNK),
            List.of(ION, GLITCHPOP),
            List.of(PRIME, ONI),
            List.of(REAVER));

    public static final String TITLE = "Vibe Case";
    public static final int PRICE = 15;
    private static final int TOTAL_WEIGHT = 1000;
    private static final int[] DUPLICATE = {4, 11, 22, 150};

    public final String title;
    /** The case this collection had to itself until the end of 2026. */
    private final String oldCase;
    /** How often the case holds something from this collection. */
    public final int percent;
    public final List<Weapon> weapons;
    private final List<List<KnifeSkin>> skins;

    @SafeVarargs WeaponCase(String title, String oldCase, int percent, List<Weapon> weapons, List<KnifeSkin>... skins) {
        this.title = title;
        this.oldCase = oldCase;
        this.percent = percent;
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

    public record Result(Item item, boolean duplicate) {
        /** The id to add to the wallet, or null for a finish that is already there. */
        public String prize() { return duplicate ? null : item.id(); }
        public long payout() { return duplicate ? DUPLICATE[item.rarity().ordinal()] : 0; }
        public String label() { return TITLE + ": " + item.rarity().title + " " + item.label() + (duplicate ? " again" : ""); }
    }

    public static Result open(Set<String> owned, SecureRandom random) {
        var item = draw(random);
        return new Result(item, owned.contains(item.id()));
    }

    /** One finish at the published odds: first the collection, then the rarity. Also fills the strip around the real result. */
    public static Item draw(java.util.Random random) {
        int target = random.nextInt(100);
        for (var collection : values()) {
            target -= collection.percent;
            if (target < 0) return collection.pick(random);
        }
        throw new IllegalStateException("The collections must add up to 100%");
    }

    private Item pick(java.util.Random random) {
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

    /** Whether a saved round belongs to this case or one of the cases it replaced. */
    public static boolean holds(String game) {
        return TITLE.equals(game) || "Vibe Cases".equals(game) || "Knife Case".equals(game) || "Gun Case".equals(game)
                || Stream.of(values()).anyMatch(collection -> collection.oldCase.equals(game));
    }

    public static WeaponCase of(Weapon weapon) {
        for (var box : values()) if (box.weapons.contains(weapon)) return box;
        throw new IllegalArgumentException(weapon + " is in no case");
    }

    /** Every finish of this collection from common to prismatic. */
    public List<KnifeSkin> skins() { return skins.stream().flatMap(List::stream).toList(); }

    /** The wallet entries of everything the case holds. */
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

    /** The chance of each collection. */
    public static String shares() {
        return String.join("     ", Stream.of(WEAPONS, VALORANT, GLOVES).map(collection -> collection.title + " " + collection.percent + "%").toList());
    }

    /** Tokens returned per token spent once everything is owned. */
    public static double expectedReturn() {
        double result = 0;
        for (Rarity rarity : Rarity.values()) result += (double)rarity.weight / TOTAL_WEIGHT * DUPLICATE[rarity.ordinal()];
        return result / PRICE;
    }

    static void validate() {
        if (Stream.of(values()).mapToInt(collection -> collection.percent).sum() != 100) throw new IllegalStateException("The collections must add up to 100%");
        if (expectedReturn() >= 1) throw new IllegalStateException("The case requires a virtual house edge");
    }
}
