package dev.vibe.movement.parkour;

/** A fixed copy of the blocks around a course, so that planning can run beside the game. */
public final class ParkourWorld {
    public final int minX, minY, minZ, sizeX, sizeY, sizeZ;
    private final ParkourCell[] cells;
    private boolean touches, wet, sticky;

    public ParkourWorld(int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ) {
        this.minX = minX; this.minY = minY; this.minZ = minZ;
        this.sizeX = sizeX; this.sizeY = sizeY; this.sizeZ = sizeZ;
        cells = new ParkourCell[Math.multiplyExact(Math.multiplyExact(sizeX, sizeY), sizeZ)];
    }

    public boolean contains(int x, int y, int z) {
        return x >= minX && y >= minY && z >= minZ && x < minX + sizeX && y < minY + sizeY && z < minZ + sizeZ;
    }

    /** Whether any block changes a player who is inside it. */
    boolean touches() { return touches; }

    boolean wet() { return wet; }

    /** Whether there is honey. */
    boolean sticky() { return sticky; }

    public void set(int x, int y, int z, ParkourCell cell) {
        touches |= cell.deadly() || cell.honey();
        sticky |= cell.honey();
        wet |= cell.water() != null;
        cells[index(x, y, z)] = cell == ParkourCell.AIR ? null : cell;
    }

    public ParkourCell get(int x, int y, int z) {
        if (!contains(x, y, z)) return ParkourCell.AIR;
        ParkourCell cell = cells[index(x, y, z)];
        return cell == null ? ParkourCell.AIR : cell;
    }

    /** How much the top of a block throws a player back. A carpet passes on the bounce of the slime below it. */
    float bounce(int x, int y, int z) {
        ParkourCell cell = get(x, y, z);
        return cell.bounce() == 0 && !cell.empty() && cell.top() < .2 ? get(x, y - 1, z).bounce() : cell.bounce();
    }

    private int index(int x, int y, int z) {
        return ((y - minY) * sizeZ + z - minZ) * sizeX + x - minX;
    }
}
