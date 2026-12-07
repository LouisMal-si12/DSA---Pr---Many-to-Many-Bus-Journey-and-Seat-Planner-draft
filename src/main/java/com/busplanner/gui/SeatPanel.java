package com.busplanner.gui;

import com.busplanner.model.*;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Mức chiếm ghế theo TỪNG ĐOẠN của các chuyến đang có khách (yêu cầu của đề: "per-trip seat occupancy").
 * Mỗi hàng là một chuyến; mỗi ô là một đoạn giữa hai trạm, ghi "đã đặt/sức chứa", tô màu theo độ đầy.
 * Chuyến mà khách đang chọn sử dụng được đưa lên đầu và in đậm.
 */
@SuppressWarnings("serial")
public final class SeatPanel extends JPanel implements Scrollable {
    private final AppState st;
    private static final int ROW_H = 46, LABEL_W = 120, CELL_W = 64;

    public SeatPanel(AppState st) {
        this.st = st;
        setBackground(Color.WHITE);
    }

    private List<Trip> tripsToShow() {
        Set<Trip> out = new LinkedHashSet<>();
        Booking sel = st.selectedBooking();
        if (sel != null && sel.isServed()) for (Leg l : sel.itinerary.rides()) out.add(l.trip);
        if (st.rm != null)
            for (Trip t : st.net.trips)
                for (int s = 0; s < t.segmentCount(); s++)
                    if (st.rm.ledger().occupied(t, s) > 0) { out.add(t); break; }
        return new ArrayList<>(out);
    }

    @Override public Dimension getPreferredSize() {
        if (st.net == null) return new Dimension(400, 200);
        List<Trip> trips = tripsToShow();
        int maxSeg = 1;
        for (Trip t : trips) maxSeg = Math.max(maxSeg, t.segmentCount());
        return new Dimension(LABEL_W + maxSeg * CELL_W + 40, 40 + Math.max(1, trips.size()) * ROW_H);
    }

    @Override protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(Palette.NORMAL);
        if (st.rm == null) {
            g.setColor(Palette.MUTED);
            g.drawString("Bấm \"Chạy\" để xem mức chiếm ghế từng đoạn.", 12, 24);
            return;
        }
        List<Trip> trips = tripsToShow();
        g.setColor(Palette.TEXT);
        g.drawString("Ghế đã đặt / sức chứa trên từng đoạn (chỉ hiện chuyến có khách)", 12, 18);
        if (trips.isEmpty()) {
            g.setColor(Palette.MUTED);
            g.drawString("Chưa có chuyến nào có khách.", 12, 40);
            return;
        }
        Booking sel = st.selectedBooking();
        int y = 32;
        for (Trip t : trips) {
            boolean used = false;
            if (sel != null && sel.isServed()) for (Leg l : sel.itinerary.rides()) used |= l.trip == t;
            g.setFont(used ? Palette.BOLD : Palette.NORMAL);
            g.setColor(Palette.line(t.line));
            g.fillRect(8, y + 6, 6, 18);
            g.setColor(used ? Palette.SELECT : Palette.TEXT);
            g.drawString(t.name, 18, y + 16);
            g.setFont(Palette.SMALL);
            g.setColor(Palette.MUTED);
            g.drawString("sức chứa " + t.capacity, 18, y + 29);
            for (int s = 0; s < t.segmentCount(); s++) {
                int x = LABEL_W + s * CELL_W;
                int occ = st.rm.ledger().occupied(t, s);
                boolean selSeg = false;
                if (sel != null && sel.isServed())
                    for (Leg l : sel.itinerary.rides()) if (l.trip == t && s >= l.boardIdx && s < l.alightIdx) selSeg = true;
                g.setColor(Palette.load(occ, t.capacity));
                g.fillRect(x, y + 4, CELL_W - 4, 22);
                g.setColor(selSeg ? Palette.SELECT : Palette.GRID);
                g.setStroke(new BasicStroke(selSeg ? 2.5f : 1f));
                g.drawRect(x, y + 4, CELL_W - 4, 22);
                g.setColor(Palette.TEXT);
                g.setFont(Palette.BOLD);
                String txt = occ + "/" + t.capacity;
                g.drawString(txt, x + (CELL_W - 4 - g.getFontMetrics().stringWidth(txt)) / 2, y + 20);
                g.setFont(Palette.SMALL);
                g.setColor(Palette.MUTED);
                String name = st.net.stop(t.stops[s]).name;
                g.drawString(name, x - 2, y + 40);
                if (s == t.segmentCount() - 1) g.drawString(st.net.stop(t.stops[s + 1]).name, x + CELL_W - 6, y + 40);
            }
            y += ROW_H;
        }
    }

    // Scrollable: cuộn mượt theo hàng
    @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
    @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return ROW_H / 2; }
    @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return ROW_H * 4; }
    /** Giãn theo chiều ngang của khung nếu khung rộng hơn nội dung; hẹp hơn thì hiện thanh cuộn ngang. */
    @Override public boolean getScrollableTracksViewportWidth() {
        return getParent() instanceof JViewport && getParent().getWidth() > getPreferredSize().width;
    }
    @Override public boolean getScrollableTracksViewportHeight() { return false; }
}
