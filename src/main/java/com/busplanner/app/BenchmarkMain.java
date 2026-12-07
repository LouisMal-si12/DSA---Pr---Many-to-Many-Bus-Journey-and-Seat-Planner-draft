package com.busplanner.app;

import com.busplanner.check.Checker;
import com.busplanner.coord.*;
import com.busplanner.gen.*;
import com.busplanner.io.Scenario;
import com.busplanner.model.*;
import com.busplanner.routing.CsaRouter;
import com.busplanner.seats.*;
import com.busplanner.sim.Event;
import com.busplanner.sim.ReplanReport;
import com.busplanner.sim.Simulator;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Đo đạc hiệu năng và chất lượng. Mọi con số in ra đều đo thật từ chương trình (không bịa).
 * Kết quả được in ra console và ghi vào bench/results.md (bảng Markdown để dán vào báo cáo).
 *
 * Chạy: xem README.md. Tham số "--quick" chạy ít seed hơn (để thử nhanh).
 */
public class BenchmarkMain {
    private static final StringBuilder md = new StringBuilder();
    private static boolean quick;

    public static void main(String[] args) throws Exception {
        Console.useUtf8();
        quick = Arrays.asList(args).contains("--quick");
        line("# Kết quả benchmark — BusSeatPlanner (A18)");
        line("");
        line("Máy chạy: Java " + System.getProperty("java.version") + ", " + System.getProperty("os.name") + " "
                + System.getProperty("os.arch") + ", " + Runtime.getRuntime().availableProcessors() + " nhân. "
                + (quick ? "Chế độ --quick." : "Chế độ đầy đủ."));
        line("Mọi thời gian là thời gian thật đo bằng System.nanoTime(), đã chạy khởi động (warm-up) trước khi đo.");
        line("");

        warmUp();
        benchGenerator();
        benchCsa();
        benchPlanners();
        benchLedgers();
        benchReplan();
        benchAStar();

        Path out = Path.of("bench");
        Files.createDirectories(out);
        Files.writeString(out.resolve("results.md"), md.toString(), StandardCharsets.UTF_8);
        System.out.println();
        System.out.println("Đã ghi bench/results.md");
    }

    private static void line(String s) {
        System.out.println(s);
        md.append(s).append('\n');
    }

    private static Network city(long seed, int stops, int capacity) {
        GenParams p = new GenParams();
        p.seed = seed;
        p.targetStops = stops;
        p.capacity = capacity;
        return new CityGenerator(p).generate();
    }

    private static double pct(List<Double> xs, double q) {
        List<Double> s = new ArrayList<>(xs);
        Collections.sort(s);
        if (s.isEmpty()) return 0;
        int idx = Math.max(0, (int) Math.ceil(q * s.size()) - 1);   // phân vị kiểu "nearest-rank"
        return s.get(Math.min(s.size() - 1, idx));
    }

    private static double mean(List<Double> xs) {
        double s = 0;
        for (double x : xs) s += x;
        return xs.isEmpty() ? 0 : s / xs.size();
    }

    private static void warmUp() {
        Network net = city(999, 50, 2);
        CsaRouter r = new CsaRouter(net);
        Random rng = new Random(1);
        for (int i = 0; i < 3000; i++) r.route(rng.nextInt(net.stops.size()), rng.nextInt(net.stops.size()),
                Time.parse("07:00") + rng.nextInt(3600), null, null);
        Scenario sc = new Scenario("w", net);
        sc.requests.addAll(new RequestGenerator(net, 1).generate(10));
        for (int i = 0; i < 20; i++) new BranchAndBoundPlanner(net, 3, true).plan(sc.requests, new ReservationManager(new ArraySeatLedger()));
    }

