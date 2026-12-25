package dev.vibe.auction;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** An amount as the server prints it. "13.1K" is shortened, so the real amount lies between {@code value} and {@code max}. */
public record Money(double value, double max) {
    private static final String NUMBER = "([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([KMBTkmbt]?)(?![0-9A-Za-z])";
    private static final Pattern PRICE = Pattern.compile("\\$\\s*" + NUMBER);
    private static final Pattern TAX = Pattern.compile("\\(\\+\\s*\\$\\s*" + NUMBER + "\\s*tax\\s*\\)", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLAIN = Pattern.compile("\\$?\\s*" + NUMBER);
    private static final Pattern BALANCE_LINE = Pattern.compile("[^0-9A-Za-z$]*\\$\\s*" + NUMBER + "[^0-9A-Za-z]*");
    private static final Pattern NAMED_BALANCE = Pattern.compile(
            "\\b(?:money|balance|bal|coins|purse)\\b[^0-9]{0,6}?" + NUMBER, Pattern.CASE_INSENSITIVE);
    private static final Pattern LISTED = Pattern.compile("You listed ([0-9,]+) (.+) for \\$", Pattern.CASE_INSENSITIVE);
    private static final Pattern STYLE = Pattern.compile("§.");
    private static final String SUFFIXES = "KMBT";

    /** The first price in a text, or null. */
    public static Money find(String text) { return read(PRICE.matcher(plain(text))); }

    /** The amount in "(+$ 200 tax)", or null. */
    public static Money tax(String text) { return read(TAX.matcher(plain(text))); }

    /** A typed amount such as 10K, 10,000 or $ 1.5m. Null when it is empty or not a number. */
    public static Money parse(String text) {
        var matcher = PLAIN.matcher(plain(text).trim());
        return matcher.matches() ? of(matcher) : null;
    }

    /** The balance in one line of a scoreboard, or null. */
    public static Money balance(String line) {
        String text = plain(line).trim();
        var matcher = BALANCE_LINE.matcher(text);
        return matcher.matches() ? of(matcher) : null;
    }

    /** Scoreboards that write the word out, such as "Balance: 1,204". */
    public static Money namedBalance(String line) { return read(NAMED_BALANCE.matcher(plain(line).replace("$", ""))); }

    /** How many items a "You listed ..." message is about, or 0 for any other message. */
    public static int listed(String message) {
        var matcher = LISTED.matcher(plain(message));
        return matcher.lookingAt() ? Integer.parseInt(matcher.group(1).replace(",", "")) : 0;
    }

    /** Only at the start of the message, so another player can't write it. */
    public static boolean tooManyListings(String message) {
        return plain(message).trim().toLowerCase(Locale.ROOT).startsWith("you have too many listed items");
    }

    /** True when an exact amount would be printed like this one, whether the server rounds or cuts it off. */
    public boolean shows(double exact) { return Math.abs(exact - value) <= max - value + 1e-6; }

    public static String format(double amount) {
        double size = Math.abs(amount);
        int unit = -1;
        while (size >= 1000 && unit < SUFFIXES.length() - 1) {
            size /= 1000;
            unit++;
        }
        String text = unit < 0 ? String.format(Locale.ROOT, "%.0f", size) : String.format(Locale.ROOT, "%.1f", Math.floor(size * 10 + 1e-6) / 10);
        if (text.endsWith(".0")) text = text.substring(0, text.length() - 2);
        return (amount < 0 ? "-$ " : "$ ") + text + (unit < 0 ? "" : SUFFIXES.charAt(unit));
    }

    private static String plain(String text) { return text == null ? "" : STYLE.matcher(text).replaceAll("").replace('\u00a0', ' '); }
    private static Money read(Matcher matcher) { return matcher.find() ? of(matcher) : null; }

    private static Money of(Matcher matcher) {
        String digits = matcher.group(1).replace(",", ""), suffix = matcher.group(2).toUpperCase(Locale.ROOT);
        double number = Double.parseDouble(digits);
        if (suffix.isEmpty()) return new Money(number, number);
        double scale = Math.pow(1000, SUFFIXES.indexOf(suffix) + 1);
        int point = digits.indexOf('.');
        // "10K" can stand for 10.04K, because a trailing zero is left out.
        double step = Math.pow(10, -Math.max(1, point < 0 ? 0 : digits.length() - point - 1));
        return new Money(number * scale, (number + step) * scale);
    }
}
