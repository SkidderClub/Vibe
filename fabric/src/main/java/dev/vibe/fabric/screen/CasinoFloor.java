package dev.vibe.fabric.screen;

import static com.mojang.blaze3d.platform.InputConstants.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** A room local to the Slots screen. Positions are in blocks, facing down -Z at entry. */
final class CasinoFloor {
    enum Game {
        BOOK_OF_VIBE("Book of Vibe", "Five reels", "Match symbols from the left on five lines. Wilds substitute. Three or more Rifts pay anywhere."),
        MINES("Mines", "Three hidden mines", "Pick safe tiles to raise your multiplier. Cash out before you uncover one of the three mines."),
        POKER("Texas Hold'em", "Heads-up poker", "Reveal five community cards. Your best five-card hand plays against mine. The house takes 3% of the pot."),
        BLACKJACK("Blackjack", "Six decks", "Get closer to 21 than I do without going over. I stand on 17. A natural pays three to two."),
        CASES("Vibe Cases", "Weapon skins and tokens", "Open a Knife Case or Gun Case for a skin you can use in the game, or a Vibe Case for tokens. These are local, virtual items."),
        ROULETTE("European Roulette", "Single zero", "Choose a colour, range or number. The wheel has 37 pockets, including a green zero.");

        final String title, subtitle, rules;
        Game(String title, String subtitle, String rules) {
            this.title = title;
            this.subtitle = subtitle;
            this.rules = rules;
        }
    }

    record Station(Game game, String name, float x, float z, float turn, int accent) {
        boolean cabinet() { return game == Game.BOOK_OF_VIBE || game == Game.CASES || game == Game.MINES; }
        float dealerX() { return x + (cabinet() ? (x < 0 ? 1 : -1) * 1.65f : -.92f * (float)Math.sin(turn)); }
        float dealerZ() { return z + (cabinet() ? .12f : -.92f * (float)Math.cos(turn)); }
    }

    static final List<Station> STATIONS = List.of(
            new Station(Game.BOOK_OF_VIBE, "Ruby", -3.55f, 3.45f, .43f, 0xffed476a),
            new Station(Game.BLACKJACK, "Miles", 3.55f, 3.45f, -.43f, 0xff28d7b4),
            new Station(Game.ROULETTE, "Vera", -4, -1.6f, .45f, 0xffec6c43),
            new Station(Game.POKER, "Leo", 4, -1.6f, -.45f, 0xff70aaff),
            new Station(Game.MINES, "Jade", -3.1f, -6.5f, .2f, 0xff45e4ae),
            new Station(Game.CASES, "Max", 3.1f, -6.5f, -.2f, 0xffc48cff));

    record Camera(float x, float y, float z, float yaw, float pitch, float fov) { }
    record Focus(Station station, boolean dealer, double distance) { }
    private final Set<Integer> keys = new HashSet<>();
    private float x, z = 8.6f, yaw, pitch = -.085f, stride, sway;

    Camera camera(float aspect) {
        float fov = (float)Math.toDegrees(2 * Math.atan(Math.max(.55, 1.05 / aspect)));
        return new Camera(x, 1.69f + sway, z, yaw, pitch, fov);
    }

    boolean press(int key) {
        switch (key) {
            case KEY_W, KEY_A, KEY_S, KEY_D, KEY_LEFT, KEY_RIGHT, KEY_UP, KEY_DOWN -> {
                keys.add(key);
                return true;
            }
            default -> { return false; }
        }
    }
    void release(int key) { keys.remove(key); }
    void stop() { keys.clear(); }
    void turn(float dx, float dy) {
        yaw += dx;
        pitch = Math.clamp(pitch - dy, -.98f, .84f);
    }

    private int axis(int positive, int negative) {
        return (keys.contains(positive) ? 1 : 0) - (keys.contains(negative) ? 1 : 0);
    }

