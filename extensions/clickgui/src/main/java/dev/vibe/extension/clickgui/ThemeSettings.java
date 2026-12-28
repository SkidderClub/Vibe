package dev.vibe.extension.clickgui;

import dev.vibe.fabric.module.Modules.Option;
import java.util.List;

/** The colors of PacketV3 and SuizideX, shown in the ClickGUI module while their theme is on. */
final class ThemeSettings {
    final Option suizideDark, suizideColor, suizideFade, packetMode, packetColor, packetFade, packetSpeed;

    ThemeSettings(Option theme) {
        suizideDark = Option.toggle("SuizideX Dark Mode", false).when(() -> theme.value().equals("SuizideX"));
        suizideColor = Option.color("SuizideX Color", "#FF5038").when(() -> theme.value().equals("SuizideX"));
        suizideFade = Option.color("SuizideX Fade Color", "#E91476").when(() -> theme.value().equals("SuizideX"));
        packetMode = Option.choice("Packet Color Mode", "Fade", "Fade", "Static", "Rainbow").when(() -> theme.value().equals("PacketV3"));
        packetColor = Option.color("Packet Color", "#00B9DF").when(() -> packetMode.visible() && !packetMode.value().equals("Rainbow"));
        packetFade = Option.color("Packet Fade Color", "#4149CE").when(() -> packetMode.visible() && packetMode.value().equals("Fade"));
        packetSpeed = Option.decimal("Packet Fade Speed", .6, .1, 3, .1)
                .when(() -> packetMode.visible() && !packetMode.value().equals("Static"));
    }

    List<Option> packet() { return List.of(packetMode, packetColor, packetFade, packetSpeed); }
    List<Option> suizide() { return List.of(suizideDark, suizideColor, suizideFade); }
}