    // ------------------------------------------------------------------------------------------
    private static void benchGenerator() {
        line("## 1. Sinh thành phố (WFC + trạm + tuyến + lịch + A* đi bộ)");
        line("");
        line("| Trạm mục tiêu | Lưới | Trạm thực tế | Tuyến | Chuyến | Connection | Đường đi bộ | Thời gian sinh (ms) |");
        line("|---|---|---|---|---|---|---|---|");
        int seeds = quick ? 2 : 5;
        for (int target : new int[]{50, 100, 200}) {
            List<Double> ms = new ArrayList<>();
            double stops = 0, lines = 0, trips = 0, conns = 0, foot = 0;
            int grid = 0;
            for (long seed = 1; seed <= seeds; seed++) {
                GenParams p = new GenParams();
                p.seed = seed;
                p.targetStops = target;
                grid = p.gridSize();
                long t0 = System.nanoTime();
                Network n = new CityGenerator(p).generate();
                ms.add((System.nanoTime() - t0) / 1e6);
                stops += n.stops.size(); lines += n.linePaths.size(); trips += n.trips.size();
                conns += n.connections().size();
                for (List<Footpath> f : n.footpathsFrom) foot += f.size();
            }
            line(String.format("| %d | %dx%d | %.0f | %.1f | %.0f | %.0f | %.0f | %.0f |", target, grid, grid,
                    stops / seeds, lines / seeds, trips / seeds, conns / seeds, foot / seeds, mean(ms)));
        }
        line("");
        line("Trung bình trên " + seeds + " seed mỗi cỡ. Lịch chạy 06:30–09:30, hai chiều mỗi tuyến.");
        line("");
    }

    // ------------------------------------------------------------------------------------------
    private static void benchCsa() {
        line("## 2. Độ trễ truy vấn hành trình (CSA)");
        line("");
        line("| Trạm | Connection | Truy vấn | TB (µs) | p50 (µs) | p95 (µs) | Connection quét TB | % đã quét |");
        line("|---|---|---|---|---|---|---|---|");
        int q = quick ? 300 : 2000;
        for (int target : new int[]{50, 100, 200}) {
            Network net = city(1, target, 40);
            CsaRouter r = new CsaRouter(net);
            Random rng = new Random(target);
            List<Double> us = new ArrayList<>();
            double scanned = 0;
            int found = 0;
            for (int i = 0; i < q; i++) {
                int o = rng.nextInt(net.stops.size()), d = rng.nextInt(net.stops.size());
                if (o == d) { i--; continue; }
                int start = Time.parse("07:00") + rng.nextInt(3600);
                long t0 = System.nanoTime();
                Itinerary it = r.route(o, d, start, null, null);
                us.add((System.nanoTime() - t0) / 1e3);
                scanned += r.lastScanned;
                if (it != null) found++;
            }
            int c = net.connections().size();
            line(String.format("| %d | %d | %d (%d có đường) | %.1f | %.1f | %.1f | %.0f | %.1f%% |", net.stops.size(), c, q, found,
                    mean(us), pct(us, 0.5), pct(us, 0.95), scanned / q, 100.0 * scanned / q / c));
        }
        line("");
        line("Nhờ dừng sớm (`c.dep >= bestArr`) và bỏ qua connection trước giờ xuất phát, CSA chỉ xét một phần nhỏ danh sách.");
        line("");
    }

    // ------------------------------------------------------------------------------------------
    private static void benchPlanners() {
        line("## 3. So sánh điều phối: FIFO (baseline) vs Hardest-first vs Branch&Bound");
        line("");
        line("Mỗi dòng: trung bình trên nhiều thành phố ngẫu nhiên (seed khác nhau). Yêu cầu sinh theo \"hành lang nóng\""
                + " để có tranh chấp ghế. Mọi kết quả đều được Checker độc lập xác nhận hợp lệ (cột Lỗi = tổng vi phạm).");
        line("");
        line("Khung \"cao điểm\": yêu cầu 07:00–08:00, xe 6 phút/chuyến. Khung \"cuối ngày\": yêu cầu 09:00–09:25,"
                + " dịch vụ kết thúc 09:30 nên chỉ còn 1–3 chuyến — ghế thật sự khan hiếm.");
        line("");
        line("| Khung | Trạm | Yêu cầu | Ghế/chuyến | Planner | Phục vụ TB | Chờ TB (phút) | Đi TB (phút) | Tính toán TB (ms) | Lỗi |");
        line("|---|---|---|---|---|---|---|---|---|---|");
        int seeds = quick ? 4 : 15;
        // {trạm, yêu cầu, ghế, cuối ngày? (1/0)}
        int[][] configs = {{50, 10, 1, 0}, {100, 30, 2, 0}, {200, 60, 3, 0},
                {50, 10, 1, 1}, {50, 10, 2, 1}, {100, 30, 2, 1}, {200, 60, 3, 1}};
        for (int[] cfg : configs) {
            int stops = cfg[0], nReq = cfg[1], cap = cfg[2];
            boolean late = cfg[3] == 1;
            String[] names = {"FIFO baseline", "Hardest-first", "Branch&Bound"};
            double[] served = new double[3], wait = new double[3], travel = new double[3], ms = new double[3];
            int[] errors = new int[3];
            for (long seed = 1; seed <= seeds; seed++) {
                Network net = city(seed * 31, stops, cap);
                RequestGenerator rg = new RequestGenerator(net, seed);
                if (late) { rg.windowStart = Time.parse("09:00"); rg.windowEnd = Time.parse("09:25"); rg.hotShare = 0.8; }
                List<Request> reqs = rg.generate(nReq);
                Planner[] ps = {new FifoPlanner(net), new HardestFirstPlanner(net, 3), new BranchAndBoundPlanner(net, 3, true)};
                for (int i = 0; i < 3; i++) {
                    if (ps[i] instanceof BranchAndBoundPlanner) ((BranchAndBoundPlanner) ps[i]).nodeLimit = 400_000;
                    PlanResult res = ps[i].plan(reqs, new ReservationManager(new SegmentTreeSeatLedger()));
                    served[i] += res.served();
                    wait[i] += res.avgWaitMinutes();
                    travel[i] += res.avgTravelMinutes();
                    ms[i] += res.computeMillis();
                    errors[i] += Checker.check(net, res.bookings).size();
                }
            }
            for (int i = 0; i < 3; i++)
                line(String.format("| %s | %d | %d | %d | %s | %.2f / %d | %.1f | %.1f | %.2f | %d |", late ? "cuối ngày" : "cao điểm",
                        stops, nReq, cap, names[i], served[i] / seeds, nReq, wait[i] / seeds, travel[i] / seeds, ms[i] / seeds, errors[i]));
        }
        line("");
    }

