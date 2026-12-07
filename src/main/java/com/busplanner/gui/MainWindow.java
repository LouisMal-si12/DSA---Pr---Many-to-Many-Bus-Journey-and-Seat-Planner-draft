package com.busplanner.gui;

import com.busplanner.coord.PlanResult;
import com.busplanner.gen.CityGenerator;
import com.busplanner.gen.GenParams;
import com.busplanner.gen.RequestGenerator;
import com.busplanner.io.Scenario;
import com.busplanner.io.ScenarioIO;
import com.busplanner.model.*;
import com.busplanner.sim.Event;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.TitledBorder;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Cửa sổ chính. Bố cục:
 *   ┌ thanh công cụ: nạp kịch bản / sinh thành phố / chọn planner + sổ ghế / Chạy / So sánh ┐
 *   │ bản đồ (trái)                 │ tab: Yêu cầu | Ghế theo đoạn | Dòng thời gian | So sánh │
 *   ├ sự kiện động: loại + tham số + Áp dụng / Sự kiện kế tiếp ─────────────────────────────┤
 *   └ nhật ký + thanh trạng thái (phục vụ, lỗi checker, thời gian tính, replan) ─────────────┘
 */
@SuppressWarnings("serial")
public final class MainWindow extends JFrame {
    final AppState st = new AppState();
    final Path scenarioDir;

    final MapPanel map = new MapPanel(st);
    final SeatPanel seats = new SeatPanel(st);
    final TimelinePanel timeline = new TimelinePanel(st);
    final BookingTableModel tableModel = new BookingTableModel();
    final JTable table = new JTable(tableModel);
    final CompareTableModel compareModel = new CompareTableModel();
    final JTabbedPane tabs = new JTabbedPane();
    final JTextArea logArea = new JTextArea(6, 80);

    final JComboBox<String> plannerBox = new JComboBox<>(AppState.PLANNERS);
    final JComboBox<String> ledgerBox = new JComboBox<>(AppState.LEDGERS);
    final JSpinner seedSp = new JSpinner(new SpinnerNumberModel(7, 1, 99999, 1));
    final JSpinner stopsSp = new JSpinner(new SpinnerNumberModel(50, 50, 300, 10));
    final JSpinner capSp = new JSpinner(new SpinnerNumberModel(2, 1, 60, 1));
    final JSpinner reqSp = new JSpinner(new SpinnerNumberModel(10, 1, 200, 1));
    final JComboBox<String> windowBox = new JComboBox<>(new String[]{"cao điểm 07:00–08:00", "cuối ngày 09:00–09:25"});

    // Sự kiện
    final JComboBox<String> evType = new JComboBox<>(new String[]{"Trễ chuyến", "Đóng trạm", "Mở lại trạm", "Yêu cầu mới"});
    final JTextField evTime = new JTextField("08:00", 5);
    final JComboBox<Item> evTrip = new JComboBox<>();
    final JComboBox<Item> evTripStop = new JComboBox<>();
    final JSpinner evMinutes = new JSpinner(new SpinnerNumberModel(10, 1, 120, 1));
    final JComboBox<Item> evStop = new JComboBox<>();
    final JComboBox<Item> evOrigin = new JComboBox<>();
    final JComboBox<Item> evDest = new JComboBox<>();
    final JTextField evReady = new JTextField("08:00", 5);
    final JPanel evCards = new JPanel(new CardLayout());
    final JButton nextEventBtn = new JButton("Sự kiện kế tiếp của kịch bản");

    final JLabel statusServed = new JLabel(), statusChecker = new JLabel(), statusPlan = new JLabel(), statusReplan = new JLabel();

    /** Mục trong combobox: hiển thị tên, giữ id. */
    static final class Item {
        final int id; final String text;
        Item(int id, String text) { this.id = id; this.text = text; }
        @Override public String toString() { return text; }
    }

    public MainWindow(Path scenarioDir) {
        super("Bus Journey & Seat Planner — A18 (Many-to-Many)");
        this.scenarioDir = scenarioDir;
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new BorderLayout());
        add(buildToolbar(), BorderLayout.NORTH);

