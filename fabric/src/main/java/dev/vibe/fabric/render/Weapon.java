package dev.vibe.fabric.render;

import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

/** Anything a finish can be won for. Every finish is unlocked for one weapon at a time. */
public interface Weapon {
    String name();
    String label();

    static List<Weapon> all() { return Stream.<Weapon>concat(Stream.of(KnifeType.values()), Stream.of(GunType.values())).toList(); }

    static Weapon of(String name) {
        for (var weapon : all()) if (weapon.name().equals(name)) return weapon;
        return null;
    }

    /** How a finish on this weapon is written in the wallet. */
    default String id(KnifeSkin skin) { return name() + ":" + skin.name(); }

    /** The finishes a wallet offers for this weapon. Vanilla is always there. */
    default List<String> skins(Collection<String> won) {
        return Stream.of(KnifeSkin.values()).filter(skin -> skin == KnifeSkin.VANILLA || won.contains(id(skin))).map(KnifeSkin::label).toList();
    }

    /** Until 27 December 2026 a finish counted for all seven knives. Those stay unlocked on each of them. */
    static List<String> expand(String won) {
        return won.contains(":") ? List.of(won) : Stream.of(KnifeType.values()).map(knife -> knife.name() + ":" + won).toList();
    }
}