    // ------------------------------------------------------------------------------------------
    private static void benchLedgers() {
        line("## 4. Sổ ghế: mảng O(L) vs cây phân đoạn O(log L)");
        line("");
        line("Mỗi phép thử: chọn ngẫu nhiên một chặng [lên, xuống) trên một chuyến dài L trạm, kiểm tra `canRide` rồi giữ/trả ghế.");
        line("");
        line("| Số trạm mỗi chuyến L | Thao tác | Mảng (ns/thao tác) | Cây phân đoạn (ns/thao tác) | Nhanh hơn |");
        line("|---|---|---|---|---|");
        int ops = quick ? 200_000 : 1_000_000;
        for (int L : new int[]{8, 20, 50, 200, 1000, 5000}) {
            double[] ns = new double[2];
            for (int k = 0; k < 2; k++) {
                SeatLedger led = k == 0 ? new ArraySeatLedger() : new SegmentTreeSeatLedger();
                int[] s = new int[L], a = new int[L], d = new int[L];
                for (int i = 0; i < L; i++) { s[i] = i; a[i] = d[i] = i * 60; }
                Trip t = new Trip(0, "B", "B", 1_000_000, s, a, d);
                Random rng = new Random(L);
                // warm-up
                for (int i = 0; i < ops / 4; i++) {
                    int b = rng.nextInt(L - 1), e = b + 1 + rng.nextInt(L - 1 - b);
                    if (led.canRide(t, b, e)) led.add(t, b, e - 1, (i & 1) == 0 ? 1 : -1);
                }
                long t0 = System.nanoTime();
                long sink = 0;
                for (int i = 0; i < ops; i++) {
                    int b = rng.nextInt(L - 1), e = b + 1 + rng.nextInt(L - 1 - b);
                    if (led.canRide(t, b, e)) { led.add(t, b, e - 1, (i & 1) == 0 ? 1 : -1); sink++; }
                }
                ns[k] = (System.nanoTime() - t0) / (double) ops;
                if (sink < 0) System.out.println(sink);
            }
            line(String.format("| %d | %d | %.0f | %.0f | %s |", L, ops, ns[0], ns[1], ns[0] <= ns[1] ? "Mảng" : "Cây phân đoạn"));
        }
        line("");
        line("Chuyến xe buýt thật thường có 10–40 trạm, nên trong bài này mảng đơn giản thường đủ nhanh; cây phân đoạn chỉ"
                + " thắng rõ khi chuyến rất dài. Đây là lý do hệ thống để hai cài đặt dùng chung interface `SeatLedger`.");
        line("");
    }

