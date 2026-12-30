package dev.vibe.gambling;

import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

/** Anything a finish can be won for. Every finish is unlocked for one weapon or pair of gloves at a time. */
public interface Weapon {
    enum Kind { KNIFE, GUN, GLOVES }

    String name();
    String label();
    Kind kind();
    /** Made after the look of a VALORANT weapon. */
    default boolean valorant() { return false; }
    /** Has to be won before it can be used at all. */
    default boolean locked() { return valorant() || kind() == Kind.GLOVES; }

    static List<Weapon> all() {
        return Stream.<Weapon>concat(Stream.concat(Stream.of(KnifeType.values()), Stream.of(GunType.values())), Stream.of(GloveType.values())).toList();
    }

    static Weapon of(String name) {
        for (var weapon : all()) if (weapon.name().equals(name)) return weapon;
        return null;
    }

    /** How a finish on this weapon is written in the wallet. */
    default String id(KnifeSkin skin) { return name() + ":" + skin.name(); }

    /** Any finish of a weapon unlocks the weapon itself. */
    default boolean available(Collection<String> won) {
        return !locked() || won.stream().anyMatch(id -> id.startsWith(name() + ":"));
    }

    /** The finishes a wallet offers for this weapon. Vanilla is always there. */
    default List<String> skins(Collection<String> won) {
        return Stream.of(KnifeSkin.values()).filter(skin -> skin == KnifeSkin.VANILLA || won.contains(id(skin))).map(KnifeSkin::label).toList();
    }

    /** Until 27 December 2026 a finish counted for all seven knives. Those stay unlocked on each of them. */
    static List<String> expand(String won) {
        return won.contains(":") ? List.of(won)
                : Stream.of(KnifeType.values()).filter(knife -> !knife.valorant()).map(knife -> knife.name() + ":" + won).toList();
    }
}
