package dev.vibe.module.impl.meme;

import dev.vibe.features.FeatureModule;
import dev.vibe.features.BobbleheadSpring;
import dev.vibe.module.Category;
import dev.vibe.setting.NumberSetting;

public final class BobbleheadModule extends FeatureModule {
    public final NumberSetting strength=addSetting(new NumberSetting("Strength",.65,0,2,.05));
    public final NumberSetting damping=addSetting(new NumberSetting("Damping",.75,.45,.95,.01));
    private Object player;
    private final BobbleheadSpring spring = new BobbleheadSpring();
    public BobbleheadModule(){super("Bobblehead","A spring-driven cosmetic head wobble",Category.MEME);}
    @Override public void tick(){if(!playing()){clear();return;}if(player!=mc.thePlayer){player=mc.thePlayer;spring.start(mc.thePlayer.rotationYaw,(float)mc.thePlayer.motionY);return;}
        spring.tick(mc.thePlayer.rotationYaw,(float)mc.thePlayer.motionY,damping.getFloat());
    }
    public float roll(){return player==null?0:spring.roll(strength.getFloat());}public float pitch(){return player==null?0:spring.pitch(strength.getFloat());}
    private void clear(){player=null;}@Override protected void onDisable(){clear();}
}
