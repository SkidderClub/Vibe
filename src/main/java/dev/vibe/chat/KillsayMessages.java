package dev.vibe.chat;

public final class KillsayMessages {
    private static final String[] VIBE = {
        "Yo %name%, bro, you should start pasting instead of coding it yourself.",
        "%name%, your next update needs less guessing and more skidding.",
        "%name%, try vibe coding your way out of that one.",
        "%name%, that fight needed another copy and paste.",
        "%name%, your paste is missing a few features.",
        "%name%, did your code come with the comments included?",
        "%name%, time to skid a better strategy.",
        "%name%, the compiler cannot fix that aim."
    };
    private static final String[] DIABLO = {
        "There is a reason why you are losing", "Investing in Diablo is ur best choice",
        "Even my dog is better at the game then you", "I can't imagine being that bad", "Did u forget to use your mouse?",
        "get good get diablo @ intent", "vince is quite literary the most hot man on earth"
    };

    private KillsayMessages() { }

    public static int count(String mode) { return "Diablo".equals(mode) ? DIABLO.length : VIBE.length; }

    public static String message(String mode, int index, String victim) {
        String player = victim == null ? "" : victim.replaceAll("[\\p{Cntrl}]", "");
        String[] list = "Diablo".equals(mode) ? DIABLO : VIBE;
        String message = list[Math.floorMod(index, list.length)];
        return "Diablo".equals(mode) ? message + " " + player : message.replace("%name%", player);
    }
}
