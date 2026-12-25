package dev.vibe.fabric.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.vibe.fabric.module.AnimationSettings;
import org.joml.Quaternionf;

/** Legacy blocking transforms in hand-local coordinates, mirrored for left-handed players. */
public final class HandPoses {
    private final AnimationSettings module;
    private final String style;
    private final PoseStack pose;
    private final float side, swingProgress;
    private final boolean sneaking;
    private boolean handTransform;

    public HandPoses(AnimationSettings module, String style, PoseStack pose, float side, float swingProgress, boolean sneaking) {
        this.module = module;
        this.style = style;
        this.pose = pose;
        this.side = side;
        this.swingProgress = Math.clamp(swingProgress, 0, 1);
        this.sneaking = sneaking;
    }

    private void translate(double x, double y, double z) { pose.translate(x * side, y, z); }
    private void scale(float x, float y, float z) { pose.scale(x, y, z); }
    private void rotate(double degrees, double x, double y, double z) {
        if (x == 0 && y == 0 && z == 0) return;
        pose.rotate(new Quaternionf().rotationAxis((float)Math.toRadians(degrees), (float)x, (float)y * side, (float)z * side));
    }
    private static float sin(double n) { return (float)Math.sin(n); }
    private static float sqrt(double n) { return (float)Math.sqrt(Math.max(0, n)); }

    public void apply(float equip) {
        pose(equip);
        // 1.8 drew item models at 1.7 times their size, turned by -135 degrees, on top of this hand transform.
        // Current item models already carry the hand's scale of 0.4 and its 45 degrees, so take those back out.
        if (handTransform) {
            scale(2.5F, 2.5F, 2.5F);
            rotate(-45, 0, 1, 0);
        }
    }