    // ------------------------------------------------------------------------------------------
    private static void benchReplan() {
        line("## 5. Replan cục bộ khi có sự kiện vs lập lại toàn bộ");
        line("");
        line("| Trạm | Booking | Sự kiện | Replan cục bộ TB (ms) | p95 (ms) | Lập lại toàn bộ TB (ms) | Booking bị ảnh hưởng TB | Vi phạm sau sự kiện |");
        line("|---|---|---|---|---|---|---|---|");
        int seeds = quick ? 3 : 8;
        for (int[] cfg : new int[][]{{50, 10}, {100, 30}, {200, 60}}) {
            List<Double> local = new ArrayList<>(), full = new ArrayList<>();
            double affected = 0;
            int events = 0, violations = 0;
            for (long seed = 1; seed <= seeds; seed++) {
                Network net = city(seed * 7, cfg[0], 3);
                List<Request> reqs = new RequestGenerator(net, seed).generate(cfg[1]);
                Planner pl = new HardestFirstPlanner(net, 3);
                ReservationManager rm = new ReservationManager(new SegmentTreeSeatLedger());
                Simulator sim = new Simulator(net, rm, pl);
                sim.load(pl.plan(reqs, rm));
                Random rng = new Random(seed);
                int now = Time.parse("07:00");
                for (int k = 0; k < 15; k++) {
                    now += 60 * (1 + rng.nextInt(4));
                    // Sự kiện nhắm vào chuyến/trạm đang có người đi để đo trường hợp có ảnh hưởng thật
                    List<Booking> served = new ArrayList<>();
                    for (Booking b : sim.bookings()) if (b.isServed()) served.add(b);
                    Event e;
                    if (!served.isEmpty() && rng.nextBoolean()) {
                        Leg l = served.get(rng.nextInt(served.size())).itinerary.rides().get(0);
                        e = Event.delay(now, l.trip.id, l.boardIdx, 60 * (3 + rng.nextInt(8)));
                    } else if (!served.isEmpty()) {
                        Booking b = served.get(rng.nextInt(served.size()));
                        e = Event.closeStop(now, b.itinerary.legs.get(b.itinerary.legs.size() - 1).toStop());
                    } else {
                        e = Event.reopenStop(now, 0);
                    }
                    ReplanReport rep = sim.apply(e);
                    local.add(rep.millis());
                    affected += rep.affected.size();
                    events++;
                    violations += Checker.check(net, sim.bookings()).size();
                    // So sánh: lập lại toàn bộ từ đầu (chỉ đo thời gian, không thay kết quả)
                    long t0 = System.nanoTime();
                    pl.plan(reqs, new ReservationManager(new SegmentTreeSeatLedger()));
                    full.add((System.nanoTime() - t0) / 1e6);
                }
            }
            line(String.format("| %d | %d | %d | %.3f | %.3f | %.3f | %.2f | %d |", cfg[0], cfg[1], events,
                    mean(local), pct(local, 0.95), mean(full), affected / events, violations));
        }
        line("");
        line("Replan cục bộ chỉ đụng tới booking có trong chỉ mục ngược (trip→booking, stop→booking),"
                + " các booking khác giữ nguyên ghế và hành trình.");
        line("");
    }

    // ------------------------------------------------------------------------------------------
    private static void benchAStar() {
        line("## 6. A* vs Dijkstra cho đường đi bộ trên bản đồ");
        line("");
        line("| Lưới | Truy vấn | Nút mở rộng TB (A*) | Nút mở rộng TB (Dijkstra) | Tiết kiệm | Chi phí khác nhau |");
        line("|---|---|---|---|---|---|");
        for (int target : new int[]{50, 200}) {
            Network net = city(3, target, 40);
            AStarWalker w = new AStarWalker(net.map);
            Random rng = new Random(target);
            int n = net.map.width * net.map.height, q = quick ? 100 : 400, diff = 0;
            double ea = 0, ed = 0;
            for (int i = 0; i < q; i++) {
                int a = rng.nextInt(n), b = rng.nextInt(n);
                double ca = w.cost(a, b, true);
                ea += w.lastExpanded;
                double cd = w.cost(a, b, false);
                ed += w.lastExpanded;
                if (Math.abs(ca - cd) > 1e-9) diff++;
            }
            line(String.format("| %dx%d | %d | %.0f | %.0f | %.0f%% | %d |", net.map.width, net.map.height, q, ea / q, ed / q,
                    100 * (1 - ea / ed), diff));
        }
        line("");
    }
}
