package dev.vibe.game.slots;

/** How rare a finish in the case is, with its weight out of 1000. */
public enum Rarity {
    COMMON("Common", 700), RARE("Rare", 240), MYTHIC("Mythic", 55), PRISMATIC("Prismatic", 5);

    public final String title;
    final int weight;

    Rarity(String title, int weight) {
        this.title = title;
        this.weight = weight;
    }
}
