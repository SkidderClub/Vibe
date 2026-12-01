package dev.vibe.module.impl.movement;

import dev.vibe.features.*;
import dev.vibe.movement.OrbitSteering;
import dev.vibe.module.Category;
import dev.vibe.module.impl.combat.*;
import dev.vibe.setting.*;
import dev.vibe.ui.RenderUtils;
import java.awt.Color;
import java.util.*;
import net.minecraft.entity.*;
import net.minecraft.util.*;
import org.lwjgl.opengl.GL11;

/** Own movement only: the combat module retains its yaw, pitch and aim point. */
public final class TargetStrafeModule extends FeatureModule {
    public final ModeSetting targetMode=addSetting(new ModeSetting("Target","Combat Target","Combat Target","Nearest Target"));
    public final NumberSetting radius=addSetting(new NumberSetting("Radius",2.5,1,6,.1)),range=addSetting(new NumberSetting("Target Range",8,3,16,.5));
    public final ModeSetting direction=addSetting(new ModeSetting("Direction","Automatic","Automatic","Left","Right"));
    public final BooleanSetting aggressive=addSetting(new BooleanSetting("Aggressive",false));
    public final BooleanSetting onlyKillaura=addSetting(new BooleanSetting("Only While Killaura",false)),onlySpeed=addSetting(new BooleanSetting("Only While Speed",false));
    public final BooleanSetting onlyFly = addSetting(new BooleanSetting("Only While Fly", false));
    public final BooleanSetting holdJump=addSetting(new BooleanSetting("Only While Jump Key",false)),autoJump=addSetting(new BooleanSetting("Auto Jump",true)),voidCheck=addSetting(new BooleanSetting("Void Check",true)),preview=addSetting(new BooleanSetting("Draw Radius",true));
    public final ModeSetting radiusColorMode = addSetting(new ModeSetting("Radius Color Mode", "Static", preview::isEnabled,
            "Static", "Rainbow", "Fade"));
    public final ColorSetting color=addSetting(new ColorSetting("Radius Color",0xB47ACFFF,preview::isEnabled));
    public final ColorSetting radiusFadeColor = addSetting(new ColorSetting("Radius Fade Color", 0xB4C078FF,
            () -> preview.isEnabled() && radiusColorMode.is("Fade")));
    public final NumberSetting radiusRotateSpeed = addSetting(new NumberSetting("Radius Rotate Speed", .25, 0, 2, .05,
            () -> preview.isEnabled() && !radiusColorMode.is("Static")));
    public final ModeSetting lineStyle = addSetting(new ModeSetting("Radius Style", "Line", preview::isEnabled,
            "Line", "Dots", "Dotted Line", "Hexagon"));
    public final NumberSetting lineWidth = addSetting(new NumberSetting("Radius Line Width", 1.5, .5, 6, .5,
            () -> preview.isEnabled() && !lineStyle.is("Dots")));
    public final NumberSetting dotSize = addSetting(new NumberSetting("Radius Dot Size", 3, 1, 8, .5,
            () -> preview.isEnabled() && lineStyle.is("Dots")));
    public final NumberSetting marks = addSetting(new NumberSetting("Radius Marks", 28, 6, 72, 1,
            () -> preview.isEnabled() && (lineStyle.is("Dots") || lineStyle.is("Dotted Line"))));
    public final NumberSetting dashLength = addSetting(new NumberSetting("Radius Dash (%)", 50, 10, 90, 5,
            () -> preview.isEnabled() && lineStyle.is("Dotted Line")));
    private EntityLivingBase target;
    private int side=1;
    private int lastManualSide;
    private boolean wallContact;
    private boolean approaching;
    private double[] steering;
    private long lastRadiusFrame;
    private double radiusPhase;
    public TargetStrafeModule(){super("Targetstrafe","Circle a filtered target using shared MoveFix movement ownership",Category.MOVEMENT);}
    @Override public void input(MovementInput input){MoveFixModule fix=module(MoveFixModule.class);if(fix!=null)fix.clearForcedMovement(getId());EntityLivingBase previous=target;target=null;steering=null;
        ProjectileDodgeModule dodge=module(ProjectileDodgeModule.class);
        if(!isEnabled()||!controlling()||!dependenciesActive()||fix==null||fix.hasForcedMovement()||input.sneak||input.moveForward<0||mc.thePlayer.isInWater()||mc.thePlayer.isInLava()||mc.thePlayer.isRiding()
                ||!MovementForecast.loaded(mc.thePlayer.getEntityBoundingBox().expand(1,1,1))||mc.thePlayer.isOnLadder()||ScaffoldActive()||dev.vibe.module.impl.world.AutoWaterModule.reserving()
                ||dodge!=null&&dodge.dodging()||holdJump.isEnabled()&&!dev.vibe.input.VanillaClicks.physicallyDown(mc.gameSettings.keyBindJump))return;
        EntityLivingBase selected=select();if(selected==null)return;
        // Target Range finds candidates. Only Aggressive chases beyond the
        // orbit; a small exit margin prevents flicker at its edge.
        double activation=radius.getDouble()+(selected==previous?.35:0);
        double horizontal=Math.hypot(mc.thePlayer.posX-selected.posX,mc.thePlayer.posZ-selected.posZ);
        if (!aggressive.isEnabled() && (flying() ? horizontal * horizontal : mc.thePlayer.getDistanceSqToEntity(selected)) > activation * activation) return;
        if(selected!=previous){wallContact=false;approaching=aggressive.isEnabled()&&horizontal>radius.getDouble();}
        if(!aggressive.isEnabled())approaching=false;
        else if(approaching)approaching=horizontal>radius.getDouble();
        else if(horizontal>radius.getDouble()+.35)approaching=true;
        target=selected;if(direction.is("Left"))side=1;else if(direction.is("Right"))side=-1;
        int manual=(int)Math.signum(input.moveStrafe);
        if(direction.is("Automatic")&&manual!=0&&manual!=lastManualSide)side=manual;
        lastManualSide=manual;
        int preferred=side;
        boolean contact=mc.thePlayer.isCollidedHorizontally;
        if(!approaching&&direction.is("Automatic")&&contact&&!wallContact)preferred=-side;
        wallContact=contact;
        float yaw=fix.getRotationYaw();MovementInput chosen=plan(input,yaw,preferred);
        if(chosen==null&&!approaching&&direction.is("Automatic")){MovementInput other=plan(input,yaw,-preferred);if(other!=null){preferred=-preferred;chosen=other;}}
        if(chosen==null){steering=new double[]{0,0};fix.setForcedMovement(getId(),0,0,false);input.moveForward=input.moveStrafe=0;return;}
        side=preferred;
        double radians=Math.toRadians(yaw);
        steering=new double[]{-Math.sin(radians)*chosen.moveForward+Math.cos(radians)*chosen.moveStrafe,Math.cos(radians)*chosen.moveForward+Math.sin(radians)*chosen.moveStrafe};
        fix.setForcedMovement(getId(),chosen.moveForward,chosen.moveStrafe,chosen.jump);input.moveForward=chosen.moveForward;input.moveStrafe=chosen.moveStrafe;input.jump=chosen.jump;
    }
    private boolean dependenciesActive() {
        KillAuraModule aura = KillAuraModule.activeController();
        SpeedModule speed = module(SpeedModule.class);
        boolean flight = flying();
        return (!onlyKillaura.isEnabled() || aura != null && aura.isEnabled())
                && (!onlySpeed.isEnabled() && !onlyFly.isEnabled()
                || onlySpeed.isEnabled() && !flight && speed != null && speed.isEnabled()
                || onlyFly.isEnabled() && flight);
    }
    private boolean flying() {
        FlyModule fly = module(FlyModule.class);
        return fly != null && fly.isEnabled();
    }
    private boolean ScaffoldActive(){return dev.vibe.module.impl.world.ScaffoldModule.isActive();}
    private EntityLivingBase select(){KillAuraModule aura=KillAuraModule.activeController();EntityLivingBase picked=aura!=null&&aura.isEnabled()?aura.getTarget():null;if(valid(picked))return picked;if(!targetMode.is("Nearest Target"))return null;
        double best=range.getDouble()*range.getDouble();for(Entity e:mc.theWorld.loadedEntityList)if(e instanceof EntityLivingBase&&valid((EntityLivingBase)e)){double d=mc.thePlayer.getDistanceSqToEntity(e);if(d<best){best=d;picked=(EntityLivingBase)e;}}return valid(picked)?picked:null;}
    private boolean valid(EntityLivingBase e){TargetsModule filter=module(TargetsModule.class);return e!=null&&e!=mc.thePlayer&&e.worldObj==mc.theWorld&&e.isEntityAlive()&&!e.isDead&&mc.thePlayer.getDistanceSqToEntity(e)<=range.getDouble()*range.getDouble()&&(filter==null||filter.canTarget(e));}
    private MovementInput plan(MovementInput original,float yaw,int sign){double[] vector;
        if(approaching){double dx=target.posX-mc.thePlayer.posX,dz=target.posZ-mc.thePlayer.posZ,len=Math.hypot(dx,dz);vector=new double[]{dx/len,dz/len};}
        else vector=OrbitSteering.direction(mc.thePlayer.posX-target.posX,mc.thePlayer.posZ-target.posZ,radius.getDouble(),sign,mc.thePlayer.rotationYaw);
        float[] keys=OrbitSteering.analogKeys(vector[0],vector[1],yaw);
        MovementInput candidate=MovementForecast.copy(original);candidate.moveForward=keys[0];candidate.moveStrafe=keys[1];
        AxisAlignedBB ahead=mc.thePlayer.getEntityBoundingBox().offset(vector[0]*.6,0,vector[1]*.6);
        if (flying()) {
            AxisAlignedBB swept = mc.thePlayer.getEntityBoundingBox().addCoord(vector[0] * .6, 0, vector[1] * .6);
            return MovementForecast.loaded(swept) && mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, swept).isEmpty() ? candidate : null;
        }
        candidate.jump|=autoJump.isEnabled()&&mc.thePlayer.onGround&&!mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer,ahead).isEmpty()&&mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer,ahead.offset(0,1.25,0)).isEmpty();
        MovementForecast.Path path=MovementForecast.simulate(candidate,7,yaw);if(!path.loaded||!approaching&&direction.is("Automatic")&&path.collidedHorizontally||path.points.size()<2)return null;
        if(voidCheck.isEnabled()){if(!path.safe)return null;for(AxisAlignedBB box:path.bodies)if(!MovementForecast.supported(box,1.6))return null;}
        Vec3 end=path.points.get(path.points.size()-1),last=end.subtract(path.points.get(0)),velocity=end.subtract(path.points.get(path.points.size()-2));return last.xCoord*vector[0]+last.zCoord*vector[1]>.035&&velocity.xCoord*vector[0]+velocity.zCoord*vector[1]>.001?candidate:null;
    }
    @Override public void tick(){if(!controlling()||!dependenciesActive())release();}
    private void release(){target=null;steering=null;wallContact=approaching=false;lastManualSide=0;MoveFixModule fix=module(MoveFixModule.class);if(fix!=null)fix.clearForcedMovement(getId());}
    @Override protected void onDisable(){release();side=1;lastRadiusFrame=0;}
    /** Keep the chosen world vector when Rewound Speed supplies the horizontal magnitude. */
    public static double[] speedDirection(){TargetStrafeModule m=module(TargetStrafeModule.class);if(m==null||!m.isEnabled()||m.steering==null||!m.controlling()||!m.dependenciesActive())return null;MoveFixModule fix=module(MoveFixModule.class);return fix!=null&&fix.ownsForcedMovement(m.getId())?m.steering:null;}
    @Override public void render(float partial) {
        if (target == null || target.worldObj != mc.theWorld || !preview.isEnabled()) {
            lastRadiusFrame = 0;
            return;
        }
        double x = target.lastTickPosX + (target.posX - target.lastTickPosX) * partial;
        double y = target.getEntityBoundingBox().minY + (target.lastTickPosY - target.posY) * (1 - partial) + .03;
        double z = target.lastTickPosZ + (target.posZ - target.lastTickPosZ) * partial;
        boolean dots = lineStyle.is("Dots"), dashed = lineStyle.is("Dotted Line"), hexagon = lineStyle.is("Hexagon");
        boolean gradient = !radiusColorMode.is("Static");
        long now = gradient ? System.nanoTime() : 0;
        if (lastRadiusFrame != 0 && gradient) {
            radiusPhase = (radiusPhase + (now - lastRadiusFrame) * 1E-9 * radiusRotateSpeed.getDouble()) % 1;
        }
        lastRadiusFrame = now;

        int count = hexagon ? (gradient ? 72 : 6) : (dots || dashed ? marks.getInt() : 64);
        int vertexCount = dashed ? count * 2 : count;
        List<Vec3> ring = new ArrayList<>(vertexCount + 1);
        int[] colors = gradient ? new int[vertexCount] : null;
        double dash = dashLength.getDouble() / 100;
        double outerRadius = radius.getDouble();
        double hexHalfSide = Math.PI / 6;
        for (int i = 0; i < vertexCount; i++) {
            double turn = dashed ? (i / 2 + (i % 2) * dash) / count : (double) i / count;
            double angle = turn * 2 * Math.PI;
            double distance = outerRadius;
            if (hexagon && gradient) {
                // Sample additional vertices on each flat edge so the hue stays smooth through the corners.
                distance *= Math.cos(hexHalfSide) / Math.cos(angle % (2 * hexHalfSide) - hexHalfSide);
            }
            ring.add(new Vec3(x + Math.cos(angle) * distance, y, z + Math.sin(angle) * distance));
            if (gradient) colors[i] = radiusColor(turn - radiusPhase);
        }
        if (gradient) {
            int primitive = dots ? GL11.GL_POINTS : dashed ? GL11.GL_LINES : GL11.GL_LINE_LOOP;
            WorldDraw.gradient(ring, colors, dots ? dotSize.getFloat() : lineWidth.getFloat(), primitive);
        } else if (dots) WorldDraw.points(ring, color.getArgb(), dotSize.getFloat());
        else if (dashed) WorldDraw.segments(ring, color.getArgb(), lineWidth.getFloat());
        else {
            ring.add(ring.get(0));
            WorldDraw.lines(ring, color.getArgb(), lineWidth.getFloat(), false);
        }
    }

    int radiusColor(double turn) {
        int primary = color.getArgb();
        double phase = turn - Math.floor(turn);
        if (radiusColorMode.is("Rainbow")) {
            return (primary & 0xFF000000) | (Color.HSBtoRGB((float) phase, .65F, 1) & 0xFFFFFF);
        }
        if (radiusColorMode.is("Fade")) {
            float blend = (float) (.5 - .5 * Math.cos(phase * 2 * Math.PI));
            return RenderUtils.blend(primary, radiusFadeColor.getArgb(), blend);
        }
        return primary;
    }
}
