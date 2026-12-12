package dev.vibe.fabric.companion;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

/** The Legacy CompanionModel hierarchy and UV rectangles, baked with modern ModelParts. */
public final class CompanionModel {
    private final ModelPart root, head, leftArm, rightArm, leftLeg, rightLeg;
    public CompanionModel(String style) {
        MeshDefinition mesh = new MeshDefinition();
        var body = mesh.getRoot();
        boolean fitted = !"Casual".equals(style);
        var bipedHead = body.addOrReplaceChild("head",CubeListBuilder.create().texOffs(0,0).addBox(-4,-8,-4,8,8,8),PartPose.ZERO);
        var chicBody = body.addOrReplaceChild("body", fitted ? CubeListBuilder.create()
                : CubeListBuilder.create().texOffs(16,16).addBox(-4,0,-2,8,12,4),PartPose.ZERO);
        var bipedLeftLeg = body.addOrReplaceChild("left_leg",CubeListBuilder.create().texOffs(16,48).addBox(-2,0,-2,4,12,4),PartPose.offset(1.9f,12,0));
        var bipedRightLeg = body.addOrReplaceChild("right_leg",CubeListBuilder.create().texOffs(0,16).addBox(-2,0,-2,4,12,4),PartPose.offset(-1.9f,12,0));
        body.addOrReplaceChild("left_arm",CubeListBuilder.create().texOffs(32,48).addBox(-1,-2,-2,3,12,4),PartPose.offset(5,2.5f,0));
        body.addOrReplaceChild("right_arm",CubeListBuilder.create().texOffs(40,16).addBox(-2,-2,-2,3,12,4),PartPose.offset(-5,2.5f,0));
        bipedHead.addOrReplaceChild("scalp",CubeListBuilder.create().texOffs(32,0).addBox(-4,-8,-4,8,1,8,new CubeDeformation(.08F)),PartPose.ZERO);
        bipedHead.addOrReplaceChild("hairBack",CubeListBuilder.create().texOffs(32,0).addBox(-4.1F,-6,2.8F,8,14,2,new CubeDeformation(.05F)),PartPose.ZERO);
        bipedHead.addOrReplaceChild("hairLeft",CubeListBuilder.create().texOffs(32,0).addBox(-4.2F,-4.8F,-2.3F,1,12,2,new CubeDeformation(.08F)),PartPose.ZERO);
        bipedHead.addOrReplaceChild("hairRight",CubeListBuilder.create().texOffs(32,0).addBox(3.2F,-3.4F,-2.4F,1,13,2,new CubeDeformation(.08F)),PartPose.ZERO);
        bipedHead.addOrReplaceChild("clip",CubeListBuilder.create().texOffs(4,0).addBox(3.9F,-4.8F,-3.1F,1,3,1,new CubeDeformation(0)),PartPose.ZERO);
        bipedHead.addOrReplaceChild("mouth",CubeListBuilder.create().texOffs(0,0).addBox(-1,-1.55F,-4.04F,2,1,0,new CubeDeformation(0)),PartPose.ZERO);
        bipedHead.addOrReplaceChild("lidLeft",CubeListBuilder.create().texOffs(0,4).addBox(-3,-4.5F,-4.06F,2,1,0,new CubeDeformation(0)),PartPose.ZERO);
        bipedHead.addOrReplaceChild("lidRight",CubeListBuilder.create().texOffs(0,4).addBox(1,-4.5F,-4.06F,2,1,0,new CubeDeformation(0)),PartPose.ZERO);
        if (fitted) chicBody.addOrReplaceChild("chest",CubeListBuilder.create().texOffs(16,16).addBox(-4,0,-2,8,5,4),PartPose.ZERO);
        if (fitted) chicBody.addOrReplaceChild("waist",CubeListBuilder.create().texOffs(17,21).addBox(-3,5,-2,6,4,4),PartPose.ZERO);
        if (fitted) chicBody.addOrReplaceChild("hips",CubeListBuilder.create().texOffs(16,25).addBox(-4,9,-2,8,3,4),PartPose.ZERO);
        if (fitted) chicBody.addOrReplaceChild("skirtTop",CubeListBuilder.create().texOffs(16,32).addBox(-4,9,-2.1F,8,2,4,new CubeDeformation(.1F)),PartPose.ZERO);
        if (fitted) chicBody.addOrReplaceChild("skirtHem",CubeListBuilder.create().texOffs(16,36).addBox(-4.5F,11,-2.5F,9,4,5,new CubeDeformation(.03F)),PartPose.ZERO);
        chicBody.addOrReplaceChild("bust",CubeListBuilder.create().texOffs(48,32).addBox(-3.35F,2.1F,-3,3,3,1,new CubeDeformation(.03F))
                .addBox(.35F,2.1F,-3,3,3,1,new CubeDeformation(.03F))
                .addBox(-2.85F,4.5F,-2.7F,2,1,1,new CubeDeformation(.02F))
                .addBox(.85F,4.5F,-2.7F,2,1,1,new CubeDeformation(.02F)),PartPose.ZERO);
        if ("Goth".equals(style)) chicBody.addOrReplaceChild("choker",CubeListBuilder.create().texOffs(48,40).addBox(-2,0,-2.1F,4,1,1,new CubeDeformation(.03F)),PartPose.ZERO);
        if ("Goth".equals(style)) chicBody.addOrReplaceChild("pendant",CubeListBuilder.create().texOffs(48,46).addBox(-.5F,.85F,-2.16F,1,1,0,new CubeDeformation(0)),PartPose.ZERO);
        if (fitted) bipedLeftLeg.addOrReplaceChild("bootLeft",CubeListBuilder.create().texOffs(0,32).addBox(-2,4,-2,4,1,4,new CubeDeformation(.12F)),PartPose.ZERO);
        if (fitted) bipedRightLeg.addOrReplaceChild("bootRight",CubeListBuilder.create().texOffs(0,32).addBox(-2,4,-2,4,1,4,new CubeDeformation(.12F)),PartPose.ZERO);
        root=LayerDefinition.create(mesh,64,64).bakeRoot();
        head=root.getChild("head");
        head.xScale=head.yScale=head.zScale=.9f;
        leftArm=root.getChild("left_arm"); rightArm=root.getChild("right_arm");
        leftLeg=root.getChild("left_leg"); rightLeg=root.getChild("right_leg");
    }
    public ModelPart animate(float swing,float amount,float age,float yaw,float pitch,boolean speaking) {
        head.yRot=(float)Math.toRadians(yaw);
        head.xRot=(float)Math.toRadians(pitch);
        rightLeg.xRot=1.4f*(float)Math.cos(swing*.6662f)*amount;
        leftLeg.xRot=-rightLeg.xRot;
        rightArm.xRot=leftLeg.xRot/1.4f+(float)Math.sin(age*.067f)*.05f;
        leftArm.xRot=-rightArm.xRot;
        rightArm.zRot=(float)Math.cos(age*.09f)*.05f+.05f;
        leftArm.zRot=-rightArm.zRot;
        head.getChild("hairBack").xRot=.025F+(float)Math.sin(swing*.66F)*amount*.07F;
        head.getChild("hairLeft").zRot=(float)Math.sin(age*.065F)*.015F+amount*.025F;
        head.getChild("hairRight").zRot=-head.getChild("hairLeft").zRot;
        head.getChild("mouth").visible=speaking;
        head.getChild("mouth").y=speaking?(float)Math.sin(age*1.8F)*.192F:0;
        head.getChild("lidLeft").visible=head.getChild("lidRight").visible=age%97>93.5F;
        return root;
    }
}