        table.setRowHeight(22);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(false);
        table.getColumnModel().getColumn(8).setCellRenderer(new StatusRenderer());
        table.getColumnModel().getColumn(0).setCellRenderer(new PaxRenderer());
        int[] widths = {50, 46, 46, 62, 62, 62, 40, 36, 600};
        for (int i = 0; i < widths.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) return;
            int row = table.getSelectedRow();
            List<Booking> list = st.bookings();
            if (row >= 0 && row < list.size() && list.get(row).request.id != st.selectedRequestId) select(list.get(row).request.id);
        });
        JTable compareTable = new JTable(compareModel);
        compareTable.setRowHeight(24);

        tabs.addTab("Yêu cầu & hành trình", new JScrollPane(table));
        tabs.addTab("Ghế theo đoạn", new JScrollPane(seats));
        tabs.addTab("Dòng thời gian", new JScrollPane(timeline));
        JPanel cmp = new JPanel(new BorderLayout());
        cmp.add(new JScrollPane(compareTable), BorderLayout.CENTER);
        JLabel cmpHelp = new JLabel("<html>Bấm <b>So sánh 3 planner</b>: mỗi planner chạy trên bản sao sạch của cùng kịch bản. "
                + "FIFO là baseline theo thứ tự đặt chỗ; Hardest-first xếp khách ít phương án trước; "
                + "Branch&amp;Bound tìm cách gán tốt nhất trong tập ứng viên.</html>");
        cmpHelp.setBorder(new EmptyBorder(6, 6, 6, 6));
        cmp.add(cmpHelp, BorderLayout.NORTH);
        tabs.addTab("So sánh", cmp);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, map, tabs);
        split.setResizeWeight(0.55);
        add(split, BorderLayout.CENTER);

        JPanel south = new JPanel(new BorderLayout());
        south.add(buildEventPanel(), BorderLayout.NORTH);
        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        south.add(new JScrollPane(logArea), BorderLayout.CENTER);
        south.add(buildStatusBar(), BorderLayout.SOUTH);
        add(south, BorderLayout.SOUTH);

        map.setOnStopClicked(s -> {
            selectItem(evStop, s);
            selectItem(evOrigin, s);
            st.log("Đã chọn trạm " + st.net.stop(s).name + " cho ô sự kiện.");
        });
        timeline.setOnSelect(this::select);
        st.onLog(s -> { logArea.append(s + "\n"); logArea.setCaretPosition(logArea.getDocument().getLength()); });
        st.onChange(this::refresh);
        setSize(1500, 940);
        setLocationRelativeTo(null);
    }

    // ---------------------------------------------------------------- thanh công cụ
    private JComponent buildToolbar() {
        JPanel bar = new JPanel();
        bar.setLayout(new BoxLayout(bar, BoxLayout.Y_AXIS));
        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        row1.add(new JLabel("Kịch bản:"));
        row1.add(button("Đề A18 (R1, R2)", () -> loadFile("demo_spec.txt")));
        row1.add(button("Tranh chấp ghế", () -> loadFile("demo_conflict.txt")));
        row1.add(button("Chuyển tuyến + sự cố", () -> loadFile("demo_transfer.txt")));
        row1.add(button("Mở file…", this::openFile));
        row1.add(button("Lưu kịch bản…", this::saveFile));
        row1.add(new JSeparator(SwingConstants.VERTICAL));
        row1.add(new JLabel("Planner:"));
        row1.add(plannerBox);
        row1.add(new JLabel("Sổ ghế:"));
        row1.add(ledgerBox);
        JButton run = button("▶ Chạy", () -> st.run((String) plannerBox.getSelectedItem(), (String) ledgerBox.getSelectedItem()));
        run.setFont(run.getFont().deriveFont(Font.BOLD));
        row1.add(run);
        row1.add(button("So sánh 3 planner", () -> { st.compare((String) ledgerBox.getSelectedItem()); tabs.setSelectedIndex(3); }));
        row1.add(button("Tải lại", st::reload));

        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        row2.add(new JLabel("Sinh thành phố (WFC) — seed:"));
        row2.add(seedSp);
        row2.add(new JLabel("trạm ≥"));
        row2.add(stopsSp);
        row2.add(new JLabel("ghế/chuyến"));
        row2.add(capSp);
        row2.add(new JLabel("yêu cầu"));
        row2.add(reqSp);
        row2.add(windowBox);
        row2.add(button("Sinh", this::generate));
        bar.add(row1);
        bar.add(row2);
        return bar;
    }

    private JButton button(String text, Runnable action) {
        JButton b = new JButton(text);
        b.addActionListener(e -> {
            try { action.run(); }
            catch (RuntimeException ex) {
                st.log("LỖI: " + ex.getMessage());
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
            }
        });
        return b;
    }

    void loadFile(String name) {
        Path p = scenarioDir.resolve(name);
        loadSupplier(() -> {
            try { return ScenarioIO.load(p); }
            catch (Exception e) { throw new RuntimeException("Không đọc được " + p + ": " + e.getMessage(), e); }
        });
    }

    void loadSupplier(Supplier<Scenario> s) {
        Palette.resetLines();
        st.load(s);
        fillEventCombos();
    }

    private void openFile() {
        JFileChooser fc = new JFileChooser(scenarioDir.toFile());
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File f = fc.getSelectedFile();
        loadSupplier(() -> {
            try { return ScenarioIO.load(f.toPath()); }
            catch (Exception e) { throw new RuntimeException("Không đọc được " + f + ": " + e.getMessage(), e); }
        });
    }

    private void saveFile() {
        if (st.scenario == null) return;
        JFileChooser fc = new JFileChooser(scenarioDir.toFile());
        fc.setSelectedFile(new File(st.scenario.name.replaceAll("[^A-Za-z0-9_-]", "_") + ".txt"));
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            ScenarioIO.save(st.scenario, fc.getSelectedFile().toPath());
            st.log("Đã lưu " + fc.getSelectedFile());
        } catch (Exception e) { st.log("LỖI khi lưu: " + e.getMessage()); }
    }

    void generate() {
        long seed = ((Number) seedSp.getValue()).longValue();
        int stops = (Integer) stopsSp.getValue(), cap = (Integer) capSp.getValue(), reqs = (Integer) reqSp.getValue();
        boolean late = windowBox.getSelectedIndex() == 1;
        loadSupplier(() -> {
            GenParams p = new GenParams();
            p.seed = seed;
            p.targetStops = stops;
            p.capacity = cap;
            Network net = new CityGenerator(p).generate();
            Scenario sc = new Scenario("thành phố WFC seed=" + seed + ", " + net.stops.size() + " trạm, " + cap + " ghế", net);
            RequestGenerator rg = new RequestGenerator(net, seed);
            if (late) { rg.windowStart = Time.parse("09:00"); rg.windowEnd = Time.parse("09:25"); rg.hotShare = 0.8; }
            sc.requests.addAll(rg.generate(reqs));
            return sc;
        });
    }

    // ---------------------------------------------------------------- sự kiện
    private JComponent buildEventPanel() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        p.setBorder(new TitledBorder("Sự kiện động (áp dụng lên kế hoạch hiện tại, chỉ replan các booking bị ảnh hưởng)"));
        p.add(new JLabel("Lúc"));
        p.add(evTime);
        p.add(evType);

        JPanel delay = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        delay.add(new JLabel("chuyến")); delay.add(evTrip);
        delay.add(new JLabel("từ trạm")); delay.add(evTripStop);
        delay.add(new JLabel("thêm")); delay.add(evMinutes); delay.add(new JLabel("phút"));
        JPanel stop = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        stop.add(new JLabel("trạm")); stop.add(evStop);
        JPanel req = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        req.add(new JLabel("từ")); req.add(evOrigin); req.add(new JLabel("đến")); req.add(evDest);
        req.add(new JLabel("sẵn sàng lúc")); req.add(evReady);
        evCards.add(delay, "Trễ chuyến");
        evCards.add(stop, "Đóng trạm");
        evCards.add(new JPanel(), "dummy");
        evCards.add(req, "Yêu cầu mới");
        p.add(evCards);
        evType.addActionListener(e -> {
            String t = (String) evType.getSelectedItem();
            ((CardLayout) evCards.getLayout()).show(evCards, t.equals("Mở lại trạm") ? "Đóng trạm" : t);
        });
        evTrip.addActionListener(e -> fillTripStops());
        evTrip.setPrototypeDisplayValue(new Item(0, "L10>07:00:00 (00 khách)"));
        evStop.setPrototypeDisplayValue(new Item(0, "S100 (cửa)"));
        p.add(button("Áp dụng sự kiện", this::applyEvent));
        nextEventBtn.addActionListener(e -> st.nextScenarioEvent());
        p.add(nextEventBtn);
        return p;
    }

    private void fillEventCombos() {
        Network net = st.net;
        evTrip.removeAllItems(); evStop.removeAllItems(); evOrigin.removeAllItems(); evDest.removeAllItems();
        for (Trip t : net.trips) evTrip.addItem(new Item(t.id, t.name));
        for (Stop s : net.stops) {
            evStop.addItem(new Item(s.id, s.name));
            evOrigin.addItem(new Item(s.id, s.name));
            evDest.addItem(new Item(s.id, s.name));
        }
        if (net.stops.size() > 1) evDest.setSelectedIndex(net.stops.size() - 1);
        fillTripStops();
        evTime.setText(Time.fmt(st.suggestedEventTime()));
        evReady.setText(Time.fmt(st.suggestedEventTime()));
    }

    /** Đưa các chuyến đang có khách lên đầu danh sách để dễ chọn khi demo. */
    private void refreshTripCombo() {
        if (st.net == null) return;
        Item cur = (Item) evTrip.getSelectedItem();
        int curStopIdx = evTripStop.getSelectedIndex();
        List<Item> withPax = new ArrayList<>(), rest = new ArrayList<>();
        for (Trip t : st.net.trips) {
            int pax = 0;
            for (Booking b : st.bookings()) if (b.isServed()) for (Leg l : b.itinerary.rides()) if (l.trip == t) pax++;
            if (pax > 0) withPax.add(new Item(t.id, t.name + " (" + pax + " khách)"));
            else rest.add(new Item(t.id, t.name));
        }
        evTrip.removeAllItems();
        for (Item i : withPax) evTrip.addItem(i);
        for (Item i : rest) evTrip.addItem(i);
        if (cur != null) selectItem(evTrip, cur.id);
        fillTripStops();
        if (curStopIdx >= 0 && curStopIdx < evTripStop.getItemCount()) evTripStop.setSelectedIndex(curStopIdx);
    }

    private void fillTripStops() {
        evTripStop.removeAllItems();
        Item it = (Item) evTrip.getSelectedItem();
        if (it == null || st.net == null) return;
        Trip t = st.net.trips.get(it.id);
        for (int i = 0; i < t.stopCount(); i++)
            evTripStop.addItem(new Item(i, st.net.stop(t.stops[i]).name + " " + Time.fmt(t.dep[i])));
    }

    private static void selectItem(JComboBox<Item> box, int id) {
        for (int i = 0; i < box.getItemCount(); i++) if (box.getItemAt(i).id == id) { box.setSelectedIndex(i); return; }
    }

    private void applyEvent() {
        if (st.net == null) return;
        int time;
        try { time = Time.parse(evTime.getText()); }
        catch (RuntimeException e) { throw new IllegalArgumentException("Giờ sự kiện phải có dạng HH:MM"); }
        String type = (String) evType.getSelectedItem();
        Event e;
        switch (type) {
            case "Trễ chuyến":
                e = Event.delay(time, ((Item) evTrip.getSelectedItem()).id, ((Item) evTripStop.getSelectedItem()).id,
                        (Integer) evMinutes.getValue() * 60);
                break;
            case "Đóng trạm": e = Event.closeStop(time, ((Item) evStop.getSelectedItem()).id); break;
            case "Mở lại trạm": e = Event.reopenStop(time, ((Item) evStop.getSelectedItem()).id); break;
            default: {
                int o = ((Item) evOrigin.getSelectedItem()).id, d = ((Item) evDest.getSelectedItem()).id;
                int ready = Time.parse(evReady.getText());
                int id = 10_000 + st.bookings().size();
                e = Event.newRequest(time, new Request(id, "N" + (st.bookings().size() + 1), o, d, ready));
            }
        }
        st.apply(e);
        evTime.setText(Time.fmt(st.suggestedEventTime()));
    }

    // ---------------------------------------------------------------- trạng thái
    private JComponent buildStatusBar() {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 18, 3));
        for (JLabel l : new JLabel[]{statusServed, statusChecker, statusPlan, statusReplan}) {
            l.setFont(Palette.BOLD);
            p.add(l);
        }
        return p;
    }

    void select(int requestId) {
        st.selectedRequestId = requestId;
        st.fire();
    }

    void refresh() {
        tableModel.fireTableDataChanged();
        List<Booking> list = st.bookings();
        for (int i = 0; i < list.size(); i++)
            if (list.get(i).request.id == st.selectedRequestId) table.getSelectionModel().setSelectionInterval(i, i);
        compareModel.fireTableDataChanged();
        refreshTripCombo();
        map.repaint();
        seats.revalidate(); seats.repaint();
        timeline.revalidate(); timeline.repaint();
        int n = list.size();
        statusServed.setText(st.sim == null ? "Chưa lập kế hoạch" : "Phục vụ: " + st.servedCount() + "/" + n);
        statusChecker.setText(st.sim == null ? "" : st.lastCheckerErrors.isEmpty() ? "Checker: hợp lệ, 0 lỗi ghế"
                : "Checker: " + st.lastCheckerErrors.size() + " VI PHẠM");
        statusChecker.setForeground(st.lastCheckerErrors.isEmpty() ? Palette.OK : Palette.BAD);
        statusPlan.setText(st.lastPlan == null ? "" : String.format("Lập kế hoạch (%s): %.2f ms", st.lastPlan.plannerName, st.lastPlan.computeMillis()));
        statusReplan.setText(st.lastReplan == null ? "" : String.format("Replan gần nhất: %.3f ms", st.lastReplan.millis()));
        // Giờ gợi ý cho sự kiện kế tiếp không được lùi về trước thời điểm mô phỏng hiện tại.
        try {
            if (st.simTime >= 0 && Time.parse(evTime.getText()) <= st.simTime) evTime.setText(Time.fmt(st.suggestedEventTime()));
        } catch (RuntimeException ignored) { evTime.setText(Time.fmt(st.suggestedEventTime())); }
        int pending = st.pendingScenarioEvents();
        nextEventBtn.setText("Sự kiện kế tiếp của kịch bản (" + pending + ")");
        nextEventBtn.setEnabled(st.sim != null && pending > 0);
        setTitle("Bus Journey & Seat Planner — A18" + (st.scenario == null ? "" : " — " + st.scenario.name));
    }

    // ---------------------------------------------------------------- bảng
    @SuppressWarnings("serial")
    final class BookingTableModel extends AbstractTableModel {
        final String[] cols = {"Khách", "Đi", "Đến", "Sẵn", "Lên xe", "Đến nơi", "Chờ", "Đổi", "Hành trình / lý do"};
        @Override public int getRowCount() { return st.bookings().size(); }
        @Override public int getColumnCount() { return cols.length; }
        @Override public String getColumnName(int c) { return cols[c]; }
        @Override public Object getValueAt(int r, int c) {
            Booking b = st.bookings().get(r);
            Request q = b.request;
            Network net = st.net;
            switch (c) {
                case 0: return q.name;
                case 1: return net.stop(q.origin).name;
                case 2: return net.stop(q.dest).name;
                case 3: return Time.fmt(q.earliestDep);
                case 4: return b.isServed() ? Time.fmt(b.itinerary.firstBoardTime()) : "-";
                case 5: return b.isServed() ? Time.fmt(b.itinerary.arrivalTime()) : "-";
                case 6: return b.isServed() ? b.waitSeconds() / 60 + "'" : "-";
                case 7: return b.isServed() ? String.valueOf(b.itinerary.transfers()) : "-";
                default: return b.isServed() ? com.busplanner.app.Printer.describe(net, b.itinerary) : "KHÔNG PHỤC VỤ: " + b.reason;
            }
        }
    }

    @SuppressWarnings("serial")
    final class CompareTableModel extends AbstractTableModel {
        final String[] cols = {"Planner", "Phục vụ", "Không phục vụ", "Chờ TB (phút)", "Đi TB (phút)", "Tổng thời gian (phút)", "Tính toán (ms)", "Nút duyệt"};
        @Override public int getRowCount() { return st.comparison.size(); }
        @Override public int getColumnCount() { return cols.length; }
        @Override public String getColumnName(int c) { return cols[c]; }
        @Override public Object getValueAt(int r, int c) {
            PlanResult p = st.comparison.get(r);
            switch (c) {
                case 0: return p.plannerName;
                case 1: return p.served() + "/" + p.bookings.size();
                case 2: return p.unserved();
                case 3: return String.format("%.1f", p.avgWaitMinutes());
                case 4: return String.format("%.1f", p.avgTravelMinutes());
                case 5: return String.format("%.0f", p.totalTravelSeconds() / 60.0);
                case 6: return String.format("%.2f", p.computeMillis());
                default: return p.nodesExplored == 0 ? "-" : String.valueOf(p.nodesExplored);
            }
        }
    }

    /** Cột "Khách": ô vuông màu giống màu hành trình của khách đó trên bản đồ. */
    @SuppressWarnings("serial")
    static final class PaxRenderer extends DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean f, int r, int c) {
            JLabel l = (JLabel) super.getTableCellRendererComponent(t, v, sel, f, r, c);
            Color col = Palette.passenger(r);
            l.setIcon(new Icon() {
                @Override public void paintIcon(Component cc, Graphics g, int x, int y) { g.setColor(col); g.fillRect(x, y + 2, 10, 10); }
                @Override public int getIconWidth() { return 12; }
                @Override public int getIconHeight() { return 14; }
            });
            return l;
        }
    }

    @SuppressWarnings("serial")
    static final class StatusRenderer extends DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean f, int r, int c) {
            Component comp = super.getTableCellRendererComponent(t, v, sel, f, r, c);
            if (!sel) comp.setForeground(String.valueOf(v).startsWith("KHÔNG") ? Palette.BAD : Palette.TEXT);
            return comp;
        }
    }
}
