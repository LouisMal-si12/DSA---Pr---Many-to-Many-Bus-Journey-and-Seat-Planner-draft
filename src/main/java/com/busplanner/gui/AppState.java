package com.busplanner.gui;

import com.busplanner.check.Checker;
import com.busplanner.coord.*;
import com.busplanner.io.Scenario;
import com.busplanner.model.*;
import com.busplanner.seats.*;
import com.busplanner.sim.Event;
import com.busplanner.sim.ReplanReport;
import com.busplanner.sim.Simulator;

import java.util.*;
import java.util.function.Supplier;

/**
 * Trạng thái của ứng dụng (Model trong mô hình Model–View). GUI chỉ đọc từ đây và gọi các hàm ở đây;
 * mọi quyết định thuật toán đều nằm trong lõi (coord/routing/seats/sim), GUI không tự tính gì.
 * Mỗi khi trạng thái đổi, các listener (các panel) được gọi để vẽ lại.
 */
public class AppState {
    public static final String[] PLANNERS = {"FIFO baseline", "Hardest-first", "Branch&Bound"};
    public static final String[] LEDGERS = {"Mảng", "Cây phân đoạn"};

    private Supplier<Scenario> source;     // để "tải lại" kịch bản về trạng thái ban đầu
    public Scenario scenario;
    public Network net;
    public Planner planner;
    public ReservationManager rm;
    public Simulator sim;
    public PlanResult lastPlan;
    public final List<PlanResult> comparison = new ArrayList<>();
    public ReplanReport lastReplan;
    public int selectedRequestId = -1;
    /** Thời điểm mô phỏng hiện tại = giờ của sự kiện gần nhất đã áp dụng (hoặc -1 nếu chưa có). */
    public int simTime = -1;
    public List<String> lastCheckerErrors = new ArrayList<>();

    private final List<Runnable> listeners = new ArrayList<>();
    private final List<java.util.function.Consumer<String>> logListeners = new ArrayList<>();

    public void onChange(Runnable r) { listeners.add(r); }
    public void onLog(java.util.function.Consumer<String> c) { logListeners.add(c); }
    public void fire() { for (Runnable r : listeners) r.run(); }
    public void log(String s) { for (var c : logListeners) c.accept(s); }

    /** Nạp kịch bản mới (chưa lập kế hoạch). */
    public void load(Supplier<Scenario> src) {
        this.source = src;
        this.scenario = src.get();
        this.net = scenario.network;
        this.planner = null;
        this.rm = null;
        this.sim = null;
        this.lastPlan = null;
        this.lastReplan = null;
        this.comparison.clear();
        this.selectedRequestId = -1;
        this.simTime = -1;
        this.lastCheckerErrors = new ArrayList<>();
        log("Đã nạp kịch bản \"" + scenario.name + "\": " + net.stops.size() + " trạm, " + net.trips.size()
                + " chuyến, " + scenario.requests.size() + " yêu cầu, " + scenario.events.size() + " sự kiện có sẵn.");
        fire();
    }

    public void reload() { if (source != null) load(source); }

    private Planner makePlanner(String name) {
        switch (name) {
            case "Hardest-first": return new HardestFirstPlanner(net, 3);
            case "Branch&Bound": return new BranchAndBoundPlanner(net, 3, true);
            default: return new FifoPlanner(net);
        }
    }

    private SeatLedger makeLedger(String name) {
        return name.equals("Cây phân đoạn") ? new SegmentTreeSeatLedger() : new ArraySeatLedger();
    }

    /** Lập kế hoạch cho lô yêu cầu hiện tại bằng planner đã chọn. Kịch bản được tải lại để bắt đầu sạch. */
    public void run(String plannerName, String ledgerName) {
        if (source == null) return;
        if (sim != null) {                       // đã có sự kiện làm thay đổi mạng -> bắt đầu lại từ dữ liệu gốc
            Supplier<Scenario> s = source;
            int keepSel = selectedRequestId;
            load(s);
            selectedRequestId = keepSel;
        }
        planner = makePlanner(plannerName);
        rm = new ReservationManager(makeLedger(ledgerName));
        lastPlan = planner.plan(scenario.requests, rm);
        sim = new Simulator(net, rm, planner);
        sim.load(lastPlan);
        for (Event e : scenario.events) sim.schedule(e);
        lastCheckerErrors = Checker.check(net, sim.bookings());
        log(String.format("Chạy %s (sổ ghế: %s): phục vụ %d/%d, chờ TB %.1f', đi TB %.1f', %.2f ms, checker: %s",
                planner.name(), rm.ledger().name(), lastPlan.served(), lastPlan.bookings.size(),
                lastPlan.avgWaitMinutes(), lastPlan.avgTravelMinutes(), lastPlan.computeMillis(),
                lastCheckerErrors.isEmpty() ? "hợp lệ" : lastCheckerErrors.size() + " vi phạm"));
        fire();
    }

