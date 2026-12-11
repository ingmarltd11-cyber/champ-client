package dev.dov.hack.champ.client.gui.dashboard;

import dev.dov.hack.champ.client.render.font.FontAsset;

public final class DashboardWidgetRenderer {
    private final DashboardPainter painter;

    public DashboardWidgetRenderer(DashboardPainter painter) { this.painter = painter; }

    public void section(float x, float y, float width, float height, float headerHeight, CharSequence title) {
        painter.panel(x, y, width, height, 8, DashboardColors.SURFACE, 1, DashboardColors.EDGE);
        painter.roundedRect(x + 1, y + headerHeight, width - 2, 1, 0, DashboardColors.EDGE);
        painter.roundedRect(x + 12, y + 11, 3, headerHeight - 22, 1.5f, DashboardColors.ACCENT);
        painter.text(FontAsset.INTER_SEMI_BOLD, title, x + 24, y + 9, 15, -1);
    }

    public void borderedPanel(float x, float y, float width, float height, float radius, int fill, int border) {
        painter.panel(x, y, width, height, radius, fill, 1.0f, border);
    }

    public void centeredText(FontAsset font, CharSequence text, float centerX, float y, float size, int color) {
        float width = painter.textWidth(font, text, size);
        painter.text(font, text, centerX - width * 0.5f, y, size, color);
    }

    public void rightAlignedText(FontAsset font, CharSequence text, float right, float y, float size, int color) {
        float width = painter.textWidth(font, text, size);
        painter.text(font, text, right - width, y, size, color);
    }

    public void editorScrollbar(int lineCount, float displayedFirstLine) {
        int visibleLines = 35;
        if (lineCount <= visibleLines) return;
        float top = 104.0f;
        float trackHeight = 828.0f;
        float thumbHeight = Math.max(40.0f, trackHeight * visibleLines / lineCount);
        float scrollRange = Math.max(1, lineCount - visibleLines);
        float thumbY = top + (trackHeight - thumbHeight) * displayedFirstLine / scrollRange;
        painter.roundedRect(1883.0f, top, 3.0f, trackHeight, 1.5f, 0x0affffff);
        painter.roundedRect(1882.0f, thumbY, 5.0f, thumbHeight, 2.5f, 0x40ffffff);
    }

    public void smallChevron(DashboardIcon icon, float centerX, float centerY, boolean enabled) {
        int tint = enabled ? -6710887 : 0x40ffffff;
        painter.icon(icon, centerX - 3.75f, centerY - 2.25f, 7.5f, 4.5f, 1.0f, tint);
    }
}
