package dev.deadlockmc.platform.client;

/** Match UI uses GUI units, not physical pixels. Keep shop at x5..117, ability cards at h-62, health and ammo at h-33. */
public record HudLayout(int scoreX,int scoreY,int scoreW,int hpX,int hpY,int hpW) {
    public static HudLayout fit(int w,int h){
        int scoreW=Math.min(236,Math.max(108,w-127));
        int scoreX=Math.max(Math.min(122,w-scoreW-4),(w-scoreW)/2);
        return new HudLayout(scoreX,4,scoreW,5,h-33,Math.min(190,Math.max(122,w/3)));
    }
    public static int scaledHealth(float minecraftHealth){return Math.max(0,Math.round(minecraftHealth*40f));}
    public static int fill(float value,float max,int pixels){
        if(!Float.isFinite(value)||!Float.isFinite(max)||value<=0||max<=0||pixels<=0)return 0;
        return Math.min(pixels,Math.max(1,Math.round(value/max*pixels)));
    }
}
