package dev.vibe.movement.parkour;

/** A fixed copy of the blocks around a course, so that planning can run beside the game. */
public final class ParkourWorld {
    public final int minX, minY, minZ, sizeX, sizeY, sizeZ;
    private final ParkourCell[] cells;

    public ParkourWorld(int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ) {
        this.minX = minX; this.minY = minY; this.minZ = minZ;
        this.sizeX = sizeX; this.sizeY = sizeY; this.sizeZ = sizeZ;
        cells = new ParkourCell[Math.multiplyExact(Math.multiplyExact(sizeX, sizeY), sizeZ)];
    }

    public boolean contains(int x, int y, int z) {
        return x >= minX && y >= minY && z >= minZ && x < minX + sizeX && y < minY + sizeY && z < minZ + sizeZ;
    }

    public void set(int x, int y, int z, ParkourCell cell) {
        cells[index(x, y, z)] = cell == ParkourCell.AIR ? null : cell;
    }

    public ParkourCell get(int x, int y, int z) {
        if (!contains(x, y, z)) return ParkourCell.AIR;
        ParkourCell cell = cells[index(x, y, z)];
        return cell == null ? ParkourCell.AIR : cell;
    }

    private int index(int x, int y, int z) {
        return ((y - minY) * sizeZ + z - minZ) * sizeX + x - minX;
    }
}
