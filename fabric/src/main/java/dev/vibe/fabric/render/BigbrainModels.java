package dev.vibe.fabric.render;

import dev.vibe.fabric.mixin.ModelPartChildren;
import dev.vibe.features.BigbrainProportions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.monster.slime.MagmaCubeModel;
import net.minecraft.client.model.monster.slime.SlimeModel;

/** Fits Legacy Bigbrain to the 26.4 model hierarchy without changing model pivots. */
public final class BigbrainModels {
    private static final Map<Model<?>, List<ModelPart>> HEADS = new WeakHashMap<>();
    public static final float HEAD_FACTOR = BigbrainProportions.HEAD / BigbrainProportions.BODY;

    private BigbrainModels() { }

    public static float bodyScale(Model<?> model) {
        return model instanceof SlimeModel || model instanceof MagmaCubeModel
                ? BigbrainProportions.HEAD : BigbrainProportions.BODY;
    }

    public static List<ModelPart> heads(Model<?> model) {
        return HEADS.computeIfAbsent(model, BigbrainModels::findHeads);
    }

    private static List<ModelPart> findHeads(Model<?> model) {
        if (model instanceof HeadedModel headed) return List.of(headed.getHead());
        var result = new ArrayList<ModelPart>();
        String kind = model.getClass().getSimpleName();
        find(model.root(), kind, result);
        return List.copyOf(result);
    }

    private static void find(ModelPart parent, String kind, List<ModelPart> result) {
        for (var entry : ((ModelPartChildren)(Object)parent).vibe$children().entrySet()) {
            String name = entry.getKey();
            if (isHead(name, kind)) result.add(entry.getValue());
            else find(entry.getValue(), kind, result);
        }
    }

    private static boolean isHead(String name, String kind) {
        if (name.equals("head") || name.endsWith("_head")) return true;
        return switch (kind) {
            case "GhastModel", "HappyGhastModel", "SquidModel", "BabySquidModel" -> name.equals("body");
            case "SilverfishModel", "EndermiteModel" -> name.equals("segment0") || name.equals("segment_0");
            default -> false;
        };
    }
}
