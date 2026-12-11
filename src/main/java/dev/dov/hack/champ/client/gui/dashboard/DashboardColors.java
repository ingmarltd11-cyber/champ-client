package dev.dov.hack.champ.client.gui.dashboard;

public final class DashboardColors {
    public static final int SURFACE = 0xff142127;
    public static final int RAISED = 0xff203137;
    public static final int EDGE = 0xff35494f;
    public static final int ACCENT = 0xff83e4c4;
    public static final int MUTED = 0xffafc5c6;

    private DashboardColors() {
    }

    
    public static float brightness(int color) {
        return Math.max(color >> 16 & 0xff, Math.max(color >> 8 & 0xff, color & 0xff)) / 255.0f;
    }

    
    public static int interpolate(int from, int to, float progress) {
        float amount = Math.clamp(progress, 0.0f, 1.0f);
        int alpha = Math.round((from >>> 24 & 0xff)
                + ((to >>> 24 & 0xff) - (from >>> 24 & 0xff)) * amount);
        int red = Math.round((from >>> 16 & 0xff)
                + ((to >>> 16 & 0xff) - (from >>> 16 & 0xff)) * amount);
        int green = Math.round((from >>> 8 & 0xff)
                + ((to >>> 8 & 0xff) - (from >>> 8 & 0xff)) * amount);
        int blue = Math.round((from & 0xff) + ((to & 0xff) - (from & 0xff)) * amount);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    
    public static int multiplyAlpha(int color, float opacity) {
        int alpha = Math.round((color >>> 24 & 0xff) * opacity);
        return color & 0x00ffffff | alpha << 24;
    }
}
