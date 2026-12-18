package dev.vibe.inventory;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;

/** Legacy inventory assignments without the Minecraft item dependencies. */
public final class InventorySlots<T extends Enum<T>> {
    // Keep the entire Legacy bin (40..63) stable in saved layouts.
    public static final int OFFHAND = 64;
    private static boolean bin(int slot) { return slot >= 40 && slot < OFFHAND; }
    public static final String MUSIC_RULE_VERSION = "music-rules=1;";
    private final Map<Integer, T> entries = new LinkedHashMap<>();
    private final Predicate<T> repeatable;

    public InventorySlots(Predicate<T> repeatable) { this.repeatable = repeatable; }

    public static <T extends Enum<T>> InventorySlots<T> decode(String encoded, Class<T> type, Predicate<T> repeatable) {
        InventorySlots<T> layout = new InventorySlots<>(repeatable);
        if (encoded == null || encoded.trim().isEmpty()) return layout;
        for (String token : encoded.split(";")) {
            String[] pair = token.split("=", 2);
            if (pair.length != 2) continue;
            try {
                int slot = Integer.parseInt(pair[0]);
                if (slot >= 0 && slot <= OFFHAND) layout.entries.put(slot, Enum.valueOf(type, pair[1]));
            } catch (IllegalArgumentException ignored) { }
        }
        return layout;
    }

    public String encode() {
        StringBuilder result = new StringBuilder();
        for (Map.Entry<Integer, T> entry : entries.entrySet()) {
            if (result.length() > 0) result.append(';');
            result.append(entry.getKey()).append('=').append(entry.getValue().name());
        }
        return result.toString();
    }

    public T get(int slot) { return entries.get(slot); }

    public void set(int slot, T type) {
        if (slot < 0 || slot > OFFHAND) return;
        if (type == null) entries.remove(slot);
        else {
            Iterator<Map.Entry<Integer, T>> iterator = entries.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<Integer, T> entry = iterator.next();
                if (entry.getKey() != slot && entry.getValue() == type
                        && (!repeatable.test(type) || bin(slot) || bin(entry.getKey()))) iterator.remove();
            }
            entries.put(slot, type);
        }
        normalizeBin();
    }

    public boolean isAssigned(T type) { return type != null && entries.containsValue(type); }

    public boolean isDropType(T type) {
        return matchesDropRule(rule -> rule == type);
    }

    public boolean matchesDropRule(Predicate<T> matches) {
        for (Map.Entry<Integer, T> entry : entries.entrySet())
            if (bin(entry.getKey()) && matches.test(entry.getValue())) return true;
        return false;
    }

    public Map<Integer, T> assignments() { return new LinkedHashMap<>(entries); }

    public boolean hasRule(int containerSlot, T type) {
        for (Map.Entry<Integer, T> entry : entries.entrySet())
            if (entry.getValue() == type && toContainerSlot(entry.getKey()) == containerSlot) return true;
        return false;
    }

    public int getDropBinSize() {
        int count = 0;
        for (int slot : entries.keySet()) if (bin(slot)) count++;
        return Math.min(24, count + 1);
    }

    private void normalizeBin() {
        ArrayList<T> types = new ArrayList<>();
        for (int slot = 40; slot <= 63; slot++) {
            T type = entries.remove(slot);
            if (type != null) types.add(type);
        }
        for (int index = 0; index < types.size() && index < 24; index++) entries.put(40 + index, types.get(index));
    }

    public static int toContainerSlot(int slot) {
        if (slot == OFFHAND) return 45;
        if (slot >= 0 && slot <= 8) return slot + 36;
        if (slot >= 9 && slot <= 35) return slot;
        if (slot >= 36 && slot <= 39) return slot - 31;
        return -1;
    }

    public static int fromContainerSlot(int slot) {
        if (slot == 45) return OFFHAND;
        if (slot >= 36 && slot <= 44) return slot - 36;
        if (slot >= 9 && slot <= 35) return slot;
        if (slot >= 5 && slot <= 8) return slot + 31;
        return -1;
    }
}
