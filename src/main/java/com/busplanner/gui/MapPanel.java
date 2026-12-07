package com.busplanner.gui;

import com.busplanner.model.*;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.util.*;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Vẽ bản đồ: ô đường (từ WFC), lộ trình các tuyến, trạm, và hành trình của từng hành khách.
 *   - Hành trình của khách đang chọn: nét dày màu xanh đậm; các khách khác: nét mảnh mờ.
 *   - Đi bộ: nét đứt. Trạm đóng: chấm đỏ có dấu X.
 * Rê chuột lên trạm để xem tên và các tuyến đi qua; bấm vào trạm để chọn nó trong ô sự kiện.
 */
@SuppressWarnings("serial")
public final class MapPanel extends JPanel {
    private final AppState st;
    private IntConsumer onStopClicked = s -> { };

    // Phép biến đổi toạ độ (tính lại mỗi lần vẽ)
    private double scale = 1, offX = 0, offY = 0;
    private boolean hasMap;

    public MapPanel(AppState st) {
        this.st = st;
        setBackground(Palette.BG);
        setPreferredSize(new Dimension(760, 640));
        setToolTipText("");
        addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int s = stopAt(e.getX(), e.getY());
                if (s >= 0) onStopClicked.accept(s);
            }
        });
    }

    public void setOnStopClicked(IntConsumer c) { this.onStopClicked = c; }

    // ------------------------------------------------------------------ toạ độ
    private void computeTransform() {
        Network net = st.net;
        int w = getWidth(), h = getHeight();
        hasMap = net.map != null;
        double minX, minY, maxX, maxY;
        if (hasMap) {
            minX = 0; minY = 0; maxX = net.map.width; maxY = net.map.height;
        } else {
            minX = minY = Double.MAX_VALUE; maxX = maxY = -Double.MAX_VALUE;
            for (Stop s : net.stops) {
                minX = Math.min(minX, s.x); minY = Math.min(minY, s.y);
                maxX = Math.max(maxX, s.x + 1); maxY = Math.max(maxY, s.y + 1);
            }
            minX -= 1; minY -= 1; maxX += 1; maxY += 1;
        }
        double margin = 16;
        scale = Math.min((w - 2 * margin) / (maxX - minX), (h - 2 * margin) / (maxY - minY));
        offX = margin + ((w - 2 * margin) - scale * (maxX - minX)) / 2 - minX * scale;
        offY = margin + ((h - 2 * margin) - scale * (maxY - minY)) / 2 - minY * scale;
    }

    /** Tâm của ô (x, y) trên màn hình. */
    private Point2D.Double cell(double x, double y) {
        return new Point2D.Double(offX + (x + 0.5) * scale, offY + (y + 0.5) * scale);
    }

    private Point2D.Double stopPt(int stopId) {
        Stop s = st.net.stop(stopId);
        return cell(s.x, s.y);
    }

    private int stopAt(int mx, int my) {
        if (st.net == null) return -1;
        computeTransform();
        int best = -1;
        double bestD = 12 * 12;
        for (Stop s : st.net.stops) {
            Point2D.Double p = stopPt(s.id);
            double d = (p.x - mx) * (p.x - mx) + (p.y - my) * (p.y - my);
            if (d < bestD) { bestD = d; best = s.id; }
        }
        return best;
    }

    @Override public String getToolTipText(MouseEvent e) {
        int s = stopAt(e.getX(), e.getY());
        if (s < 0) return null;
        Stop stop = st.net.stop(s);
        TreeSet<String> lines = new TreeSet<>();
        for (Trip t : st.net.trips) if (t.indexOf(s) >= 0) lines.add(t.line);
        String closed = stop.hasClosure() ? "<br><font color='red'>ĐÓNG từ " + Time.fmt(stop.closedFrom) + "</font>" : "";
        return "<html><b>" + stop.name + "</b> (ô " + stop.x + "," + stop.y + ")<br>Tuyến: " + String.join(", ", lines) + closed + "</html>";
    }

    // ------------------------------------------------------------------ vẽ
    @Override protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        if (st.net == null) {
            g0.setColor(Palette.MUTED);
            g0.drawString("Chưa có kịch bản. Hãy mở một kịch bản demo hoặc sinh thành phố.", 20, 30);
            return;
        }
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        computeTransform();
        if (hasMap) drawCity(g);
        drawLines(g);
        drawBookings(g);
        drawStops(g);
        drawLegend(g);
        g.dispose();
    }

    private void drawCity(Graphics2D g) {
        CityMap m = st.net.map;
        g.setColor(Palette.BLOCK);
        g.fill(new Rectangle.Double(offX, offY, m.width * scale, m.height * scale));
        g.setColor(Palette.ROAD);
        g.setStroke(new BasicStroke((float) Math.max(2, scale * 0.42), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int y = 0; y < m.height; y++)
            for (int x = 0; x < m.width; x++) {
                int mask = m.roadMask[m.idx(x, y)];
                if (mask == 0) continue;
                Point2D.Double c = cell(x, y);
                for (int d = 0; d < 4; d++)
                    if ((mask & CityMap.DIR_BIT[d]) != 0)
                        g.draw(new java.awt.geom.Line2D.Double(c.x, c.y, c.x + CityMap.DX[d] * scale / 2, c.y + CityMap.DY[d] * scale / 2));
            }
    }

    /** Lộ trình tuyến: theo dãy ô (nếu có bản đồ) hoặc nối thẳng các trạm của chuyến đầu tiên. */
    private void drawLines(Graphics2D g) {
        Network net = st.net;
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        if (hasMap && !net.linePaths.isEmpty()) {
            for (Map.Entry<String, int[]> e : net.linePaths.entrySet()) {
                g.setColor(Palette.withAlpha(Palette.line(e.getKey()), 110));
                g.draw(cellPath(e.getValue(), 0, e.getValue().length - 1, lineOffset(e.getKey())));
            }
        } else {
            Set<String> drawn = new HashSet<>();
            for (Trip t : net.trips) {
                if (!drawn.add(t.line)) continue;
                g.setColor(Palette.withAlpha(Palette.line(t.line), 110));
                Path2D.Double p = new Path2D.Double();
                for (int i = 0; i < t.stopCount(); i++) {
                    Point2D.Double q = stopPt(t.stops[i]);
                    if (i == 0) p.moveTo(q.x, q.y); else p.lineTo(q.x, q.y);
                }
                g.draw(p);
            }
        }
    }

    /** Lệch nhẹ mỗi tuyến để các tuyến chạy chung một con đường không đè lên nhau hoàn toàn. */
    private double lineOffset(String line) {
        int h = Math.abs(line.hashCode()) % 5;
        return (h - 2) * Math.max(1, scale * 0.08);
    }

    private Path2D.Double cellPath(int[] cells, int from, int to, double off) {
        Path2D.Double p = new Path2D.Double();
        int w = st.net.map.width;
        int step = from <= to ? 1 : -1;
        boolean first = true;
        for (int i = from; ; i += step) {
            Point2D.Double c = cell(cells[i] % w, cells[i] / w);
            if (first) { p.moveTo(c.x + off, c.y + off); first = false; } else p.lineTo(c.x + off, c.y + off);
            if (i == to) break;
        }
        return p;
    }

    /**
     * Mỗi khách một màu riêng (Palette.passenger theo thứ tự trong bảng). Các nét được dịch lệch nhẹ theo
     * chỉ số khách để hai khách đi chung một đoạn vẫn nhìn thấy cả hai. Khách đang chọn: nét dày có viền trắng.
     */
    private void drawBookings(Graphics2D g) {
        List<Booking> list = st.bookings();
        Booking sel = st.selectedBooking();
        int selIdx = -1;
        for (int i = 0; i < list.size(); i++) {
            Booking b = list.get(i);
            if (b == sel) { selIdx = i; continue; }
            if (b.isServed()) drawItinerary(g, b.itinerary, Palette.withAlpha(Palette.passenger(i), sel == null ? 200 : 110), false, i);
        }
        if (sel != null && sel.isServed()) drawItinerary(g, sel.itinerary, Palette.passenger(selIdx), true, selIdx);
        if (sel != null) {
            markStop(g, sel.request.origin, Palette.OK, "Đi");
            markStop(g, sel.request.dest, Palette.BAD, "Đến");
        }
    }

    private void drawItinerary(Graphics2D g, Itinerary it, Color c, boolean selected, int paxIndex) {
        double off = ((paxIndex % 5) - 2) * Math.max(1.5, scale * 0.06);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.translate(off, off);
        for (int pass = selected ? 0 : 1; pass < 2; pass++) {    // pass 0: viền trắng cho khách được chọn
            boolean halo = pass == 0;
            for (Leg l : it.legs) {
                float w = l.isRide() ? (selected ? 6f : 3f) : (selected ? 3f : 2f);
                if (halo) w += 4f;
                g2.setColor(halo ? Color.WHITE : c);
                if (l.isRide()) {
                    g2.setStroke(new BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    for (int i = l.boardIdx; i < l.alightIdx; i++) g2.draw(segment(l.trip, i));
                } else {
                    g2.setStroke(new BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[]{6f, 5f}, 0f));
                    g2.draw(new java.awt.geom.Line2D.Double(stopPt(l.walkFrom), stopPt(l.walkTo)));
                }
            }
        }
        g2.dispose();
    }

    /** Hình của đoạn i (trạm i -> i+1) của chuyến: đi theo lộ trình tuyến trên bản đồ nếu có, ngược lại nối thẳng. */
    private Shape segment(Trip t, int i) {
        int a = t.stops[i], b = t.stops[i + 1];
        int[] path = st.net.linePaths.get(t.line);
        if (hasMap && path != null) {
            int w = st.net.map.width;
            int ca = st.net.map.idx(st.net.stop(a).x, st.net.stop(a).y), cb = st.net.map.idx(st.net.stop(b).x, st.net.stop(b).y);
            int ia = -1, ib = -1;
            for (int k = 0; k < path.length; k++) { if (path[k] == ca) ia = k; if (path[k] == cb) ib = k; }
            if (ia >= 0 && ib >= 0 && w > 0) return cellPath(path, ia, ib, 0);
        }
        return new java.awt.geom.Line2D.Double(stopPt(a), stopPt(b));
    }

    private void drawStops(Graphics2D g) {
        Network net = st.net;
        int[] linesAt = new int[net.stops.size()];
        Map<Integer, Set<String>> seen = new HashMap<>();
        for (Trip t : net.trips)
            for (int s : t.stops) if (seen.computeIfAbsent(s, k -> new HashSet<>()).add(t.line)) linesAt[s]++;
        boolean labels = net.stops.size() <= 70 || scale >= 18;
        g.setFont(Palette.SMALL);
        for (Stop s : net.stops) {
            Point2D.Double p = stopPt(s.id);
            double r = linesAt[s.id] >= 3 ? 6 : 4.5;
            if (net.stops.size() <= 12) r = 9;
            g.setColor(s.hasClosure() ? Palette.BAD : Color.WHITE);
            g.fill(new java.awt.geom.Ellipse2D.Double(p.x - r, p.y - r, 2 * r, 2 * r));
            g.setColor(Palette.TEXT);
            g.setStroke(new BasicStroke(1.4f));
            g.draw(new java.awt.geom.Ellipse2D.Double(p.x - r, p.y - r, 2 * r, 2 * r));
            if (s.hasClosure()) {
                g.setColor(Color.WHITE);
                g.draw(new java.awt.geom.Line2D.Double(p.x - r / 2, p.y - r / 2, p.x + r / 2, p.y + r / 2));
                g.draw(new java.awt.geom.Line2D.Double(p.x - r / 2, p.y + r / 2, p.x + r / 2, p.y - r / 2));
            }
            if (labels) {
                g.setColor(Palette.TEXT);
                g.setFont(net.stops.size() <= 12 ? Palette.BOLD : Palette.SMALL);
                g.drawString(s.name, (float) (p.x + r + 2), (float) (p.y - r));
            }
        }
    }

    private void markStop(Graphics2D g, int stopId, Color c, String text) {
        Point2D.Double p = stopPt(stopId);
        double r = 11;
        g.setColor(c);
        g.setStroke(new BasicStroke(3f));
        g.draw(new java.awt.geom.Ellipse2D.Double(p.x - r, p.y - r, 2 * r, 2 * r));
        g.setFont(Palette.BOLD);
        g.drawString(text, (float) (p.x - r), (float) (p.y + r + 13));
    }

    private void drawLegend(Graphics2D g) {
        Set<String> lines = new TreeSet<>(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder()));
        for (Trip t : st.net.trips) lines.add(t.line);
        g.setFont(Palette.SMALL);
        int x = 8, y = 8, rowH = 15, cols = lines.size() > 12 ? 2 : 1;
        int rows = (lines.size() + cols - 1) / cols;
        int boxW = 64 * cols + 8;
        g.setColor(new Color(255, 255, 255, 215));
        g.fillRoundRect(x, y, boxW, rows * rowH + 26, 8, 8);
        g.setColor(Palette.TEXT);
        g.drawString("Tuyến", x + 6, y + 14);
        int i = 0;
        for (String l : lines) {
            int cx = x + 6 + (i / rows) * 64, cy = y + 24 + (i % rows) * rowH;
            g.setColor(Palette.line(l));
            g.fillRect(cx, cy, 18, 5);
            g.setColor(Palette.TEXT);
            g.drawString(l, cx + 22, cy + 7);
            i++;
        }
    }
}
