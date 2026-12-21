package dev.vibe.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashMap;
import java.util.Map;

/** Maps Legacy's LWJGL 2 scan codes to their matching Minecraft key names. */
public final class LegacyKeys {
    private static final Map<Integer, String> NAMES = new HashMap<>();
    static {
        add(1, "escape 1 2 3 4 5 6 7 8 9 0 minus equal backspace tab");
        add(16, "q w e r t y u i o p left.bracket right.bracket enter left.control");
        add(30, "a s d f g h j k l semicolon apostrophe grave.accent left.shift backslash");
        add(44, "z x c v b n m comma period slash right.shift keypad.multiply left.alt space caps.lock");
        add(59, "f1 f2 f3 f4 f5 f6 f7 f8 f9 f10 num.lock scroll.lock");
        add(71, "keypad.7 keypad.8 keypad.9 keypad.subtract keypad.4 keypad.5 keypad.6 keypad.add keypad.1 keypad.2 keypad.3 keypad.0 keypad.period");
        add(87, "f11 f12");
        add(100, "f13 f14 f15 f16 f17 f18");
        add(113, "f19");
        add(141, "keypad.equal");
        add(156, "keypad.enter right.control");
        add(179, "keypad.comma");
        add(181, "keypad.divide");
        add(183, "print.screen right.alt");
        add(197, "pause");
        add(199, "home up page.up");
        add(203, "left");
        add(205, "right");
        add(207, "end down page.down insert delete");
        add(219, "left.win right.win menu");
    }

    private LegacyKeys() { }

    private static void add(int first, String names) {
        for (String name : names.split(" ")) NAMES.put(first++, name);
    }

    static InputConstants.Key key(int value) {
        if (value == 0) return InputConstants.UNKNOWN;
        if (value >= -100 && value <= -93) return InputConstants.Type.MOUSE.getOrCreate(value + 100);
        String name = NAMES.get(value);
        return name == null ? null : InputConstants.getKey("key.keyboard." + name);
    }

    public static int code(int key) {
        for (int legacy : NAMES.keySet()) {
            InputConstants.Key mapped = key(legacy);
            if (mapped != null && mapped.getValue() == key) return legacy;
        }
        return 0;
    }

    public static String label(int legacy) {
        InputConstants.Key mapped = key(legacy);
        return mapped == null || legacy == 0 ? "Unbound" : mapped.getDisplayName().getString();
    }
}
