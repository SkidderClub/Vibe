package dev.vibe.fabric.render;

import dev.vibe.fabric.module.BaseFinderModule;
import dev.vibe.fabric.module.BaseFinderModule.Indicator;
import dev.vibe.fabric.module.BlockPalette;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Surveys only loaded sections, with a fixed amount of work per client tick. */
final class BaseFinder {
    private static final int MARKERS_PER_SECTION = 192;
    private static final int CRYSTALS_PER_SECTION = 512;
    private final BaseFinderModule options;
    private final BlockPalette palette = new BlockPalette();
    private final Map<Section, Samples> samples = new HashMap<>();
    private final Map<BlockPos, Change> changes = new LinkedHashMap<>();
    private final ArrayDeque<Section> queue = new ArrayDeque<>();
    private Map<Block, Indicator> selected = Map.of();
    private List<Marker> visible = List.of();
    private List<Geode> geodes = List.of();
    private ClientLevel world;
    private String selection = null;
    private Section origin;
    private int range, height, refresh;

    BaseFinder(BaseFinderModule options) { this.options = options; }

    private record Section(int x, int y, int z) {
        static Section at(BlockPos pos) { return new Section(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4); }
        double distance(BlockPos pos) { return pos.distToCenterSqr(x * 16 + 7.5, y * 16 + 7.5, z * 16 + 7.5); }
    }

    record Marker(BlockPos pos, Block block, Indicator indicator) { }
    private record Crystal(BlockPos pos, boolean mature) { }
    private record Samples(List<Marker> markers, List<Crystal> crystals) { }
    private record Change(boolean placed, long time) { }
    record Geode(AABB bounds, int mature, int total) { }
    private record LabelBounds(double x, double y, double halfWidth, double halfHeight) {
        boolean overlaps(LabelBounds other) {
            return Math.abs(x - other.x) < halfWidth + other.halfWidth
                    && Math.abs(y - other.y) < halfHeight + other.halfHeight;
        }
    }

    List<Marker> markers() { return visible; }
    List<Geode> geodes() { return geodes; }
    boolean observedChange(BlockPos pos) { return changes.containsKey(pos); }

    void tick(Minecraft client) {
        if (world != client.level || !options.module.active() || client.player == null) {
            clear();
            world = client.level;
            if (!options.module.active() || world == null || client.player == null) return;
        }
        BlockPos center = client.player.blockPosition();
        if (options.enabled(Indicator.ACTIVITY)) {
            long cutoff = System.currentTimeMillis() - options.activityLifetime.number() * 1000L;
            changes.entrySet().removeIf(entry -> entry.getValue().time < cutoff
                    || !inRange(entry.getKey(), center) || !world.hasChunkAt(entry.getKey()));
        } else changes.clear();
        String key = options.selectionKey() + "\n" + options.exposedOnly.value();
        if (!key.equals(selection)) {
            selection = key;
            selected = options.selectedBlocks();
            samples.clear();
            visible = List.of();
            geodes = List.of();
            origin = null;
        }
        if (origin == null || !origin.equals(Section.at(center)) || range != options.range.number()
                || height != options.height.number() || queue.isEmpty()) {
            schedule(center);
        }
        for (int i = 0; i < options.scanBudget.number() && !queue.isEmpty(); i++) {
            Section section = queue.removeFirst();
            Samples result = scan(section);
            if (result.markers.isEmpty() && result.crystals.isEmpty()) samples.remove(section);
            else samples.put(section, result);
        }
        if (++refresh >= 5 || queue.isEmpty()) {
            refresh = 0;
            publish(center);
        }
    }

    private void clear() {
        origin = null;
        selection = null;
        queue.clear();
        samples.clear();
        changes.clear();
        visible = List.of();
        geodes = List.of();
        refresh = 0;
    }

    void changed(ClientLevel level, BlockPos pos, BlockState before, BlockState after) {
        if (level != world || !options.module.active() || !options.enabled(Indicator.ACTIVITY)
                || before.isAir() == after.isAir()) return;
        var player = Minecraft.getInstance().player;
        if (player == null || !inRange(pos, player.blockPosition())
                || !before.getFluidState().isEmpty() || !after.getFluidState().isEmpty()) return;
        changes.remove(pos);
        changes.put(pos.immutable(), new Change(!after.isAir(), System.currentTimeMillis()));
        while (changes.size() > 256) changes.remove(changes.keySet().iterator().next());
    }

