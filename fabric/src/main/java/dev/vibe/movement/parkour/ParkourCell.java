package dev.vibe.movement.parkour;

/** What one block does to a moving player. Boxes are minX, minY, minZ, maxX, maxY, maxZ inside the block. */
public record ParkourCell(double[] boxes, float friction, float speed, float jump, float bounce,
        boolean climbable, boolean tall, boolean honey, boolean slowsSteps, boolean deadly, Water water) {
    /** How high water stands in a block, and where it flows. */
    public record Water(double height, double x, double y, double z) { }

    private static final double[] NONE = { }, FULL = {0, 0, 0, 1, 1, 1};

    public static final ParkourCell AIR = new ParkourCell(NONE, .6f, 1, 1, 0, false, false, false, false, false, null);
    public static final ParkourCell STONE = solid(FULL);
    /** Lava, webs, fire and everything else the solver stays out of. */
    public static final ParkourCell DEADLY = new ParkourCell(NONE, .6f, 1, 1, 0, false, false, false, false, true, null);

    public static ParkourCell solid(double... boxes) {
        return new ParkourCell(boxes, .6f, 1, 1, 0, false, false, false, false, false, null);
    }

    public ParkourCell with(Water water) {
        return new ParkourCell(boxes, friction, speed, jump, bounce, climbable, tall, honey, slowsSteps, deadly, water);
    }

    /** Whether a player can go up and down in it. */
    boolean holds() { return climbable || water != null; }

    public boolean empty() { return boxes.length == 0; }

    /** Whether it lies flat on the block below, like a carpet. */
    boolean covers() { return boxes.length == 6 && boxes[1] == 0 && boxes[4] < .2; }

    public double top() {
        double top = 0;
        for (int i = 4; i < boxes.length; i += 6) top = Math.max(top, boxes[i]);
        return top;
    }
}