    /** Chạy cả 3 planner trên bản sao sạch của kịch bản để so sánh (không đụng vào trạng thái đang xem). */
    public void compare(String ledgerName) {
        if (source == null) return;
        comparison.clear();
        for (String p : PLANNERS) {
            Scenario fresh = source.get();
            Planner pl;
            switch (p) {
                case "Hardest-first": pl = new HardestFirstPlanner(fresh.network, 3); break;
                case "Branch&Bound": pl = new BranchAndBoundPlanner(fresh.network, 3, true); break;
                default: pl = new FifoPlanner(fresh.network);
            }
            PlanResult res = pl.plan(fresh.requests, new ReservationManager(makeLedger(ledgerName)));
            comparison.add(res);
            int err = Checker.check(fresh.network, res.bookings).size();
            log(String.format("  So sánh — %-14s phục vụ %d/%d | chờ TB %.1f' | đi TB %.1f' | %.2f ms | vi phạm %d",
                    p, res.served(), res.bookings.size(), res.avgWaitMinutes(), res.avgTravelMinutes(), res.computeMillis(), err));
        }
        fire();
    }

    public ReplanReport apply(Event e) {
        if (sim == null) { log("Hãy bấm \"Chạy\" để lập kế hoạch trước khi áp dụng sự kiện."); return null; }
        lastReplan = sim.apply(e);
        simTime = Math.max(simTime, e.time);
        lastCheckerErrors = Checker.check(net, sim.bookings());
        log("Sự kiện " + lastReplan.summary(e.describe(net)));
        if (!lastReplan.affected.isEmpty())
            log("    bị ảnh hưởng " + lastReplan.affected + " → giữ nguyên " + lastReplan.kept + ", đặt lại/mới "
                    + lastReplan.rebooked + ", không phục vụ " + lastReplan.nowUnserved
                    + " | checker: " + (lastCheckerErrors.isEmpty() ? "hợp lệ" : lastCheckerErrors.size() + " vi phạm"));
        fire();
        return lastReplan;
    }

    public ReplanReport nextScenarioEvent() {
        if (sim == null) { log("Hãy bấm \"Chạy\" trước."); return null; }
        if (!sim.hasPendingEvents()) { log("Kịch bản không còn sự kiện nào."); return null; }
        lastReplan = sim.step();
        simTime = Math.max(simTime, lastReplan.event.time);
        lastCheckerErrors = Checker.check(net, sim.bookings());
        log("Sự kiện " + lastReplan.summary(lastReplan.event.describe(net)));
        if (!lastReplan.affected.isEmpty())
            log("    bị ảnh hưởng " + lastReplan.affected + " → giữ nguyên " + lastReplan.kept + ", đặt lại/mới "
                    + lastReplan.rebooked + ", không phục vụ " + lastReplan.nowUnserved
                    + " | checker: " + (lastCheckerErrors.isEmpty() ? "hợp lệ" : lastCheckerErrors.size() + " vi phạm"));
        fire();
        return lastReplan;
    }

    public int pendingScenarioEvents() { return sim == null ? scenario == null ? 0 : scenario.events.size() : sim.pendingEvents(); }

    /** Danh sách booking hiện tại theo thứ tự yêu cầu; nếu chưa chạy thì là các yêu cầu chưa xếp (null itinerary). */
    public List<Booking> bookings() {
        List<Booking> out = new ArrayList<>();
        if (sim != null) out.addAll(sim.bookings());
        out.sort(Comparator.comparingInt(b -> b.request.id));
        return out;
    }

    public Booking selectedBooking() {
        if (sim == null) return null;
        return sim.booking(selectedRequestId);
    }

    public int servedCount() {
        int n = 0;
        for (Booking b : bookings()) if (b.isServed()) n++;
        return n;
    }

    /** Thời điểm hợp lý cho sự kiện mới: sau sự kiện gần nhất, hoặc giờ sớm nhất của các yêu cầu. */
    public int suggestedEventTime() {
        if (simTime >= 0) return simTime + 60;
        int t = Integer.MAX_VALUE;
        if (scenario != null) for (Request r : scenario.requests) t = Math.min(t, r.earliestDep);
        return t == Integer.MAX_VALUE ? Time.parse("07:00") : t;
    }
}