    void advance(float seconds) {
        float dt = Math.clamp(seconds, 0f, .08f);
        turn(axis(KEY_RIGHT, KEY_LEFT) * dt * 1.95f, axis(KEY_DOWN, KEY_UP) * dt * 1.15f);
        int forward = axis(KEY_W, KEY_S), right = axis(KEY_D, KEY_A);
        float speed = dt * 4.1f / (float)Math.max(1, Math.hypot(forward, right));
        float dx = speed * (float)(forward * Math.sin(yaw) + right * Math.cos(yaw));
        float dz = speed * (float)(right * Math.sin(yaw) - forward * Math.cos(yaw));
        if (free(x + dx, z)) x += dx;
        if (free(x, z + dz)) z += dz;
        stride += (float)Math.hypot(dx, dz) * 3.3f;
        sway += ((forward != 0 || right != 0 ? .025f * (float)Math.sin(stride) : 0) - sway) * Math.min(dt * 14, 1);
    }

    private static boolean free(float x, float z) {
        if (Math.abs(x) > 9 || Math.abs(z) > 9.35f) return false;
        for (var s : STATIONS) {
            double c = Math.cos(s.turn), a = Math.sin(s.turn);
            double u = (x - s.x) * c - (z - s.z) * a, v = (z - s.z) * c + (x - s.x) * a;
            if (Math.abs(u) < 1.55 && v > -1 && v < 1.85) return false;
            if (Math.hypot(x - s.dealerX(), z - s.dealerZ()) < .67) return false;
        }
        return true;
    }

    /** Inverse of the renderer's perspective and view matrices, including look up/down. */
    Focus pick(double mx, double my, int width, int height) {
        Camera eye = camera((float)width / height);
        double focal = height / (2 * Math.tan(Math.toRadians(eye.fov) / 2));
        double side = (mx - width * .5) / focal, up = (height * .5 - my) / focal;
        double dy = Math.sin(pitch) + up * Math.cos(pitch), forward = Math.cos(pitch) - up * Math.sin(pitch);
        double dx = forward * Math.sin(yaw) + side * Math.cos(yaw);
        double dz = side * Math.sin(yaw) - forward * Math.cos(yaw);
        Focus nearest = null;
        for (Station s : STATIONS) {
            double c = Math.cos(s.turn), a = Math.sin(s.turn);
            double u = (x - s.x) * c - (z - s.z) * a, v = (x - s.x) * a + (z - s.z) * c;
            double h = s.cabinet() ? 2.45 : 1.12;
            double t = hit(u, eye.y - h/2, v, dx*c - dz*a, dy, dx*a + dz*c, 1.34, h/2, .79);
            t = Math.min(t,hit(u,eye.y-(s.cabinet()?2.61:2.5),v+.31,dx*c-dz*a,dy,dx*a+dz*c,1.26,.28,.08));
            if (Double.isFinite(t) && (nearest == null || t < nearest.distance)) nearest = new Focus(s, false, t);
            t = hit(x - s.dealerX(), eye.y - 1, z - s.dealerZ(), dx, dy, dz, .39, 1, .39);
            if (Double.isFinite(t) && (nearest == null || t < nearest.distance)) nearest = new Focus(s, true, t);
        }
        // The extra banks on the two long walls run Book of Vibe too.
        for (int wall=-1;wall<=1;wall+=2) for (int bank=-1;bank<=1;bank++) {
            double t = hit(x-wall*9.9,eye.y-1.19,z-bank*5,dx,dy,dz,.61,1.19,1.37);
            if (Double.isFinite(t) && (nearest==null || t<nearest.distance)) nearest=new Focus(STATIONS.getFirst(),false,t);
        }
        return nearest;
    }

    private static double hit(double x, double y, double z, double dx, double dy, double dz,
                              double w, double h, double d) {
        if (Math.abs(dx) < 1e-8) dx = 1e-8;
        if (Math.abs(dy) < 1e-8) dy = 1e-8;
        if (Math.abs(dz) < 1e-8) dz = 1e-8;
        double near = Math.max(0, Math.max(Math.max(-x/dx - w/Math.abs(dx), -y/dy - h/Math.abs(dy)), -z/dz - d/Math.abs(dz)));
        double far = Math.min(Math.min(-x/dx + w/Math.abs(dx), -y/dy + h/Math.abs(dy)), -z/dz + d/Math.abs(dz));
        return near <= far ? near : Double.POSITIVE_INFINITY;
    }
}
