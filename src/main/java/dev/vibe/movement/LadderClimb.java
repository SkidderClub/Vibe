package dev.vibe.movement;

import net.minecraft.client.entity.EntityPlayerSP;

/**
 * Adds the jump key as a ladder-climb trigger without replacing vanilla
 * behaviour. The transformer only widens the existing
 * {@code isCollidedHorizontally && isOnLadder} condition inside
 * EntityLivingBase.moveEntityWithHeading, so W-into-the-ladder climbing keeps
 * the exact vanilla impulse and timing.
 */
public final class LadderClimb {
    private LadderClimb() {
    }

    /**
     * @param collided the vanilla isCollidedHorizontally flag
     * @param entity   the living entity being moved
     * @return true when vanilla should apply its 0.2 upward ladder impulse
     */
    public static boolean climbing(boolean collided, Object entity) {
        if (collided) return true;
        if (!(entity instanceof EntityPlayerSP)) return false;
        EntityPlayerSP player = (EntityPlayerSP) entity;
        return player.movementInput != null && player.movementInput.jump;
    }
}