    private void pose(float equip) {
        if (AnimationSettings.simpleStyle(style)) { simple(); return; }
        if (style.startsWith("Adjust ")) { adjust(equip); return; }
        if (style.endsWith("Diablo")) { diablo(); return; }
        int i = (int)(System.nanoTime() / 16_666_667L % 360);
        float height = 10;
        float f=equip-.2F+height/100F;
        float f1=swingProgress;
        float var9=sin(sqrt(f1)*(float)Math.PI);
        translate(module.offsetX.getFloat(),module.offsetY.getFloat(),module.offsetZ.getFloat());
        switch (style) {
            case "Punch":
                transformFirstPersonItem(f, 0.0f);
                blockPose(0.2F);
                translate(0.1f, 0.2f, 0.3f);
                rotate(-var9 * 30.0f, -5.0f, 0.0f, 9.0f);
                rotate(-var9 * 10.0f, 1.0f, -0.4f, -0.5f);
                break;
            case "Stella":
                transformFirstPersonItem(-0.1f, f1);
                translate(-0.5F, 0.4F, -0.2F);
                rotate(30.0F, 0.0F, 1.0F, 0.0F);
                rotate(-70.0F, 1.0F, 0.0F, 0.0F);
                rotate(40.0F, 0.0F, 1.0F, 0.0F);
                break;
            case "1.7":
                transformFirstPersonItem(-0.1f, f1);
                blockPose(0.2F);
                break;
            case "Styles":
                transformFirstPersonItem(f, 0.0F);
                blockPose(0.2F);
                float var11 = sin(sqrt(f1) * (float)Math.PI);
                translate(-0.05f, 0.2f, 0.0f);
                rotate(-var11 * 70.0f / 2.0f, -8.0f, -0.0f, 9.0f);
                rotate(-var11 * 70.0f, 1.0f, -0.4f, -0.0f);
                break;
            case "Swank":
                transformFirstPersonItem(f / 2.0F, f1);
                float var151 = sin(sqrt(f1) * (float)Math.PI);
                rotate(var151 * 30.0F, -var151, -0.0F, 9.0F);
                rotate(var151 * 40.0F, 1.0F, -var151, -0.0F);
                blockPose(0.4F);
                break;
            case "Swang":
                transformFirstPersonItem(f / 2.0F, f1);
                float var152 = sin(sqrt(f1) * (float)Math.PI);
                rotate(var152 * 30.0F / 2.0F, -var152, -0.0F, 9.0F);
                rotate(var152 * 40.0F, 1.0F, -var152 / 2.0F, -0.0F);
                blockPose(0.4F);
                break;
            case "Swong":
                transformFirstPersonItem(f / 2.0F, 0.0F);
                float var153 = sin(f1 * f1 * (float)Math.PI);
                rotate(-var153 * 40.0F / 2.0F, var153 / 2.0F, -0.0F, 9.0F);
                rotate(-var153 * 30.0F, 1.0F, var153 / 2.0F, -0.0F);
                blockPose(0.4F);
                break;
            case "Swaing":
                transformFirstPersonItem(f / 2.0F, -0.2F);
                float var154 = sin(f1 * f1 * (float)Math.PI);
                rotate(-var154 / 19.0F, var154 / 20.0F, -0.0F, 9.0F);
                rotate(-var154 * 30.0F, 10.0F, var154 / 50.0F, 0.0F);
                blockPose(0.4F);
                break;
            case "Swing":
                transformFirstPersonItem(f / 2.0F, f1);
                blockPose(0.4F);
                break;
            case "Smooth":
                transformFirstPersonItem(f / 1.5F, 0.0f);
                blockPose(0.2F);
                translate(-0.05f, 0.3f, 0.3f);
                rotate(-var9 * 140.0f, 8.0f, 0.0f, 8.0f);
                rotate(var9 * 90.0f, 8.0f, 0.0f, 8.0f);
                break;
            case "Sigma":
                transformFirstPersonItem(f * 0.5f, 0);
                rotate(-var9 * 55 / 2.0F, -8.0F, -0.0F, 9.0F);
                rotate(-var9 * 45, 1.0F, var9 / 2, -0.0F);
                blockPose(0.2F);
                translate(1.2, 0.3, 0.5);
                translate(-1, sneaking ? -0.1F : -0.2F, 0.2F);
                break;
            case "Slide":
                transformFirstPersonItem(f, 0.0f);
                blockPose(0.2F);
                translate(-0.4f, 0.3f, 0.0f);
                rotate(-var9 * 35.0f, -8.0f, -0.0f, 9.0f);
                rotate(-var9 * 70.0f, 1.0f, -0.4f, -0.0f);
                translate(-0.05f, sneaking ? -0.2f : 0.0f, 0.1f);
                break;
            case "Interia":
                transformFirstPersonItem(0.05f, f1);
                translate(-0.5F, 0.5F, 0.0F);
                rotate(30.0F, 0.0F, 1.0F, 0.0F);
                rotate(-80.0F, 1.0F, 0.0F, 0.0F);
                rotate(60.0F, 0.0F, 1.0F, 0.0F);
                break;
            case "Ethereal":
                transformFirstPersonItem(f, 0.0f);
                blockPose(0.2F);
                translate(-0.05f, 0.2f, 0.2f);
                rotate(-var9 * 70.0f / 2.0f, -8.0f, -0.0f, 9.0f);
                rotate(-var9 * 70.0f, 1.0f, -0.4f, -0.0f);
                break;
            case "Exhibition":
                translate(-0.04D, 0.13D, 0.0D);
                transformFirstPersonItem(f / 2.5F, 0.0f);
                rotate(-var9 * 40.0F / 2.0F, var9 / 2.0F, 1.0F, 4.0F);
                rotate(-var9 * 30.0F, 1.0F, var9 / 3.0F, -0.0F);
                blockPose(0.2F);
                break;
            case "Spinning":
                translate(-0.04D, 0.1, 0.0D);
                transformFirstPersonItem(f / 2.5F, 0.0f);
                rotate(-90, 1, 0, 0.2f);
                rotate(i, 0, -1, 0);
                break;
        }

    }

