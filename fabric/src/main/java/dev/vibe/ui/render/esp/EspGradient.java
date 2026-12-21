package dev.vibe.ui.render.esp;

import dev.vibe.module.impl.visual.Esp2DSettings.Gradient;

/** CPU reference also used by the editor strip and the shader's uniform preparation. */
public final class EspGradient {
    public final float[] positions;
    public final int[] colors;
    public final float dx, dy, phase;
    /** Static horizontal gradient for rounded UI surfaces. */
    public EspGradient(int start, int end) {
        positions = new float[] {0, 1};
        colors = new int[] {start, end};
        dx = 1;
        dy = phase = 0;
    }
    public EspGradient(Gradient gradient, double seconds) {
        this(gradient,seconds,0,false);
    }
    public EspGradient(Gradient gradient, double seconds,int team,boolean hurt) {
        int n=gradient.count.getInt();
        // Stable insertion sort by position: the same order as a stable sort with
        // Double.compare, without boxing indices for every paint of every frame.
        int[] indices=new int[n]; double[] keys=new double[n];
        for(int i=0;i<n;i++) { keys[i]=gradient.positions.get(i).getDouble(); int j=i-1;
            while(j>=0 && Double.compare(keys[indices[j]],keys[i])>0) { indices[j+1]=indices[j]; j--; }
            indices[j+1]=i; }
        positions=new float[n]; colors=new int[n];
        for(int i=0;i<n;i++) { positions[i]=gradient.positions.get(indices[i]).getFloat(); colors[i]=gradient.colors.get(indices[i]).resolve(team,hurt); }
        double angle=Math.toRadians(gradient.direction.getDouble()); dx=(float)Math.cos(angle); dy=(float)Math.sin(angle);
        phase=(float)((seconds*gradient.speed.getDouble())%2);
    }
    public int sample(float x, float y, float width, float height) {
        float extent=Math.abs(dx)*width+Math.abs(dy)*height;
        float t=.5F+((x-width*.5F)*dx+(y-height*.5F)*dy)/Math.max(.001F,extent);
        return at(triangle(t+phase));
    }
    public int at(float t) {
        if(t<=positions[0]) return colors[0];
        for(int i=1;i<colors.length;i++) if(t<=positions[i]) {
            float blend=Math.max(0,Math.min(1,(t-positions[i-1])/Math.max(.00001F,positions[i]-positions[i-1])));
            return blend(colors[i-1],colors[i],blend);
        }
        return colors[colors.length-1];
    }
    public static float triangle(float t) { float p=(t%2+2)%2; return p<=1?p:2-p; }
    public static int blend(int a,int b,float t) {
        int result=0; for(int shift=0;shift<=24;shift+=8) result|=Math.round(((a>>>shift)&255)*(1-t)+((b>>>shift)&255)*t)<<shift;
        return result;
    }
}
