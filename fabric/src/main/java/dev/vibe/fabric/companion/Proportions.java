package dev.vibe.fabric.companion;

/** How the body differs from the file. 1 leaves a part as it is. */
public record Proportions(float neck, float head, float weight, float belly, float shoulders, float arms, float legs) {
    public static final Proportions NONE = new Proportions(1, 1, 1, 1, 1, 1, 1);

    enum Part {
        HEAD, NECK, CHEST, SPINE, HIPS, SHOULDER, ARM, FOREARM, HAND, LEG, SHIN, FOOT, OTHER;

        /** Knows the usual names, such as Mixamo's LeftUpLeg and Blender's thigh.L. */
        static Part of(String name) {
            if (has(name, "toe", "foot", "ankle")) return FOOT;
            if (has(name, "hand", "fing", "thumb", "index", "middle", "pinky", "wrist")) return HAND;
            if (has(name, "fore", "elbow", "lowerarm", "lower_arm")) return FOREARM;
            if (has(name, "shoulder", "clavicle", "collar")) return SHOULDER;
            if (has(name, "arm")) return ARM;
            if (has(name, "shin", "calf", "knee", "lowerleg", "lower_leg")) return SHIN;
            if (has(name, "leg", "thigh")) return LEG;
            if (has(name, "head")) return HEAD;
            if (has(name, "neck")) return NECK;
            if (has(name, "chest", "spine2", "spine.002", "spine_03")) return CHEST;
            if (has(name, "spine", "belly", "abdomen")) return SPINE;
            if (has(name, "hip", "pelvis")) return HIPS;
            return OTHER;
        }
        private static boolean has(String name, String... words) {
            for (String word : words) if (name.contains(word)) return true;
            return false;
        }
    }

    float length(Part part) {
        return switch (part) { case HEAD -> head; case NECK -> neck; case ARM, FOREARM -> arms; case LEG, SHIN -> legs; default -> 1; };
    }
    float width(Part part) {
        float fat = weight - 1, round = belly - 1;
        return switch (part) {
            case HEAD -> head;
            case NECK -> 1 + .35f * fat;
            case CHEST -> (1 + .5f * fat + .12f * round) * (1 + .7f * (shoulders - 1));
            case SPINE -> 1 + .8f * fat + .5f * round;
            case HIPS -> 1 + .7f * fat + .3f * round;
            case ARM, LEG -> 1 + .6f * fat;
            case FOREARM, SHIN -> 1 + .4f * fat;
            case HAND, FOOT -> 1 + .12f * fat;
            default -> 1;
        };
    }
    float depth(Part part) {
        float fat = weight - 1, round = belly - 1;
        return switch (part) {
            case CHEST -> 1 + .6f * fat + .3f * round;
            case SPINE -> 1 + .9f * fat + round;
            case HIPS -> 1 + .7f * fat + .5f * round;
            default -> width(part);
        };
    }
    /** How far a part moves forward, as a share of the body height, so that a belly grows to the front. */
    float forward(Part part) { return part == Part.SPINE ? .035f * (belly - 1) : part == Part.HIPS ? .015f * (belly - 1) : 0; }
    /** Degrees the arms leave the sides to make room. */
    float spread() { return Math.max(0, 9 * (weight - 1) + 7 * (belly - 1)); }
}
