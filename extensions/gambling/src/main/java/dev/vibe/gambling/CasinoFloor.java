package dev.vibe.gambling;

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
        CASES("Vibe Case", "CounterStrike, Valorant, gloves", "One case for every skin you can use in the game: 45% CounterStrike, 45% Valorant, 10% gloves. These are local, virtual items."),
        ROULETTE("European Roulette", "Single zero", "Choose a colour, range or number. The wheel has 37 pockets, including a green zero."),
        BACCARAT("Baccarat", "Eight decks", "Back Player, Banker or a tie. Last digit closest to nine wins. I draw the third cards for you. A tie returns Player and Banker bets."),
        DICE("Lucky Seven", "Two dice", "Pick under seven, exactly seven or over seven. The two dice are fair. A seven pays five times your stake, including your bet."),
        RACE("Koi Derby", "Four racers", "Choose one of four koi. They have equal chances. The first to pass the lotus wins. A winning bet returns 3.8 times your stake.");

        final String title, subtitle, rules;
        dev.vibe.game.slots.LotusTables.Table atrium() {
            return switch (this) {
                case BACCARAT -> dev.vibe.game.slots.LotusTables.Table.BACCARAT;
                case DICE -> dev.vibe.game.slots.LotusTables.Table.DICE;
                case RACE -> dev.vibe.game.slots.LotusTables.Table.RACE;
                default -> null;
            };
        }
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
            new Station(Game.CASES, "Max", 3.1f, -6.5f, -.2f, 0xffc48cff),
            new Station(Game.BACCARAT, "Iris", -4.42f, -16.4f, .52f, 0xffff59a4),
            new Station(Game.DICE, "Theo", 4.42f, -16.4f, -.52f, 0xfffa9051),
            new Station(Game.RACE, "Kai", -4.7f, -22.4f, .52f, 0xff55d7f0));

    enum Destination {
        CASINO("Royal Casino","Reels, cards, cases and roulette",0,8.6f,0,-.085f),
        ATRIUM("Lotus Atrium","New tables, reception and lift",0,-10.48f,0,.06f),
        PARK("Moonlight Park","Lotus pond, lanterns and blossom walk",0,12.4f,(float)Math.PI,.015f),
        PLAZA("Hotel Plaza","Hotel view from across the park",0,44,0,.24f),
        SUITE("Sky Suite","Penthouse, lounge and private terrace",0,-3.18f,0,.05f);

        final String title,description;
        final float x,z,yaw,pitch;
        Destination(String title,String description,float x,float z,float yaw,float pitch) {
            this.title=title; this.description=description;
            this.x=x; this.z=z; this.yaw=yaw; this.pitch=pitch;
        }
    }

    record Point(float x,float z) {
        boolean near(float px,float pz,float range) { return Math.hypot(x-px,z-pz)<range; }
    }

    static final List<Point> BLOSSOMS = List.of(new Point(-14,18),new Point(14,18),new Point(-17,32),
            new Point(17,32),new Point(0,47));
    static final List<Point> TREES = List.of(new Point(-19,16),new Point(-11,21),new Point(-18,26),
            new Point(-12,33),new Point(-21,39),new Point(-9,44),new Point(-16,48));

    static final float SKY_FLOOR = 18;
    private boolean upstairs;
    private int petals;

    void travel(Destination dest) {
        stop();
        upstairs=dest==Destination.SUITE;
        x=dest.x; z=dest.z; yaw=dest.yaw; pitch=dest.pitch;
        sway=stride=jump=lift=0;
    }

    Destination area() {
        return upstairs ? Destination.SUITE : z>38 ? Destination.PLAZA : z>10 ? Destination.PARK :
                z< -10 ? Destination.ATRIUM : Destination.CASINO;
    }
    /** The things to use there are all on the far side of the room. */
    private boolean facing(float tx,float tz) {
        double dx=tx-x, dz=tz-z;
        return (dx*Math.sin(yaw)-dz*Math.cos(yaw))/Math.max(.01,Math.hypot(dx,dz))>.8 && pitch>-.6f && pitch<.7f;
    }
    boolean atLift() { return Math.abs(x)<2.35 && (upstairs ? z< -13 : z< -26) && facing(x*.5f,upstairs ? -17.5f : -31.5f); }
    boolean atReception() { return !upstairs && x>2 && z< -18 && z> -21.2f && facing(Math.clamp(x,3.2f,7),-23); }
    void returnToLobby() {
        travel(Destination.ATRIUM);
        z=-25.7f;
        yaw=(float)Math.PI;
    }
    int collected() { return Integer.bitCount(petals); }

    record Camera(float x, float y, float z, float yaw, float pitch, float fov, int petals) { }
    record Focus(Station station, boolean dealer, double distance) { }
    private final Set<Integer> keys = new HashSet<>();
    private float x, z = 8.6f, yaw, pitch = -.085f, stride, sway;
    /** Height of the feet over the ground and how fast it changes. */
    private float jump, lift;

    Camera camera(float aspect) {
        float fov = (float)Math.toDegrees(2 * Math.atan(Math.max(.55, 1.05 / aspect)));
        float rise = !upstairs && z>19 && z<39 && Math.abs(x)<1.9f ? bridge(z) : 0;
        return new Camera(x, (upstairs ? SKY_FLOOR : rise) + 1.69f + sway + jump, z, yaw, pitch, fov, petals);
    }

    static float bridge(float z) {
        return Math.max(0,1.14f*(1-(z-29)*(z-29)/100f));
    }

    boolean press(int key) {
        switch (key) {
            case KEY_W, KEY_A, KEY_S, KEY_D, KEY_LEFT, KEY_RIGHT, KEY_UP, KEY_DOWN, KEY_LSHIFT, KEY_SPACE -> {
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
        float speed = dt * (keys.contains(KEY_LSHIFT)?7.4f:4.1f) / (float)Math.max(1, Math.hypot(forward, right));
        float dx = speed * (float)(forward * Math.sin(yaw) + right * Math.cos(yaw));
        float dz = speed * (float)(right * Math.sin(yaw) - forward * Math.cos(yaw));
        if (free(x + dx, z)) x += dx;
        if (free(x, z + dz)) z += dz;
        if (z>10) for (int i=0;i<BLOSSOMS.size();i++) if (BLOSSOMS.get(i).near(x,z,1.32f)) petals |= 1<<i;
        // About one and a quarter blocks high, like in a world.
        if (jump <= 0 && keys.contains(KEY_SPACE)) lift = 8.4f;
        jump += lift*dt - 14*dt*dt;
        lift -= 28*dt;
        if (jump <= 0) jump = lift = 0;
        if (jump <= 0) stride += (float)Math.hypot(dx, dz) * 3.3f;
        sway += ((jump <= 0 && (forward != 0 || right != 0) ? .025f * (float)Math.sin(stride) : 0) - sway) * Math.min(dt * 14, 1);
    }

    private boolean free(float x, float z) {
        float ax=Math.abs(x);
        if (upstairs) {
            if (ax>8.9f || z< -15.3f || z>8.9f) return false;
            if (Math.abs(z)<.55f && ax>1.82f) return false;
            if (x< -2.35f && x> -7.65f && z< -9.1f) return false;
            if (x>2.3f && x<8.5f && z< -6.8f && z> -13.1f) return false;
            return !(ax>2.55f && ax<7.45f && z>1.65f && z<4.4f);
        }
        if (z>10.7f) {
            if (ax>23.3f || z>49.3f) return false;
            if (Math.abs(z-29)<9.55f && ax<1.6f) return true;
            if (Math.hypot(x,z-29)<8.6f || (Math.abs(z-29)<9.55f && ax<2.1f)) return false;
            for (Point tree:TREES) if (tree.near(-ax,z,.78f)) return false;
            if (Math.abs(ax-14)<2.1 && (Math.abs(z-24)<.86 || Math.abs(z-40)<.86)) return false;
            for (int i=0;i<5;i++) if (Math.hypot(ax-6,z-14-i*8)<.6) return false;
            return true;
        }
        if (ax>9 || z< -29.2f || (Math.abs(Math.abs(z)-10)<.71f && ax>2.32)) return false;
        if (z< -10 && Math.abs(z+20)<.68f && ax>8.85f) return false;
        if (z< -20.6 && z> -25 && x>2.12f && x<8.1f) return false;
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
        if (upstairs || z>10) return null;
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
        if (nearest==null || nearest.distance>12) return null;
        if ((z+10)*(z+10+nearest.distance*dz)<0 && Math.abs(x+dx*(-10-z)/dz)>2.7) return null;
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
