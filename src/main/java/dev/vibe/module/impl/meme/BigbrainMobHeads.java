package dev.vibe.module.impl.meme;

import java.lang.reflect.Field;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.ModelWither;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/** Native model parts. Child parts such as villager noses and the dragon jaw follow their parent. */
final class BigbrainMobHeads {
    private static final Field[] NONE = new Field[0];
    private static final ClassValue<Field[]> HEADS = new ClassValue<Field[]>() {
        @Override protected Field[] computeValue(Class<?> model) {
            for (Class<?> type = model; type != null; type = type.getSuperclass()) {
                Field[] fields = headFields(type);
                if (fields.length != 0) return fields;
            }
            return NONE;
        }
    };

    private BigbrainMobHeads() { }

    static boolean isHead(Object model, ModelRenderer part) {
        if (model instanceof ModelBiped) {
            ModelBiped biped = (ModelBiped) model;
            return part == biped.bipedHead || part == biped.bipedHeadwear;
        }
        try {
            for (Field field : HEADS.get(model.getClass())) {
                Object value = field.get(model);
                if (value == part) return true;
                if (value instanceof ModelRenderer[]) {
                    ModelRenderer[] segments = (ModelRenderer[]) value;
                    int count = model instanceof ModelWither ? segments.length : Math.min(1, segments.length);
                    for (int i = 0; i < count; i++) if (segments[i] == part) return true;
                }
            }
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("Cannot read mob head parts", error);
        }
        return false;
    }

    private static Field[] headFields(Class<?> type) {
        switch (type.getSimpleName()) {
            case "ModelQuadruped": return fields(type, "head", "field_78150_a");
            case "ModelCreeper": return fields(type, "head", "field_78135_a");
            case "ModelSpider": return fields(type, "spiderHead", "field_78209_a");
            case "ModelVillager": return fields(type, "villagerHead", "field_78191_a");
            case "ModelWolf": return fields(type, "wolfHeadMain", "field_78185_a");
            case "ModelOcelot": return fields(type, "ocelotHead", "field_78156_g");
            case "ModelChicken": return fields(type, "head", "field_78142_a", "bill", "field_78137_g", "chin", "field_78143_h");
            case "ModelRabbit": return fields(type, "rabbitHead", "field_178704_h", "rabbitNose", "field_178700_l",
                    "rabbitRightEar", "field_178705_i", "rabbitLeftEar", "field_178702_j");
            case "ModelHorse": return fields(type, "head", "field_110709_a", "horseLeftEar", "field_110705_d",
                    "horseRightEar", "field_110706_e", "muleLeftEar", "field_110703_f", "muleRightEar", "field_110704_g",
                    "horseFaceRopes", "field_110717_i", "horseLeftFaceMetal", "field_110700_P", "horseRightFaceMetal", "field_110699_Q");
            case "ModelBat": return fields(type, "batHead", "field_82895_a");
            case "ModelBlaze": return fields(type, "blazeHead", "field_78105_b");
            case "ModelGhast": return fields(type, "body", "field_78128_a");
            case "ModelSquid": return fields(type, "squidBody", "field_78202_a");
            case "ModelGuardian": return fields(type, "guardianBody", "field_178710_a");
            case "ModelSnowMan": return fields(type, "head", "field_78195_c");
            case "ModelIronGolem": return fields(type, "ironGolemHead", "field_78178_a");
            case "ModelDragon": return fields(type, "head", "field_78221_a");
            case "ModelWither": return fields(type, "field_82905_a", "field_82905_a");
            case "ModelSilverfish": return fields(type, "silverfishBodyParts", "field_78171_a");
            case "ModelEnderMite": return fields(type, "field_178713_d", "field_178713_d");
            default: return NONE;
        }
    }

    private static Field[] fields(Class<?> owner, String... names) {
        Field[] result = new Field[names.length / 2];
        for (int i = 0; i < result.length; i++) {
            result[i] = ReflectionHelper.findField(owner, names[2 * i], names[2 * i + 1]);
        }
        return result;
    }
}