    boolean utilityEntity(Entity entity) {
        String path = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
        return options.utilityEntities.selected("Villagers") && path.equals("villager")
                || options.utilityEntities.selected("Armor stands") && path.equals("armor_stand")
                || options.utilityEntities.selected("Item frames") && path.endsWith("item_frame")
                || options.utilityEntities.selected("Minecarts") && path.endsWith("minecart")
                || options.utilityEntities.selected("Tamed animals") && entity instanceof TamableAnimal animal && animal.isTame();
    }

    private void schedule(BlockPos center) {
        origin = Section.at(center);
        range = options.range.number();
        height = options.height.number();
        var sections = new ArrayList<Section>();
        int bottom = Math.max(world.getMinSectionY(), (center.getY() - height) >> 4);
        int top = Math.min(world.getMaxSectionY(), (center.getY() + height) >> 4);
        for (int x = (center.getX() - range) >> 4; x <= (center.getX() + range) >> 4; x++) {
            for (int z = (center.getZ() - range) >> 4; z <= (center.getZ() + range) >> 4; z++) {
                if (world.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) == null) continue;
                for (int y = bottom; y <= top; y++) sections.add(new Section(x, y, z));
            }
        }
        sections.sort(Comparator.comparingDouble(s -> s.distance(center)));
        samples.keySet().retainAll(new java.util.HashSet<>(sections));
        queue.clear();
        queue.addAll(sections);
    }

    private Samples scan(Section key) {
        var chunk = world.getChunkSource().getChunk(key.x, key.z, ChunkStatus.FULL, false);
        if (chunk == null) return new Samples(List.of(), List.of());
        int index = world.getSectionIndexFromSectionY(key.y);
        if (index < 0 || index >= chunk.getSections().length) return new Samples(List.of(), List.of());
        var section = chunk.getSection(index);
        boolean checkGeodes = options.enabled(Indicator.GEODES);
        if (section.hasOnlyAir() || !section.maybeHas(state -> selected.containsKey(state.getBlock())
                || checkGeodes && isCrystal(state))) return new Samples(List.of(), List.of());

        var markers = new ArrayList<Marker>();
        var crystals = new ArrayList<Crystal>();
        var pos = new BlockPos.MutableBlockPos();
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            BlockState state = section.getBlockState(x, y, z);
            Indicator indicator = selected.get(state.getBlock());
            boolean crystal = checkGeodes && isCrystal(state) && crystals.size() < CRYSTALS_PER_SECTION;
            boolean marker = indicator != null && markers.size() < MARKERS_PER_SECTION;
            if (!crystal && !marker) continue;
            pos.set(key.x * 16 + x, key.y * 16 + y, key.z * 16 + z);
            if (marker && (!options.exposedOnly.on() || NearbyShapes.exposedToAir(world, pos)))
                markers.add(new Marker(pos.immutable(), state.getBlock(), indicator));
            if (crystal && attachedToBudding(pos, state))
                crystals.add(new Crystal(pos.immutable(), state.is(Blocks.AMETHYST_CLUSTER)));
        }
        return new Samples(markers, crystals);
    }

    private static boolean isCrystal(BlockState state) {
        return state.is(Blocks.AMETHYST_CLUSTER) || state.is(Blocks.LARGE_AMETHYST_BUD)
                || state.is(Blocks.MEDIUM_AMETHYST_BUD) || state.is(Blocks.SMALL_AMETHYST_BUD);
    }

    private boolean attachedToBudding(BlockPos pos, BlockState state) {
        var support = pos.relative(state.getValue(BlockStateProperties.FACING).getOpposite());
        return world.hasChunkAt(support) && world.getBlockState(support).is(Blocks.BUDDING_AMETHYST);
    }

    private boolean inRange(BlockPos pos, BlockPos center) {
        long x = pos.getX() - center.getX(), z = pos.getZ() - center.getZ();
        return x * x + z * z <= (long) range * range && Math.abs(pos.getY() - center.getY()) <= height;
    }

    private void publish(BlockPos center) {
        samples.keySet().removeIf(section -> world.getChunkSource().getChunk(section.x, section.z, ChunkStatus.FULL, false) == null);
        visible = nearest(samples.values().stream().flatMap(s -> s.markers.stream()),
                Marker::pos, center, options.maxHighlights.number());
        if (!options.enabled(Indicator.GEODES)) {
            geodes = List.of();
            return;
        }
        var crystals = nearest(samples.values().stream().flatMap(s -> s.crystals.stream()),
                Crystal::pos, center, 4096);
        geodes = matureGeodes(crystals);
    }

    private <T> List<T> nearest(Stream<T> candidates, Function<T, BlockPos> position, BlockPos center, int limit) {
        Comparator<T> byDistance = Comparator.comparingDouble(candidate -> position.apply(candidate).distSqr(center));
        var closest = new PriorityQueue<T>(limit, byDistance.reversed());
        candidates.forEach(candidate -> {
            if (!inRange(position.apply(candidate), center)) return;
            if (closest.size() < limit) closest.add(candidate);
            else if (byDistance.compare(candidate, closest.peek()) < 0) {
                closest.poll();
                closest.add(candidate);
            }
        });
        return closest.stream().sorted(byDistance).toList();
    }

    private List<Geode> matureGeodes(List<Crystal> crystals) {
        // Grow a local group around each crystal and recenter it before counting.
        // Only crystals attached to budding amethyst count toward the maturity ratio.
        var remaining = new ArrayList<>(crystals);
        var result = new ArrayList<Geode>();
        double radiusSquared = Math.pow(options.geodeRadius.number(), 2);
        while (!remaining.isEmpty() && result.size() < 32) {
            BlockPos seed = remaining.getFirst().pos;
            var nearby = remaining.stream().filter(c -> c.pos.distSqr(seed) <= radiusSquared).toList();
            double x = 0, y = 0, z = 0;
            for (Crystal crystal : nearby) {
                x += crystal.pos.getX() + .5;
                y += crystal.pos.getY() + .5;
                z += crystal.pos.getZ() + .5;
            }
            Vec3 center = new Vec3(x / nearby.size(), y / nearby.size(), z / nearby.size());
            var group = new ArrayList<Crystal>();
            remaining.removeIf(crystal -> {
                if (crystal.pos.distToCenterSqr(center.x, center.y, center.z) > radiusSquared) return false;
                group.add(crystal);
                return true;
            });
            // Guarantee progress even for a sparse group on the edge of the survey.
            if (group.isEmpty()) { remaining.removeFirst(); continue; }
            int mature = (int)group.stream().filter(Crystal::mature).count();
            if (mature < options.geodeMature.number() || mature * 100 < group.size() * options.geodeRatio.number()) continue;
            AABB bounds = new AABB(group.getFirst().pos);
            for (Crystal crystal : group) bounds = bounds.minmax(new AABB(crystal.pos));
            result.add(new Geode(bounds.inflate(.15), mature, group.size()));
        }
        return List.copyOf(result);
    }

    void draw(Minecraft client) {
        if (world != client.level || !options.module.active()) return;
        var camera = client.gameRenderer.mainCamera();
        Vec3 origin = camera.position().add(new Vec3(new org.joml.Vector3f(0, 0, -.15f).rotate(camera.rotation())));
        var labelBounds = new ArrayList<LabelBounds>();
        var defaults = BlockPalette.defaults(options.paint);
        var rules = palette.rules(options.blockStyles.value());
        int labelCount = 0;
        for (Marker marker : markers()) {
            if (!inRange(marker.pos, client.player.blockPosition()) || !world.hasChunkAt(marker.pos)) continue;
            var state = world.getBlockState(marker.pos);
            if (!state.is(marker.block) || options.exposedOnly.on() && !NearbyShapes.exposedToAir(world, marker.pos)) continue;
            var id = BuiltInRegistries.BLOCK.getKey(marker.block);
            var rule = rules.getOrDefault(id, defaults);
            int color = options.color(marker.indicator);
            if (marker.indicator == Indicator.CUSTOM && options.natural.on())
                color = BlockPalette.natural(id, state.getMapColor(world, marker.pos).col);
            Vec3 center = Vec3.atCenterOf(marker.pos);
            drawBox(new AABB(marker.pos), rule, color);
            if (options.tracers.on() || rule.tracer().enabled())
                draw(Gizmos.line(origin, center, rule.tracer().enabled() ? rule.tracer().argb(color) : 0xff000000 | color, rule.width()));
            if (options.labels.on() && labelCount < options.maxLabels.number()
                    && label(camera, labelBounds, marker.block.getName().getString(), center.add(0, .7, 0), color))
                labelCount++;
        }
        if (options.enabled(Indicator.GEODES)) for (Geode geode : geodes()) {
            Vec3 center = geode.bounds.getCenter();
            if (!inRange(BlockPos.containing(center), client.player.blockPosition()) || !world.hasChunkAt(BlockPos.containing(center))) continue;
            int color = options.color(Indicator.GEODES);
            drawBox(geode.bounds, defaults, color);
            if (options.tracers.on()) draw(Gizmos.line(origin, center, color, options.paint.width.number()));
            if (options.labels.on()) label(camera, labelBounds, "Mature geode " + geode.mature + "/" + geode.total,
                    new Vec3(center.x, geode.bounds.maxY + .4, center.z), color);
        }
        int extra = 0;
        if (options.enabled(Indicator.ENTITIES)) for (Entity entity : world.entitiesForRendering()) {
            if (extra >= 48) break;
            if (!entity.isAlive() || !inRange(entity.blockPosition(), client.player.blockPosition()) || !utilityEntity(entity)) continue;
            extra++;
            AABB bounds = entity.getBoundingBox();
            hint(bounds, entity.getType().getDescription().getString(), options.color(Indicator.ENTITIES),
                    origin, defaults, camera, labelBounds);
        }
        if (options.enabled(Indicator.ACTIVITY)) for (var entry : changes.entrySet()) {
            if (extra++ >= 64) break;
            hint(new AABB(entry.getKey()), entry.getValue().placed ? "Block placed" : "Block removed",
                    options.color(Indicator.ACTIVITY), origin, defaults, camera, labelBounds);
        }
    }

    private void hint(AABB bounds, String text, int color, Vec3 origin, BlockPalette.Rule rule,
                      Camera camera, List<LabelBounds> occupied) {
        drawBox(bounds, rule, color);
        Vec3 center = bounds.getCenter();
        if (options.tracers.on()) draw(Gizmos.line(origin, center, color, rule.width()));
        if (options.labels.on()) label(camera, occupied, text, new Vec3(center.x, bounds.maxY + .4, center.z), color);
    }

    /** Keep nearby text from covering other labels while letting distant text stay readable. */
    private boolean label(Camera camera, List<LabelBounds> occupied, String text, Vec3 at, int color) {
        Vec3 offset = at.subtract(camera.position());
        var vector = new org.joml.Vector3f((float)offset.x, (float)offset.y, (float)offset.z);
        float depth = camera.forwardVector().dot(vector);
        if (depth <= .1f) return false;
        float scale = Math.clamp(depth * .095f, .22f, 1.4f);
        var font = Minecraft.getInstance().font;
        double pixel = scale / (16 * depth);
        var bounds = new LabelBounds(camera.leftVector().dot(vector) / depth, camera.upVector().dot(vector) / depth,
                (font.width(text) + 5) * pixel / 2, (font.lineHeight + 4) * pixel / 2);
        if (occupied.stream().anyMatch(bounds::overlaps)) return false;
        occupied.add(bounds);
        draw(Gizmos.billboardText(text, at, TextGizmo.Style.forColorAndCentered(0xff000000 | color).withScale(scale)));
        return true;
    }

    private void drawBox(AABB bounds, BlockPalette.Rule rule, int color) {
        var edge = rule.outline();
        var fill = rule.fill();
        if (!edge.enabled() && !fill.enabled()) return;
        var style = !edge.enabled() ? GizmoStyle.fill(fill.argb(color))
                : !fill.enabled() ? GizmoStyle.stroke(edge.argb(color), rule.width())
                : GizmoStyle.strokeAndFill(edge.argb(color), rule.width(), fill.argb(color));
        draw(Gizmos.cuboid(bounds, style));
    }

    private void draw(GizmoProperties properties) {
        if (options.paint.throughWalls.on()) properties.setAlwaysOnTop();
    }
}
