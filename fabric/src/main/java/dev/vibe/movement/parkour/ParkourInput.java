package dev.vibe.movement.parkour;

/** One tick of keys. Without forward the player lets go of everything and slides on. */
public record ParkourInput(boolean forward, float yaw, boolean jump) { }
