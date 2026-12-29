package dev.vibe.fabric.module;

import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;

/** Parses the German GommeHD SkyWars card, whether it arrives as one message or several. */
final class SkyWarsStatsReply {
    enum Period {
        MONTHLY("stats", "30 Tage"), ALL_TIME("statsall", "insgesamt");

        final String command, header;
        Period(String command, String header) { this.command = command; this.header = header; }
    }

    record Stats(int rank, double kd, double winRate) {
        boolean valid() {
            return rank >= 0 && Double.isFinite(kd) && kd >= 0 && winRate >= 0 && winRate <= 100;
        }
    }

    enum State { UNRELATED, PART, COMPLETE, HIDDEN, NICKED, UNSUPPORTED }
    enum Announcement { NONE, SKYWARS, STATS_AVAILABLE }
    record Result(State state, boolean hide) { }

    static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final Pattern HEADER = Pattern.compile(
            "(?i)^[-=─ ]*Statistiken von ([A-Za-z0-9_]{1,16}) *\\(([^)]+)\\)[-=─ ]*$");
    private static final Pattern HIDDEN = Pattern.compile(
            "(?i)^\\[SkyWars\\] Die Statistiken von diesem Spieler sind versteckt[.!]?$");
    private static final Pattern SEPARATOR = Pattern.compile("[-=─━]{3,}");
    private static final Pattern INTEGER = Pattern.compile("\\d+|\\d{1,3}(?:[., ]\\d{3})+");
    private static final Pattern DECIMAL = Pattern.compile("\\d+(?:[.,]\\d+)?");
    private static final String[] FIELDS = {"Position im Ranking", "Punkte", "Kills", "Deaths", "K/D",
            "Gespielte Spiele", "Gewonnene Spiele", "Siegesquote"};

    private final String username;
    private final Period period;
    private int field = -1;
    private int rank;
    private double kd;
    private boolean negativeRank, hasCounts;
    private Stats stats;

    SkyWarsStatsReply(String username, Period period) {
        this.username = username;
        this.period = period;
    }

    Stats stats() { return stats; }

    Result accept(String message) {
        State state = State.UNRELATED;
        boolean otherText = false;
        String[] lines = plain(message).split("\\R");
        for (String raw : lines) {
            String line = raw.strip();
            if (line.isEmpty() || SEPARATOR.matcher(line).matches()) continue;
            State next = acceptLine(line);
            if (next == State.UNSUPPORTED) return new Result(next, false);
            if (next == State.UNRELATED) {
                // A different field in the same card is a format change. A separate chat line can interleave.
                if (state == State.PART && field >= 0) return new Result(State.UNSUPPORTED, false);
                otherText = true;
            } else {
                state = next;
            }
        }
        return new Result(state, state != State.UNRELATED && !otherText);
    }

    private State acceptLine(String line) {
        if (HIDDEN.matcher(line).matches() && field < 0) return State.HIDDEN;
        String body = line.startsWith("[SkyWars] ") ? line.substring(10) : line;
        var header = HEADER.matcher(body);
        if (header.matches()) {
            if (!header.group(1).equalsIgnoreCase(username) || field >= 0) return State.UNRELATED;
            String window = header.group(2).strip();
            if (!window.equalsIgnoreCase(period.header)) {
                return window.equalsIgnoreCase(Period.MONTHLY.header) || window.equalsIgnoreCase(Period.ALL_TIME.header)
                        ? State.UNRELATED : State.UNSUPPORTED;
            }
            field = 0;
            return State.PART;
        }
        if (field < 0 || field >= FIELDS.length) return State.UNRELATED;
        int separator = body.indexOf(':');
        if (separator < 0) return State.UNRELATED;
        String label = body.substring(0, separator).strip();
        if (!FIELDS[field].equalsIgnoreCase(label)) {
            for (String known : FIELDS) if (known.equalsIgnoreCase(label)) return State.UNSUPPORTED;
            return State.UNRELATED;
        }
        String value = body.substring(separator + 1).strip();
        try {
            switch (field++) {
                case 0 -> {
                    negativeRank = value.equals("-1");
                    rank = negativeRank || value.matches("[-–—]+") ? 0 : integer(value);
                }
                case 4 -> kd = decimal(value);
                case 7 -> {
                    if (!value.endsWith("%")) return State.UNSUPPORTED;
                    double winRate = decimal(value.substring(0, value.length() - 1).strip());
                    // SkyWars replies with rank -1 and an otherwise empty card for nicked names.
                    if (negativeRank && !hasCounts && kd == 0 && winRate == 0) return State.NICKED;
                    stats = new Stats(rank, kd, winRate);
                    return stats.valid() ? State.COMPLETE : State.UNSUPPORTED;
                }
                default -> hasCounts |= integer(value) != 0;
            }
        } catch (NumberFormatException invalid) {
            return State.UNSUPPORTED;
        }
        return State.PART;
    }

    static boolean separator(String message) { return SEPARATOR.matcher(plain(message).strip()).matches(); }

    static Announcement announcement(String message) {
        String text = plain(message).strip();
        if (!text.startsWith("[SkyWars] ")) return Announcement.NONE;
        String content = text.substring(10);
        if (content.startsWith("Mit /stats und /level kannst du")) return Announcement.STATS_AVAILABLE;
        if (content.startsWith("Map: ") || content.startsWith("Spieler online: ")
                || content.startsWith("Es wird noch auf ") || content.startsWith("Die Runde beginnt ")
                || content.startsWith("Die Aufbauphase beginnt")) return Announcement.SKYWARS;
        return Announcement.NONE;
    }

    private static String plain(String message) {
        return ChatFormatting.stripFormatting(message).replace('\u00a0', ' ').replace('\u202f', ' ');
    }

    private static int integer(String value) {
        if (!INTEGER.matcher(value).matches()) throw new NumberFormatException();
        return Integer.parseInt(value.replace(".", "").replace(",", "").replace(" ", ""));
    }

    private static double decimal(String value) {
        if (!DECIMAL.matcher(value).matches()) throw new NumberFormatException();
        return Double.parseDouble(value.replace(',', '.'));
    }
}
