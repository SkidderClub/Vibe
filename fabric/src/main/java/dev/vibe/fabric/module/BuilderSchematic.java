package dev.vibe.fabric.module;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/** Reading and writing Litematica's compressed NBT, including signed region dimensions. */
public final class BuilderSchematic {
    private static final long MAX_VOLUME = 16_000_000;
    private static final int MAX_BLOCKS = 2_000_000;
    private BuilderSchematic() { }

    public record Design(Map<BlockPos, BlockState> blocks, String name, int auxiliaryEntries) {
        public Design {
            blocks = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(blocks));
        }
    }

    public static Design load(Path file) throws IOException {
        var root = NbtIo.readCompressed(file, NbtAccounter.create(128L * 1024 * 1024));
        int version = root.getIntOr("Version", 0);
        if (version < 1 || version > 7 || !root.contains("Regions"))
            throw new IOException("Unsupported Litematica version: " + version);
        var regions = root.getCompoundOrEmpty("Regions");
        var blocks = new LinkedHashMap<BlockPos, BlockState>();
        long totalVolume = 0;
        int auxiliary = 0;
        for (String regionName : regions.keySet().stream().sorted().toList()) {
            var region = regions.getCompoundOrEmpty(regionName);
            BlockPos origin = vector(region.getCompoundOrEmpty("Position"));
            BlockPos signed = vector(region.getCompoundOrEmpty("Size"));
            int sx = Math.abs(signed.getX()), sy = Math.abs(signed.getY()), sz = Math.abs(signed.getZ());
            long volume = checkedVolume(sx, sy, sz);
            totalVolume += volume;
            if (totalVolume > MAX_VOLUME) throw new IOException("Schematic exceeds the supported volume");
            BlockPos min = origin.offset(Math.min(0, signed.getX() + 1), Math.min(0, signed.getY() + 1),
                    Math.min(0, signed.getZ() + 1));
            var paletteTag = region.getListOrEmpty("BlockStatePalette");
            var palette = new ArrayList<BlockState>(paletteTag.size());
            for (int i = 0; i < paletteTag.size(); i++) {
                var tag = paletteTag.getCompoundOrEmpty(i);
                String blockName = tag.getStringOr("id", tag.getStringOr("Name", ""));
                var id = Identifier.tryParse(blockName);
                if (id == null || BuiltInRegistries.BLOCK.getOptional(id).isEmpty())
                    throw new IOException("Unknown block in " + regionName + ": " + id);
                var nativeTag = new CompoundTag();
                nativeTag.putString("id", id.toString());
                nativeTag.put("properties", tag.getCompound("properties").orElseGet(() -> tag.getCompoundOrEmpty("Properties")));
                palette.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK, nativeTag));
            }
            if (palette.isEmpty()) throw new IOException("Missing palette in " + regionName);
            int bits = bits(palette.size());
            long[] packed = region.getLongArray("BlockStates").orElseThrow(() -> new IOException("Missing BlockStates"));
            if (packed.length < (volume * bits + 63) / 64) throw new IOException("Truncated block data in " + regionName);
            for (int i = 0; i < volume; i++) {
                int id = unpack(packed, i, bits);
                if (id >= palette.size()) throw new IOException("Invalid palette index in " + regionName);
                BlockState state = palette.get(id);
                if (state.isAir()) continue;
                BlockPos pos = min.offset(i % sx, i / (sx * sz), i / sx % sz);
                blocks.put(pos, state);
                if (blocks.size() > MAX_BLOCKS) throw new IOException("Schematic exceeds the supported block count");
            }
            auxiliary += region.getListOrEmpty("TileEntities").size() + region.getListOrEmpty("Entities").size();
        }
        String name = root.getCompoundOrEmpty("Metadata").getStringOr("Name", file.getFileName().toString());
        return new Design(blocks, name, auxiliary);
    }

    public static void save(Path file, Map<BlockPos, BlockState> blocks, String name, String author) throws IOException {
        if (blocks.size() > MAX_BLOCKS) throw new IOException("Too many blocks");
        BlockPos min = minimum(blocks), max = maximum(blocks);
        int sx = max.getX() - min.getX() + 1, sy = max.getY() - min.getY() + 1, sz = max.getZ() - min.getZ() + 1;
        int volume = (int)checkedVolume(sx, sy, sz);
        var palette = new LinkedHashMap<BlockState, Integer>();
        palette.put(Blocks.AIR.defaultBlockState(), 0);
        for (var state : blocks.values()) if (!state.isAir()) palette.computeIfAbsent(state, s -> palette.size());
        int bits = bits(palette.size());
        long[] packed = new long[(int)(((long)volume * bits + 63) / 64)];
        for (var entry : blocks.entrySet()) {
            if (entry.getValue().isAir()) continue;
            BlockPos local = entry.getKey().subtract(min);
            int i = (local.getY() * sz + local.getZ()) * sx + local.getX();
            pack(packed, i, bits, palette.get(entry.getValue()));
        }
        var paletteTag = new ListTag();
        for (var state : palette.keySet()) {
            var tag = NbtUtils.writeBlockState(state);
            // Legacy Litematica readers use Name/Properties; Minecraft 26.4 uses id/properties.
            tag.putString("Name", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
            if (tag.contains("properties")) tag.put("Properties", tag.getCompoundOrEmpty("properties").copy());
            paletteTag.add(tag);
        }
        var region = new CompoundTag();
        region.put("Position", vector(min));
        region.put("Size", vector(new BlockPos(sx, sy, sz)));
        region.put("BlockStatePalette", paletteTag);
        region.putLongArray("BlockStates", packed);
        for (String key : new String[]{"TileEntities", "Entities", "PendingBlockTicks", "PendingFluidTicks"})
            region.put(key, new ListTag());
        var regions = new CompoundTag();
        regions.put("Build", region);
        var meta = new CompoundTag();
        meta.putString("Name", name);
        meta.putString("Author", author);
        meta.putString("Description", "Created with Vibe Builder");
        meta.putLong("TimeCreated", System.currentTimeMillis());
        meta.putLong("TimeModified", System.currentTimeMillis());
        meta.putInt("RegionCount", 1);
        meta.putInt("TotalVolume", volume);
        meta.putInt("TotalBlocks", (int)blocks.values().stream().filter(s -> !s.isAir()).count());
        meta.put("EnclosingSize", vector(new BlockPos(sx, sy, sz)));
        var root = new CompoundTag();
        root.putInt("Version", 7);
        root.putInt("SubVersion", 1);
        root.putInt("MinecraftDataVersion", SharedConstants.getCurrentVersion().dataVersion().version());
        root.put("Metadata", meta);
        root.put("Regions", regions);
        Path target = file.toAbsolutePath().normalize();
        Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(target.getParent(), ".vibe-build-", ".tmp");
        try {
            NbtIo.writeCompressed(root, temp);
            try { Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally { Files.deleteIfExists(temp); }
    }

    private static long checkedVolume(int x, int y, int z) throws IOException {
        if (x <= 0 || y <= 0 || z <= 0 || x > MAX_VOLUME || y > MAX_VOLUME || z > MAX_VOLUME
                || (long)x * y > MAX_VOLUME || (long)x * y * z > MAX_VOLUME)
            throw new IOException("Invalid or oversized schematic dimensions");
        return (long)x * y * z;
    }

    private static int bits(int size) { return Math.max(2, 32 - Integer.numberOfLeadingZeros(size - 1)); }
    private static int unpack(long[] data, int index, int bits) {
        long offset = (long)index * bits;
        int word = (int)(offset >>> 6), shift = (int)(offset & 63);
        long value = data[word] >>> shift;
        if (shift + bits > 64) value |= data[word + 1] << (64 - shift);
        return (int)(value & ((1L << bits) - 1));
    }
    private static void pack(long[] data, int index, int bits, int value) {
        long offset = (long)index * bits;
        int word = (int)(offset >>> 6), shift = (int)(offset & 63);
        data[word] |= (long)value << shift;
        if (shift + bits > 64) data[word + 1] |= (long)value >>> (64 - shift);
    }
    private static CompoundTag vector(BlockPos pos) {
        var tag = new CompoundTag();
        tag.putInt("x", pos.getX()); tag.putInt("y", pos.getY()); tag.putInt("z", pos.getZ());
        return tag;
    }
    private static BlockPos vector(CompoundTag tag) {
        return new BlockPos(tag.getIntOr("x", 0), tag.getIntOr("y", 0), tag.getIntOr("z", 0));
    }
    public static BlockPos minimum(Map<BlockPos, BlockState> blocks) {
        return blocks.isEmpty() ? BlockPos.ZERO : blocks.keySet().stream().reduce((a, b) ->
                new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()))).orElseThrow();
    }
    public static BlockPos maximum(Map<BlockPos, BlockState> blocks) {
        return blocks.isEmpty() ? BlockPos.ZERO : blocks.keySet().stream().reduce((a, b) ->
                new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()))).orElseThrow();
    }

    public static Map<BlockPos, BlockState> transform(Map<BlockPos, BlockState> blocks, String operation) {
        var result = new LinkedHashMap<BlockPos, BlockState>();
        blocks.forEach((p, state) -> {
            int x = p.getX(), y = p.getY(), z = p.getZ();
            switch (operation) {
                case "right" -> result.put(new BlockPos(-z, y, x), state.rotate(Rotation.CLOCKWISE_90));
                case "left" -> result.put(new BlockPos(z, y, -x), state.rotate(Rotation.COUNTERCLOCKWISE_90));
                case "180", "flip" -> result.put(new BlockPos(-x, y, -z), state.rotate(Rotation.CLOCKWISE_180));
                case "mirrorx" -> result.put(new BlockPos(-x, y, z), state.mirror(Mirror.FRONT_BACK));
                case "mirrorz" -> result.put(new BlockPos(x, y, -z), state.mirror(Mirror.LEFT_RIGHT));
                case "mirrory" -> result.put(new BlockPos(x, -y, z), verticalMirror(state));
                default -> throw new IllegalArgumentException("Unknown transform: " + operation);
            }
        });
        return result;
    }

    private static BlockState verticalMirror(BlockState state) {
        for (Property<?> property : state.getProperties()) state = flipProperty(state, property);
        return state;
    }
    private static <T extends Comparable<T>> BlockState flipProperty(BlockState state, Property<T> property) {
        String value = property.getName(state.getValue(property));
        String flipped = switch (value) {
            case "top" -> "bottom"; case "bottom" -> "top";
            case "upper" -> "lower"; case "lower" -> "upper";
            case "up" -> "down"; case "down" -> "up";
            case "floor" -> "ceiling"; case "ceiling" -> "floor";
            default -> value;
        };
        return property.getValue(flipped).map(v -> state.setValue(property, v)).orElse(state);
    }

    public static BlockState parseState(String value) {
        String text = value.strip();
        int start = text.indexOf('[');
        Identifier id = Identifier.tryParse(start < 0 ? text : text.substring(0, start));
        if (id == null) throw new IllegalArgumentException("Invalid block ID");
        var block = BuiltInRegistries.BLOCK.getOptional(id).orElseThrow(() -> new IllegalArgumentException("Unknown block " + id));
        var state = block.defaultBlockState();
        if (start < 0) return state;
        if (!text.endsWith("]")) throw new IllegalArgumentException("Missing closing bracket");
        for (String item : text.substring(start + 1, text.length() - 1).split(",")) {
            String[] pair = item.strip().split("=", 2);
            if (pair.length != 2) throw new IllegalArgumentException("Expected property=value");
            var property = block.getStateDefinition().getProperty(pair[0].strip());
            if (property == null) throw new IllegalArgumentException("Unknown property " + pair[0]);
            state = setProperty(state, property, pair[1].strip());
        }
        return state;
    }
    private static <T extends Comparable<T>> BlockState setProperty(BlockState state, Property<T> property, String value) {
        return state.setValue(property, property.getValue(value).orElseThrow(() -> new IllegalArgumentException("Invalid " + property.getName() + ": " + value)));
    }
}
