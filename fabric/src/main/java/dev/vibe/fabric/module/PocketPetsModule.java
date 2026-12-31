package dev.vibe.fabric.module;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.vibe.fabric.VibeFabric;
import dev.vibe.fabric.companion.CompanionFollower;
import dev.vibe.setting.*;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.PigVariants;
import net.minecraft.world.entity.animal.wolf.WolfSoundVariants;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PocketPetsModule {
    private static final Identifier TAME_WOLF = Identifier.withDefaultNamespace("textures/entity/wolf/wolf_tame.png");
    private final java.util.List<Modules.Option> options = new java.util.ArrayList<>();
    private <T extends Setting<?>> T addSetting(T setting) {
        options.add(Modules.Option.legacy(setting));
        return setting;
    }
    public static final String GHOST = "Ghost", DUCK = "Rubber Duck", ANTON = "Anton the Dog", CARL = "Carl the Baby Pig";
    // The label is the one the old single choice was saved under, so existing configs keep their pet.
    public final MultiSelectSetting pet=addSetting(new MultiSelectSetting("Pet",List.of(GHOST,DUCK,ANTON,CARL),List.of(GHOST)));
    public final NumberSetting distance=addSetting(new NumberSetting("Follow Distance",1.4,.7,3,.1));
    public final NumberSetting speed=addSetting(new NumberSetting("Follow Speed",1,.5,1.5,.05));
    public final NumberSetting size=addSetting(new NumberSetting("Size",.65,.35,1.2,.05));
    public final BooleanSetting perch=addSetting(new BooleanSetting("Perch While Idle",false));
    public final ColorSetting ghostColor=addSetting(new ColorSetting("Ghost Color",0xFFDFE9F7,()->pet.isSelected(GHOST)));
    public final ColorSetting duckColor=addSetting(new ColorSetting("Duck Color",0xFFFFD254,()->pet.isSelected(DUCK)));
    public final BooleanSetting names=addSetting(new BooleanSetting("Name Tags",true,()->pet.isSelected(ANTON)||pet.isSelected(CARL)));
    private final Map<String,Pet> pets = new LinkedHashMap<>();

    public final Modules.Module module = Modules.toggle("Pocket Pets", "Meme",
            "A ghost, a rubber duck, Anton the dog on a leash and Carl the baby pig follow you and take a hit", false, options.toArray(Modules.Option[]::new));
    /** Sideways and backwards offsets, so that a group walks as a loose fan behind the player. */
    private static final double[][] FORMATION = {{.4, 0}, {-1.1, .3}, {1.6, .9}, {-.3, 1.5}};

    public static final class Pet {
        public final CompanionFollower follower = new CompanionFollower();
        private Vec3 perched;
        private int still;
    }

    public Map<String, Pet> active() { return pets; }

    public void tick(Minecraft client) {
        var p = client.player;
        var level = client.level;
        if (!module.active() || p == null || level == null) {
            pets.clear();
            return;
        }
        // Cedric borrows the pet he rides.
        var girlfriend = VibeFabric.MODULES.girlfriend;
        pets.keySet().removeIf(name -> !pet.isSelected(name) || girlfriend.rides(name));
        for (String name : pet.getOptions()) if (pet.isSelected(name) && !girlfriend.rides(name)) pets.computeIfAbsent(name, key -> new Pet());
        var group = new java.util.ArrayList<>(girlfriend.followers());
        pets.values().forEach(value -> group.add(value.follower));
        int slot = 0, shoulder = 0;
        for (var entry : pets.entrySet()) {
            var value = entry.getValue();
            var follower = value.follower;
            double[] place = FORMATION[slot++];
            boolean animal = animal(entry.getKey());
            double s = size.getDouble();
            double back = distance.getDouble() + place[1];
            follower.tick(level, p, back, place[0], speed.getDouble(), animal ? .5 * animalScale() : .45 * s,
                    animal ? height(entry.getKey()) : .5 * s, group, null);
            value.still = follower.walkAmount < .05F ? value.still + 1 : 0;
            value.perched = null;
            if (animal || shoulder > 1 || !perch.isEnabled() || VibeFabric.MODULES.meme.idleSeconds() <= 5
                    || !p.onGround() || p.isShiftKeyDown()) continue;
            double a = Math.toRadians(p.yBodyRot), side = shoulder++ == 0 ? .38 : -.38;
            Vec3 at = p.position().add(Math.cos(a) * side, 1.38, Math.sin(a) * side);
            AABB box = new AABB(at, at.add(0, .5 * s, 0)).inflate(.18 * s, 0, .18 * s);
            if (level.hasChunkAt(BlockPos.containing(at)) && !level.getBlockCollisions(p, box).iterator().hasNext()) value.perched = at;
        }
    }

    /** A pet that Cedric gets off or on keeps its place. */
    void put(String name, CompanionFollower at) {
        if (!module.active() || !pet.isSelected(name)) return;
        var value = new Pet();
        value.follower.copy(at);
        pets.put(name, value);
    }

    /** The pets a player can reach, for GirlfriendModule.hit. */
    void targets(java.util.function.BiConsumer<CompanionFollower, Runnable> add) {
        if (module.active()) pets.forEach((name, value) -> { if (value.perched == null) add.accept(value.follower, () -> cry(name, value.follower)); });
    }

    static void cry(String name, CompanionFollower at) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        SoundEvent sound = switch (name) {
            case ANTON -> SoundEvents.WOLF_SOUNDS.get(WolfSoundVariants.SoundSet.CLASSIC).adultSounds().hurtSound().map(Holder::value).orElse(SoundEvents.ALLAY_HURT);
            case CARL -> SoundEvents.BABY_PIG_SOUND_SET.hurtSound().map(Holder::value).orElse(SoundEvents.ALLAY_HURT);
            case DUCK -> SoundEvents.BABY_CHICKEN_SOUND_SET.hurtSound().map(Holder::value).orElse(SoundEvents.ALLAY_HURT);
            default -> SoundEvents.ALLAY_HURT;
        };
        level.playLocalSound(at.x, at.y + .3, at.z, sound, SoundSource.NEUTRAL, .8F, name.equals(DUCK) ? 1.6F : 1, false);
    }

    /** The height of the animal at the current size. */
    double height(String name) { return (name.equals(ANTON) ? .85 : .45) * animalScale(); }

    private static boolean animal(String name) { return name.equals(ANTON) || name.equals(CARL); }
    /** The default size shows the animals exactly as large as the game's own. */
    private float animalScale() { return size.getFloat() / .65F; }

    public void submit(LevelSubmitContext context) {
        var mc = Minecraft.getInstance();
        if (!module.active() || mc.player == null || mc.level == null) return;
        pets.forEach((name, value) -> {
            if (!value.follower.active) return;
            if (animal(name)) submitAnimal(context, mc, name, value.follower, value.still > 60, true);
            else submitToy(context, mc, name.equals(GHOST), value);
        });
    }

    private static Vec3 position(CompanionFollower f, float partial) {
        return new Vec3(f.previousX, f.previousY, f.previousZ).lerp(new Vec3(f.x, f.y, f.z), partial);
    }

    /** Draws a vanilla mob from a render state alone. No entity is added to the level. */
    void submitAnimal(LevelSubmitContext context, Minecraft mc, String name, CompanionFollower f, boolean sitting, boolean leashed) {
        var player = mc.player;
        var camera = context.levelState().cameraRenderState;
        float partial = camera.cameraEntityPartialTicks, scale = animalScale();
        Vec3 at = position(f, partial);
        Vec3 eye = mc.gameRenderer.mainCamera().position();
        boolean dog = name.equals(ANTON);
        LivingEntityRenderState state;
        if (dog) {
            var wolf = new WolfRenderState();
            wolf.entityType = EntityTypes.WOLF;
            wolf.texture = TAME_WOLF;
            wolf.collarColor = DyeColor.RED;
            wolf.tailAngle = .55F * Mth.PI;
            wolf.isSitting = sitting;
            state = wolf;
        } else {
            var pig = new PigRenderState();
            pig.entityType = EntityTypes.PIG;
            pig.isBaby = true;
            pig.variant = mc.level.registryAccess().lookupOrThrow(Registries.PIG_VARIANT)
                    .get(PigVariants.DEFAULT).map(Holder::value).orElse(null);
            state = pig;
        }
        float height = (float)height(name), width = (dog ? .6F : .45F) * scale;
        state.x = at.x;
        state.y = at.y;
        state.z = at.z;
        state.scale = scale;
        state.hasRedOverlay = f.hurt > 0;
        state.ageInTicks = player.tickCount + partial;
        state.boundingBoxWidth = width;
        state.boundingBoxHeight = height;
        state.eyeHeight = height * .8F;
        state.distanceToCameraSq = at.distanceToSqr(eye);
        state.bodyRot = Mth.rotLerp(partial, f.previousYaw, f.yaw);
        state.yRot = Mth.wrapDegrees(Mth.rotLerp(partial, f.previousHeadYaw, f.headYaw) - state.bodyRot);
        state.xRot = Mth.lerp(partial, f.previousPitch, f.pitch);
        float amount = Mth.lerp(partial, f.previousWalkAmount, f.walkAmount);
        state.walkAnimationSpeed = amount;
        state.walkAnimationPos = f.limbSwing - amount * (1 - partial);
        BlockPos light = BlockPos.containing(at.x, at.y + height * .8, at.z);
        int block = mc.level.getBrightness(LightLayer.BLOCK, light), sky = mc.level.getBrightness(LightLayer.SKY, light);
        state.lightCoords = LightCoordsUtil.pack(block, sky);
        if (leashed && names.isEnabled() && state.distanceToCameraSq < 256) {
            state.nameTag = Component.literal(dog ? "Anton" : "Carl");
            state.nameTagAttachment = new Vec3(0, height, 0);
            state.isDiscrete = true; // hidden behind walls, like a sneaking player's name
        }
        if (dog && leashed) {
            var leash = new EntityRenderState.LeashState();
            leash.offset = new Vec3(0, .41 * scale, .24 * scale).yRot(-state.bodyRot * Mth.DEG_TO_RAD);
            leash.start = at.add(leash.offset);
            leash.end = player.getRopeHoldPosition(partial);
            BlockPos hand = BlockPos.containing(player.getEyePosition(partial));
            leash.startBlockLight = block;
            leash.startSkyLight = sky;
            leash.endBlockLight = mc.level.getBrightness(LightLayer.BLOCK, hand);
            leash.endSkyLight = mc.level.getBrightness(LightLayer.SKY, hand);
            state.leashStates = List.of(leash);
        }
        var renderers = mc.getEntityRenderDispatcher();
        renderers.extractShadow(state, mc.level);
        renderers.submit(state, camera, at.x - eye.x, at.y - eye.y, at.z - eye.z, context.poseStack(), context.submitNodeCollector());
    }

    private void submitToy(LevelSubmitContext context, Minecraft mc, boolean ghost, Pet value) {
        var follower = value.follower;
        float partial = context.levelState().cameraRenderState.cameraEntityPartialTicks;
        Vec3 point = value.perched == null ? position(follower, partial) : value.perched;
        Vec3 pos = point.subtract(mc.gameRenderer.mainCamera().position());
        double age = mc.player.tickCount + partial;
        var pose = context.poseStack();
        pose.pushPose();
        try {
            pose.translate(pos.x,pos.y,pos.z);
            float scale = size.getFloat();
            pose.scale(scale,scale,scale);
            pose.rotate(Axis.YP.rotationDegrees(-follower.yaw));
            if (ghost) pose.translate(0,.12+Math.sin(age*.075)*.035,0);
            else pose.rotate(Axis.ZP.rotationDegrees(follower.walkAmount*8*(float)Math.sin(age*.8)));
            int color = red(follower, (ghost ? ghostColor : duckColor).getArgb());
            context.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.debugQuads(),
                    (matrix,vertices) -> new Mesh(matrix,vertices).draw(age,ghost,color));
        } finally { pose.popPose(); }
    }

    private static int red(CompanionFollower f, int color) { return f.hurt > 0 ? color & 0xffff0000 | (color >> 8 & 255) / 2 << 8 | (color & 255) / 2 : color; }

    private record Mesh(PoseStack.Pose matrix, VertexConsumer vertices) {
        private void draw(double age, boolean ghost, int color) {
            if(ghost){ghost(color,age);
                oval(-.075,.29,.173,.033,.052,.015,0xFF17233A);
                oval(.075,.29,.173,.033,.052,.015,0xFF17233A);
                oval(-.084,.31,.185,.009,.014,.005,0xFFF9FDFF);
                oval(.066,.31,.185,.009,.014,.005,0xFFF9FDFF);
                oval(0,.20,.184,.018,.023,.009,0xFF31445E);
            }else{
                oval(0,.15,0,.22,.15,.28,color);
                oval(0,.33,.17,.145,.15,.14,color);
                oval(0,.285,.315,.12,.035,.085,0xFFE78E32);
                oval(-.09,.36,.272,.02,.025,.013,0xFF242536);
                oval(.09,.36,.272,.02,.025,.013,0xFF242536);
                oval(-.197,.18,-.025,.04,.075,.16,0xFFE9B43C);
                oval(.197,.18,-.025,.04,.075,.16,0xFFE9B43C);
                oval(0,.21,-.235,.10,.09,.13,0xFFF4C247);
            }

        }
        private void vertex(double x,double y,double z,int color,double light) {
            int rgb = color & 0xff000000 | (int)((color>>16&255)*light)<<16
                    | (int)((color>>8&255)*light)<<8 | (int)((color&255)*light);
            vertices.addVertex(matrix,(float)x,(float)y,(float)z).setColor(rgb);
        }
        // Convert the Legacy quad strips to independent quads in the same angular order.
        private void ghost(int color,double age) {
            for(int band=0;band<10;band++) for(int i=0;i<24;i++) for(int corner=0;corner<4;corner++){
                double a=(i+(corner>1?1:0))*Math.PI*2/24;
                int row=band+(corner==1||corner==2?1:0);
                double t=row/10.,r=.19*Math.sqrt(Math.max(0,1-Math.pow(Math.max(0,(t-.45)/.55),2))),y=.07+t*.4;
                if(row==0)y+=Math.sin(a*5+age*.06)*.022;
                vertex(Math.sin(a)*r,y,Math.cos(a)*r,color,.76+.24*Math.max(0,Math.sin(a)*.6+Math.cos(a)*.4));
            }
        }
        private void oval(double x,double y,double z,double rx,double ry,double rz,int color) {
            for(int j=0;j<8;j++) for(int i=0;i<16;i++) for(int corner=0;corner<4;corner++){
                double a=(i+(corner>1?1:0))*Math.PI*2/16;
                double b=-Math.PI/2+(j+(corner==1||corner==2?1:0))*Math.PI/8;
                vertex(x+Math.sin(a)*Math.cos(b)*rx,y+Math.sin(b)*ry,z+Math.cos(a)*Math.cos(b)*rz,
                        color,.68+.32*Math.max(0,Math.sin(b)*.5+Math.cos(a)*Math.cos(b)*.5));
            }
        }
    }
}
