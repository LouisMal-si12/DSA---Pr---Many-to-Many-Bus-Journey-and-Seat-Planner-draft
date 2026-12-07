package com.busplanner.gui;

import com.busplanner.model.*;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Dòng thời gian (kiểu Gantt) của từng hành khách — yêu cầu của đề: "departure and transfer timelines".
 *   xám nhạt = chờ (từ lúc sẵn sàng tới lúc lên xe hoặc chờ chuyển tuyến)
 *   thanh màu tuyến = đang đi xe (ghi tên chuyến)
 *   gạch chéo = đi bộ
 *   vạch đỏ dọc = thời điểm mô phỏng hiện tại (sự kiện gần nhất)
 * Bấm vào một hàng để chọn khách đó.
 */
@SuppressWarnings("serial")
public final class TimelinePanel extends JPanel implements Scrollable {
    private final AppState st;
    private static final int ROW_H = 30, LABEL_W = 70, TOP = 34;
    private IntConsumer onSelect = id -> { };

    public TimelinePanel(AppState st) {
        this.st = st;
        setBackground(Color.WHITE);
        addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                int row = (e.getY() - TOP) / ROW_H;
                List<Booking> list = st.bookings();
                if (row >= 0 && row < list.size()) onSelect.accept(list.get(row).request.id);
            }
        });
    }

    public void setOnSelect(IntConsumer c) { this.onSelect = c; }

    @Override public Dimension getPreferredSize() {
        int n = st.sim == null ? 1 : st.bookings().size();
        return new Dimension(560, TOP + n * ROW_H + 20);
    }

    @Override protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(Palette.NORMAL);
        List<Booking> list = st.bookings();
        if (list.isEmpty()) {
            g.setColor(Palette.MUTED);
            g.drawString("Bấm \"Chạy\" để xem dòng thời gian của từng khách.", 12, 24);
            return;
        }
        int tMin = Integer.MAX_VALUE, tMax = Integer.MIN_VALUE;
        for (Booking b : list) {
            tMin = Math.min(tMin, b.request.earliestDep);
            tMax = Math.max(tMax, b.request.earliestDep + 600);
            if (b.isServed()) tMax = Math.max(tMax, b.itinerary.arrivalTime());
        }
        tMin = (tMin / 300) * 300;                 // làm tròn xuống 5 phút
        tMax = ((tMax + 299) / 300) * 300;
        int w = Math.max(200, getWidth() - LABEL_W - 60);   // chừa lề phải cho nhãn giờ đến
        double px = w / (double) Math.max(1, tMax - tMin);

        // Trục thời gian
        g.setFont(Palette.SMALL);
        int step = (tMax - tMin) > 3 * 3600 ? 1800 : (tMax - tMin) > 3600 ? 900 : 300;
        for (int t = tMin; t <= tMax; t += step) {
            int x = LABEL_W + (int) ((t - tMin) * px);
            g.setColor(Palette.GRID);
            g.drawLine(x, TOP - 6, x, TOP + list.size() * ROW_H);
            g.setColor(Palette.MUTED);
            g.drawString(Time.fmt(t), x - 14, TOP - 10);
        }

        Booking sel = st.selectedBooking();
        for (int i = 0; i < list.size(); i++) {
            Booking b = list.get(i);
            int y = TOP + i * ROW_H;
            if (b == sel) {
                g.setColor(new Color(0xE3F2FD));
                g.fillRect(0, y, getWidth(), ROW_H);
            }
            g.setFont(b == sel ? Palette.BOLD : Palette.NORMAL);
            g.setColor(Palette.TEXT);
            g.drawString(b.request.name, 8, y + 19);
            int x0 = LABEL_W + (int) ((b.request.earliestDep - tMin) * px);
            g.setColor(Palette.TEXT);
            g.fillOval(x0 - 3, y + 12, 6, 6);                  // mốc sẵn sàng
            if (!b.isServed()) {
                g.setColor(Palette.BAD);
                g.setFont(Palette.BOLD);
                g.drawString("không phục vụ: " + b.reason, x0 + 8, y + 19);
                continue;
            }
            int cur = b.request.earliestDep;
            for (Leg l : b.itinerary.legs) {
                if (l.isRide()) {
                    drawBar(g, cur, l.boardTime(), tMin, px, y, new Color(0xE0E0E0), null);   // chờ
                    drawBar(g, l.boardTime(), l.alightTime(), tMin, px, y, Palette.line(l.trip.line), l.trip.name);
                    cur = l.alightTime();
                } else {
                    int end = cur + l.walkSeconds;
                    int xa = LABEL_W + (int) ((cur - tMin) * px), xb = LABEL_W + (int) ((end - tMin) * px);
                    g.setColor(Palette.MUTED);
                    for (int x = xa; x < xb; x += 4) g.drawLine(x, y + 22, Math.min(xb, x + 4), y + 8);
                    g.drawRect(xa, y + 8, Math.max(1, xb - xa), 14);
                    cur = end;
                }
            }
            g.setFont(Palette.SMALL);
            g.setColor(Palette.TEXT);
            int xe = LABEL_W + (int) ((b.itinerary.arrivalTime() - tMin) * px);
            g.drawString(Time.fmt(b.itinerary.arrivalTime()), xe + 4, y + 19);
        }

        if (st.simTime >= tMin && st.simTime <= tMax) {
            int x = LABEL_W + (int) ((st.simTime - tMin) * px);
            g.setColor(Palette.BAD);
            g.setStroke(new BasicStroke(2f));
            g.drawLine(x, TOP - 4, x, TOP + list.size() * ROW_H);
            g.setFont(Palette.BOLD);
            g.drawString("bây giờ " + Time.fmt(st.simTime), x + 4, TOP + list.size() * ROW_H + 14);
        }
    }

    private void drawBar(Graphics2D g, int a, int b, int tMin, double px, int y, Color c, String text) {
        if (b <= a) return;
        int xa = LABEL_W + (int) ((a - tMin) * px), xb = LABEL_W + (int) ((b - tMin) * px);
        g.setColor(c);
        g.fillRoundRect(xa, y + 8, Math.max(2, xb - xa), 14, 6, 6);
        if (text != null && xb - xa > 40) {
            g.setColor(Color.WHITE);
            g.setFont(Palette.SMALL);
            String t = text;
            while (t.length() > 2 && g.getFontMetrics().stringWidth(t) > xb - xa - 6) t = t.substring(0, t.length() - 1);
            g.drawString(t, xa + 3, y + 19);
        }
    }

    @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
    @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return ROW_H; }
    @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return ROW_H * 5; }
    @Override public boolean getScrollableTracksViewportWidth() { return true; }
    @Override public boolean getScrollableTracksViewportHeight() { return false; }
}