    private void transformFirstPersonItem(float equipProgress, float swingProgress) {
        handTransform = true;
        translate(0.56F, -0.52F, -0.71999997F);
        translate(0.0F, equipProgress * -0.6F, 0.0F);
        rotate(45.0F, 0.0F, 1.0F, 0.0F);
        float f = sin(swingProgress * swingProgress * (float)Math.PI);
        float f1 = sin(sqrt(swingProgress) * (float)Math.PI);
        rotate(f * -20.0F, 0.0F, 1.0F, 0.0F);
        rotate(f1 * -20.0F, 0.0F, 0.0F, 1.0F);
        rotate(f1 * -80.0F, 1.0F, 0.0F, 0.0F);
        scale(0.4F, 0.4F, 0.4F);
    }

    private void blockPose(float qq) {
        translate(-0.5F, qq, 0.0F);
        rotate(30.0F, 0.0F, 1.0F, 0.0F);
        rotate(-80.0F, 1.0F, 0.0F, 0.0F);
        rotate(60.0F, 0.0F, 1.0F, 0.0F);
    }


    private void adjust(float equip) {
        String mode=style.substring(7);
        float f1=swingProgress,s=sin(sqrt(f1)*(float)Math.PI),e=equip*module.adjustEquip.getFloat();
        translate(module.offsetX.getFloat(),module.offsetY.getFloat(),module.offsetZ.getFloat());
        if(mode.equals("None")){transformFirstPersonItem(e,0);block();return;}
        switch(mode){
                case "Tap":
                    transformFirstPersonItem(e, 0.0F);
                    translate(-0.25F, 0.2F, -0.01F);
                    rotate((double)(-s * 42.0F), (double)(s / 1.9F), 0.0D, 9.0D);
                    rotate((double)(-s * 50.0F), (double)0.7F, (double)(s / 1.98F), 0.0D);
                    block();
                    break;
                case "Bounce":
                    transformFirstPersonItem(e, 0.0F);
                    block();
                    translate(-0.12F, 0.23F, 0.01F);
                    rotate(-s * 52.0F, -1.5F, -9.0F, 5.5F);
                    break;
                case "Swank":
                    transformFirstPersonItem(e / 2.0F, f1);
                    rotate(s * 30.0F, -s, -0.0F, 9.0F);
                    rotate(s * 40.0F, 1.0F, -s, -0.0F);
                    translate(-0.5F, 0.2F, 0.0F);
                    rotate(30.0F, 0.0F, 1.0F, 0.0F);
                    rotate(-80.0F, 1.0F, 0.0F, 0.0F);
                    rotate(60.0F, 0.0F, 1.0F, 0.0F);
                    break;
                case "Punch":
                    transformFirstPersonItem(e, 0.0F);
                    translate(-0.5F, 0.2F, 0.0F);
                    rotate(30.0F, 0.0F, 1.0F, 0.0F);
                    rotate(-80.0F, 1.0F, 0.0F, 0.0F);
                    rotate(60.0F, 0.0F, 1.0F, 0.0F);
                    rotate(-s * 30.0F, -5.0F, 0.0F, 9.0F);
                    rotate(-s * 10.0F, 1.0F, -0.4F, -0.5F);
                    break;
                case "Dig":
                    transformFirstPersonItem(e, f1);
                    rotate(s * 32.0F, -s, 0.0F, 8.5F);
                    rotate(s * 40.0F, 0.5F, -s, 0.0F);
                    translate(-0.2F, 0.259F, 0.1F);
                    block();
                    break;
                case "Horizontal":
                    transformFirstPersonItem(e, 0.0F);
                    block();
                    translate(-0.16F, 0.139F, 0.06F);
                    rotate(-s * 32.0F, 84.0F, -0.0F, 133.0F);
                    break;
                case "Shove":
                    transformFirstPersonItem(e, f1);
                    rotate(s * 15.0F, -s, -0.0F, 9.0F);
                    rotate(s * 40.0F, 1.0F, -s * 0.5F, -0.0F);
                    block();
                    break;
                case "Stasis":
                    transformFirstPersonItem(e, 0.0F);
                    rotate(-s * 20.0F, s / 2.0F, -0.0F, 9.0F);
                    rotate(-s * 30.0F, 1.0F, s / 2.0F, -0.0F);
                    block();
                    used(f1);
                    break;
                case "Slide":
                    transformFirstPersonItem(e, 0.0F);
                    rotate(-s * 20.0F, 1.0F, 0.0F, 0.0F);
                    block();
                    break;
                case "Attract":
                    transformFirstPersonItem(e, 0.0F);
                    rotate(s * 15.0F, 0.0F, 1.0F, 0.0F);
                    rotate(s * 10.0F, 0.0F, 0.0F, 1.0F);
                    translate(0.0F, s * 0.1F, 0.0F);
                    block();
                    break;
                case "Detract":
                    transformFirstPersonItem(e, 0.0F);
                    rotate(-s * 27.5F, -8.0F, -0.0F, 9.0F);
                    rotate(-s * 45.0F, 1.0F, s * 0.5F, -0.0F);
                    block();
                    break;
                case "Vanilla":
                default:
                    transformFirstPersonItem(e, f1);
                    block();
                    break;
            }
    }
    private void block(){blockPose(.2F);}
    private void used(float swing){translate(-.4F*sin(sqrt(swing)*(float)Math.PI),.2F*sin(sqrt(swing)*(float)Math.PI*2),-.2F*sin(swing*(float)Math.PI));}

