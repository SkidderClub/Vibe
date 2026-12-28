package dev.vibe.fabric.extension;

import java.util.List;

/** A dot-prefixed chat command. It never leaves the client. */
public interface ChatCommand {
    /** The names with their dot. The first one is shown in the help. */
    List<String> names();

    /** The line shown by .help, without the command itself. */
    String help();

    /** @param parts the message split at spaces, with the command first */
    void run(String[] parts, String message);

    /** Complete lines for the text typed so far. */
    default List<String> suggestions(String[] parts, String input) { return List.of(); }
}
