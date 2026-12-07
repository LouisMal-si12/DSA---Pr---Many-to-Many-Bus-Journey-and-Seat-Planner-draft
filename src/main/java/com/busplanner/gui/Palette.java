package com.busplanner.gui;

import java.awt.Color;
import java.awt.Font;
import java.util.HashMap;
import java.util.Map;

/** Màu và font dùng chung cho mọi panel, để giao diện nhất quán. */
public final class Palette {
    private Palette() {}

    public static final Color BG = new Color(0xFAFAF7);
    public static final Color BLOCK = new Color(0xEEEBE3);
    public static final Color ROAD = new Color(0xD5D8DE);
    public static final Color TEXT = new Color(0x2B2B2B);
    public static final Color MUTED = new Color(0x7A7A7A);
    public static final Color GRID = new Color(0xE3E3E3);
    public static final Color OK = new Color(0x2E7D32);
    public static final Color BAD = new Color(0xC62828);
    public static final Color WARN = new Color(0xEF6C00);
    public static final Color SELECT = new Color(0x1565C0);

    /** 12 màu dễ phân biệt cho tuyến (lặp lại nếu nhiều tuyến hơn). */
    private static final Color[] LINE_COLORS = {
            new Color(0x1f77b4), new Color(0xff7f0e), new Color(0x2ca02c), new Color(0xd62728),
            new Color(0x9467bd), new Color(0x8c564b), new Color(0xe377c2), new Color(0x17becf),
            new Color(0xbcbd22), new Color(0x393b79), new Color(0xad494a), new Color(0x637939)};

    private static final Map<String, Color> lineColor = new HashMap<>();

    public static Color line(String lineName) {
        return lineColor.computeIfAbsent(lineName, k -> LINE_COLORS[lineColor.size() % LINE_COLORS.length]);
    }

    public static void resetLines() { lineColor.clear(); }

    /** Màu riêng cho từng hành khách (theo thứ tự trong bảng) — đậm, khác với màu tuyến. */
    private static final Color[] PAX_COLORS = {
            new Color(0xD81B60), new Color(0x1E88E5), new Color(0x43A047), new Color(0xFB8C00),
            new Color(0x8E24AA), new Color(0x00ACC1), new Color(0x6D4C41), new Color(0xC0CA33),
            new Color(0x3949AB), new Color(0xF4511E), new Color(0x00897B), new Color(0x5E35B1)};

    public static Color passenger(int index) { return PAX_COLORS[Math.floorMod(index, PAX_COLORS.length)]; }

    /** Màu cho mức chiếm ghế: xanh (trống) -> cam -> đỏ (đầy). */
    public static Color load(int occupied, int capacity) {
        if (occupied <= 0) return new Color(0xF1F3F4);
        double r = Math.min(1.0, occupied / (double) capacity);
        if (r >= 1.0) return new Color(0xE57373);
        if (r >= 0.67) return new Color(0xFFB74D);
        return new Color(0x81C784);
    }

    public static Color withAlpha(Color c, int alpha) { return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha); }

    public static final Font SMALL = new Font(Font.SANS_SERIF, Font.PLAIN, 11);
    public static final Font NORMAL = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
    public static final Font BOLD = new Font(Font.SANS_SERIF, Font.BOLD, 12);
}