    private void diablo() {
        float swing=swingProgress;
        translate(module.offsetX.getFloat(),module.offsetY.getFloat(),module.offsetZ.getFloat());
        if(style.equals("Diablo")){
            translate(-.1,.4,0);transformFirstPersonItem(0,0);
            float v=sin(sqrt(swing)*1.9415927F);
            translate(.35F,-.15F,.15F);
            rotate(-v*62/2F,5,v,20);rotate(-v*80,10,-v,0);
        }else{
            float v=sin((float)(sqrt(swing)*3.1D));
            translate(-.1,0,0);transformFirstPersonItem(-.45F,0);
            rotate(-v*60/2F,v/2F,0,4);rotate(-v*30,1,v/2F,0);
        }
        blockPose(.2F);return;
    }

    public void simple() {
        float time = (System.currentTimeMillis() % 12000L) / 1000.0F * module.animationSpeed.getFloat();
        float amount = module.rotation.getFloat();
        translate(module.offsetX.getFloat(), module.offsetY.getFloat(), module.offsetZ.getFloat());
        if (style.equals("Slide")) {
            translate(-0.24F, 0.10F + (float) Math.sin(time * 4.0F) * 0.035F, -0.14F);
            rotate(-amount, 0.0F, 1.0F, 0.0F);
        } else if (style.equals("Reverse")) {
            translate(0.20F, -0.12F, 0.04F);
            rotate(amount * 1.45F, 0.0F, 0.0F, 1.0F);
            rotate(amount * 0.50F, 0.0F, 1.0F, 0.0F);
        } else if (style.equals("Reverse Spin")) {
            translate(-0.04F, 0.04F, -0.18F);
            rotate((time * 190.0F) % 360.0F, 0.0F, 0.0F, 1.0F);
            rotate(amount, 0.0F, 1.0F, 0.0F);
        } else if (style.equals("Spin")) {
            translate(-0.04F, 0.04F, -0.18F);
            rotate((-time * 190.0F) % 360.0F, 0.0F, 0.0F, 1.0F);
            rotate(amount, 0.0F, 1.0F, 0.0F);
        } else if (style.equals("Orbit")) {
            // Shift the sword toward the screen centre before rotation; this
            // makes its tip orbit around the crosshair rather than its hilt.
            translate(-0.38F, 0.31F, -0.58F);
            rotate((time * 145.0F) % 360.0F, 0.0F, 0.0F, 1.0F);
            rotate(amount * 0.65F, 0.0F, 1.0F, 0.0F);
            translate(0.38F, -0.31F, 0.58F);
        }
    }

}
