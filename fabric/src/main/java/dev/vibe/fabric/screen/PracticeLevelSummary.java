package dev.vibe.fabric.screen;

import com.mojang.serialization.Dynamic;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.storage.LevelSummary;
import net.minecraft.world.level.storage.LevelVersion;

/** A selectable world-list entry for Vibe's separately managed local server. */
public final class PracticeLevelSummary extends LevelSummary {
    public PracticeLevelSummary() {
        super(new LevelSettings(PracticeServer.NAME + " (Grim)", GameType.SURVIVAL,
                LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT),
                version(), "Grim Practice Server", false, false, false, false, null);
    }

    private static LevelVersion version() {
        var data = new CompoundTag();
        data.put("Version", new CompoundTag());
        data.putLong("LastPlayed", -1);
        return LevelVersion.parse(new Dynamic<>(NbtOps.INSTANCE, data));
    }

    @Override public Component getInfo() { return Component.literal("Local GrimAC server with module test areas"); }
    @Override public boolean isCompatible() { return true; }
    @Override public boolean isDisabled() { return false; }
    @Override public boolean primaryActionActive() { return true; }
    @Override public Component primaryActionMessage() { return PLAY_WORLD; }
    @Override public boolean canEdit() { return false; }
    @Override public boolean canRecreate() { return false; }
    @Override public boolean canDelete() { return false; }
    @Override public boolean canUpload() { return false; }
}
