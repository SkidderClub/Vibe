package dev.vibe.ui.server;

import java.util.regex.Pattern;

/** Display-only redaction of the private first label of a LiquidProxy address. */
public final class ServerAddressDisplay {
    private static final Pattern PROXY = Pattern.compile(
            "(?i)^[a-z0-9-]+(\\.(?:[a-z0-9-]+\\.)*liquidproxy\\.net\\.?)(:\\d+)?$");

    private ServerAddressDisplay() { }

    public static String mask(String address) {
        var match = PROXY.matcher(address);
        if (!match.matches()) return address;
        return "****" + match.group(1) + (match.group(2) == null ? "" : match.group(2));
    }
}
