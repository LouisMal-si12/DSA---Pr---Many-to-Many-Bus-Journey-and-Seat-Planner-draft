package com.busplanner;

import com.busplanner.app.Console;
import com.busplanner.check.Checker;
import com.busplanner.coord.*;
import com.busplanner.ds.*;
import com.busplanner.gen.*;
import com.busplanner.io.Scenario;
import com.busplanner.io.ScenarioIO;
import com.busplanner.model.*;
import com.busplanner.routing.AlternativeFinder;
import com.busplanner.routing.CsaRouter;
import com.busplanner.seats.*;
import com.busplanner.sim.Event;
import com.busplanner.sim.Simulator;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Bộ test tự viết (không cần JUnit để chạy được cả khi không có mạng).
 * Chạy: xem README.md (scripts/test.sh hoặc nút Run trong VS Code trên hàm main này).
 * Mỗi test là một hàm; thất bại thì in lý do, cuối cùng in tổng kết và trả exit code != 0 nếu có lỗi.
 */
public class AllTests {
    private static int passed, failed;
    private static final List<String> failures = new ArrayList<>();
    private static Path scenarioDir = Path.of("scenarios");

    interface TestBody { void run() throws Exception; }

    public static void main(String[] args) {
        Console.useUtf8();
        if (args.length > 0) scenarioDir = Path.of(args[0]);
        long t0 = System.nanoTime();

        // --- Cấu trúc dữ liệu tự cài
        test("LinkedQueue khớp ArrayDeque (10k thao tác ngẫu nhiên)", AllTests::queueMatchesArrayDeque);
        test("ArrayStack khớp ArrayDeque (10k thao tác ngẫu nhiên)", AllTests::stackMatchesArrayDeque);
        test("MinHeap khớp PriorityQueue (20k thao tác ngẫu nhiên)", AllTests::heapMatchesPriorityQueue);
        test("UnionFind khớp cách gán nhãn ngây thơ", AllTests::unionFindMatchesNaive);
        test("SegmentTree khớp mảng thường (range add / range max)", AllTests::segmentTreeMatchesArray);

        // --- Sổ ghế
        test("ArraySeatLedger và SegmentTreeSeatLedger luôn cho cùng kết quả", AllTests::ledgersAgree);
        test("ReservationManager rollback khi chặng sau hết ghế", AllTests::reservationRollback);

        // --- Định tuyến
        test("CSA: kịch bản đề A18 đúng giờ mong đợi", AllTests::csaSpecScenario);
        test("CSA: chuyển tuyến cần đủ thời gian chuyển tối thiểu", AllTests::csaRespectsMinTransfer);
        test("CSA: đi bộ chuyển tuyến + trạm đóng + loại chuyến", AllTests::csaWalkClosedExcluded);
        test("CSA khớp bộ định tuyến tham chiếu trên 300 truy vấn ngẫu nhiên", AllTests::csaMatchesReference);
        test("CSA seat-aware không bao giờ đi qua đoạn hết ghế", AllTests::csaSeatAwareRespectsLedger);
        test("AlternativeFinder trả về hành trình khác nhau, hợp lệ", AllTests::alternativesDistinct);
        test("A* cho cùng chi phí với Dijkstra và mở ít nút hơn hoặc bằng", AllTests::astarMatchesDijkstra);

        // --- Sinh dữ liệu
        test("WFC: mọi ô khớp mép, không lối ra biên, không đường cụt", AllTests::wfcConstraintsHold);
        test("WFC: quay lui (backtracking) xảy ra và vẫn cho bản đồ hợp lệ", AllTests::wfcBacktrackingWorks);
        test("Generator: đủ trạm/tuyến, liên thông, lịch hợp lệ, tất định theo seed", AllTests::generatorProperties);
        test("ScenarioIO: ghi rồi đọc lại cho cùng mạng lưới", AllTests::scenarioRoundTrip);
        test("ScenarioIO: file viết sai báo lỗi kèm số dòng", AllTests::scenarioErrorsHaveLineNumbers);

        // --- Điều phối
        test("Kịch bản tranh chấp: FIFO 1/2, Hardest-first 2/2, B&B 2/2", AllTests::conflictScenario);
        test("Mọi planner luôn cho kết quả hợp lệ theo Checker (40 instance)", AllTests::plannersAlwaysValid);
        test("B&B không tệ hơn Hardest-first và bằng Brute force trên instance nhỏ", AllTests::branchAndBoundOptimal);
        test("Checker bắt được lỗi cố tình cài vào", AllTests::checkerCatchesErrors);

        // --- Sự kiện động
        test("Kịch bản demo_transfer: kết quả từng sự kiện đúng như thiết kế", AllTests::transferScenarioEvents);
        test("Sự kiện trễ không được sửa quá khứ (xe đã rời trạm)", AllTests::delayCannotRewritePast);
        test("Mô phỏng ngẫu nhiên: sau mỗi sự kiện vẫn hợp lệ và sổ ghế khớp booking", AllTests::randomSimulationInvariants);

        System.out.printf("%n==== KẾT QUẢ: %d đạt, %d lỗi (%.1f giây) ====%n", passed, failed, (System.nanoTime() - t0) / 1e9);
        for (String f : failures) System.out.println("  LỖI: " + f);
        if (failed > 0) System.exit(1);
    }

    private static void test(String name, TestBody body) {
        long t0 = System.nanoTime();
        try {
            body.run();
            passed++;
            System.out.printf("  [OK]   %-75s %6.0f ms%n", name, (System.nanoTime() - t0) / 1e6);
        } catch (Throwable e) {
            failed++;
            failures.add(name + " -> " + e);
            System.out.printf("  [FAIL] %s%n         %s%n", name, e);
            StackTraceElement[] st = e.getStackTrace();
            for (int i = 0; i < Math.min(4, st.length); i++) System.out.println("           at " + st[i]);
        }
    }

    static void check(boolean cond, String msg) { if (!cond) throw new AssertionError(msg); }
    static void eq(Object expected, Object actual, String msg) {
        if (!Objects.equals(expected, actual)) throw new AssertionError(msg + ": mong đợi " + expected + " nhưng được " + actual);
    }

    // =====================================================================================
    // Cấu trúc dữ liệu
    // =====================================================================================

    static void queueMatchesArrayDeque() {
        Random rng = new Random(1);
        LinkedQueue<Integer> q = new LinkedQueue<>();
        ArrayDeque<Integer> ref = new ArrayDeque<>();
        for (int i = 0; i < 10_000; i++) {
            if (ref.isEmpty() || rng.nextInt(3) > 0) { q.enqueue(i); ref.addLast(i); }
            else { eq(ref.peekFirst(), q.peek(), "peek"); eq(ref.pollFirst(), q.dequeue(), "dequeue"); }
            eq(ref.size(), q.size(), "size");
        }
        try { new LinkedQueue<Integer>().dequeue(); throw new AssertionError("phải ném lỗi khi rỗng"); }
        catch (NoSuchElementException expected) { /* đúng */ }
    }

    static void stackMatchesArrayDeque() {
        Random rng = new Random(2);
        ArrayStack<Integer> s = new ArrayStack<>();
        ArrayDeque<Integer> ref = new ArrayDeque<>();
        for (int i = 0; i < 10_000; i++) {
            if (ref.isEmpty() || rng.nextInt(3) > 0) { s.push(i); ref.push(i); }
            else { eq(ref.peek(), s.peek(), "peek"); eq(ref.pop(), s.pop(), "pop"); }
            eq(ref.size(), s.size(), "size");
        }
    }

    static void heapMatchesPriorityQueue() {
        Random rng = new Random(3);
        MinHeap<Integer> h = new MinHeap<>(Integer::compare);
        PriorityQueue<Integer> ref = new PriorityQueue<>();
        for (int i = 0; i < 20_000; i++) {
            if (ref.isEmpty() || rng.nextInt(5) < 3) { int v = rng.nextInt(1000); h.add(v); ref.add(v); }
            else eq(ref.poll(), h.poll(), "poll");
            eq(ref.size(), h.size(), "size");
        }
        while (!ref.isEmpty()) eq(ref.poll(), h.poll(), "poll cuối");
    }

    static void unionFindMatchesNaive() {
        Random rng = new Random(4);
        int n = 300;
        UnionFind uf = new UnionFind(n);
        int[] label = new int[n];
        for (int i = 0; i < n; i++) label[i] = i;
        for (int k = 0; k < 400; k++) {
            int a = rng.nextInt(n), b = rng.nextInt(n);
            boolean merged = uf.union(a, b);
            eq(label[a] != label[b], merged, "union trả về");
            int la = label[a], lb = label[b];
            for (int i = 0; i < n; i++) if (label[i] == lb) label[i] = la;
            for (int t = 0; t < 20; t++) {
                int x = rng.nextInt(n), y = rng.nextInt(n);
                eq(label[x] == label[y], uf.find(x) == uf.find(y), "cùng tập?");
            }
        }
        for (int i = 0; i < n; i++) {
            int cnt = 0;
            for (int j = 0; j < n; j++) if (label[j] == label[i]) cnt++;
            eq(cnt, uf.componentSize(i), "kích thước tập");
        }
    }

    static void segmentTreeMatchesArray() {
        Random rng = new Random(5);
        for (int n : new int[]{1, 2, 7, 64, 100}) {
            SegmentTree st = new SegmentTree(n);
            int[] a = new int[n];
            for (int k = 0; k < 2000; k++) {
                int l = rng.nextInt(n), r = l + rng.nextInt(n - l);
                if (rng.nextBoolean()) {
                    int v = rng.nextInt(5) - 2;
                    st.rangeAdd(l, r, v);
                    for (int i = l; i <= r; i++) a[i] += v;
                } else {
                    int m = Integer.MIN_VALUE;
                    for (int i = l; i <= r; i++) m = Math.max(m, a[i]);
                    eq(m, st.rangeMax(l, r), "rangeMax n=" + n);
                }
            }
        }
    }

    // =====================================================================================
    // Sổ ghế
    // =====================================================================================

    static Trip dummyTrip(int id, int stops, int cap) {
        int[] s = new int[stops], arr = new int[stops], dep = new int[stops];
        for (int i = 0; i < stops; i++) { s[i] = i; arr[i] = dep[i] = 1000 + i * 60; }
        return new Trip(id, "D" + id, "L", cap, s, arr, dep);
    }

    static void ledgersAgree() {
        Random rng = new Random(6);
        Trip[] trips = {dummyTrip(0, 5, 3), dummyTrip(1, 40, 2), dummyTrip(2, 2, 1)};
        SeatLedger a = new ArraySeatLedger(), b = new SegmentTreeSeatLedger();
        for (int k = 0; k < 5000; k++) {
            Trip t = trips[rng.nextInt(trips.length)];
            int l = rng.nextInt(t.segmentCount()), r = l + rng.nextInt(t.segmentCount() - l);
            if (rng.nextBoolean()) { int d = rng.nextBoolean() ? 1 : -1; a.add(t, l, r, d); b.add(t, l, r, d); }
            eq(a.maxOccupied(t, l, r), b.maxOccupied(t, l, r), "maxOccupied");
            eq(a.occupied(t, l), b.occupied(t, l), "occupied");
            eq(a.canRide(t, l, r + 1), b.canRide(t, l, r + 1), "canRide");
        }
    }

    static void reservationRollback() {
        Trip t1 = dummyTrip(0, 4, 2), t2 = dummyTrip(1, 4, 1);
        ReservationManager rm = new ReservationManager(new ArraySeatLedger());
        Itinerary blocker = new Itinerary(List.of(Leg.ride(t2, 1, 3)));
        check(rm.reserve(blocker), "giữ ghế chặn trên T2");
        Itinerary two = new Itinerary(List.of(Leg.ride(t1, 0, 2), Leg.ride(t2, 2, 3)));
        check(!rm.reserve(two), "phải thất bại vì T2 đoạn 2 đã đầy");
        for (int s = 0; s < t1.segmentCount(); s++) eq(0, rm.ledger().occupied(t1, s), "T1 phải được trả ghế (rollback) đoạn " + s);
        eq(1, rm.ledger().occupied(t2, 2), "ghế chặn trên T2 giữ nguyên");
        rm.release(blocker);
        check(rm.reserve(two), "sau khi trả ghế chặn thì đặt được");
    }

    // =====================================================================================
    // Định tuyến
    // =====================================================================================

    static Scenario load(String file) throws Exception { return ScenarioIO.load(scenarioDir.resolve(file)); }

    static void csaSpecScenario() throws Exception {
        Scenario sc = load("demo_spec.txt");
        Network net = sc.network;
        CsaRouter router = new CsaRouter(net);
        Request r1 = sc.requests.get(0), r2 = sc.requests.get(1);
        Itinerary i1 = router.route(r1, null, null);
        eq("T1", i1.rides().get(0).trip.name, "R1 đi T1");
        eq(Time.parse("08:25"), i1.arrivalTime(), "R1 tới D lúc 08:25");
        Itinerary i2 = router.route(r2, null, null);
        eq(Time.parse("08:27"), i2.arrivalTime(), "R2 khi xe trống đi T1 tới E 08:27");
        // Sau khi R1 giữ ghế T1, R2 phải sang T2 (08:32)
        ReservationManager rm = new ReservationManager(new ArraySeatLedger());
        check(rm.reserve(i1), "giữ ghế R1");
        Itinerary i2b = router.route(r2, rm.ledger(), null);
        eq("T2", i2b.rides().get(0).trip.name, "R2 sang T2");
        eq(Time.parse("08:32"), i2b.arrivalTime(), "R2 tới E 08:32");
    }

    /** Mạng 3 trạm: X1 A->H tới 08:10; Y1 H->B rời 08:11 (quá sát), Y2 H->B rời 08:12 (vừa đủ 2 phút). */
    static Network transferNet() {
        Network net = new Network();
        net.minTransfer = 120;
        net.addStop("A", 0, 0); net.addStop("H", 1, 0); net.addStop("B", 2, 0);
        net.addTrip("X1", "X", 5, new int[]{0, 1}, new int[]{t("08:00"), t("08:10")}, new int[]{t("08:00"), t("08:10")});
        net.addTrip("Y1", "Y", 5, new int[]{1, 2}, new int[]{t("08:11"), t("08:20")}, new int[]{t("08:11"), t("08:20")});
        net.addTrip("Y2", "Y", 5, new int[]{1, 2}, new int[]{t("08:12"), t("08:21")}, new int[]{t("08:12"), t("08:21")});
        net.rebuildConnections();
        return net;
    }

    static int t(String s) { return Time.parse(s); }

    static void csaRespectsMinTransfer() {
        Network net = transferNet();
        Itinerary it = new CsaRouter(net).route(0, 2, t("07:59"), null, null);
        eq("Y2", it.rides().get(1).trip.name, "phải bỏ Y1 (chỉ còn 1 phút) và đi Y2");
        eq(t("08:21"), it.arrivalTime(), "giờ đến");
        Booking b = Booking.served(new Request(0, "R", 0, 2, t("07:59")), it);
        eq(0, Checker.check(net, List.of(b)).size(), "checker đồng ý");
        // Hành trình cố tình dùng Y1 phải bị checker bắt lỗi
        Itinerary bad = new Itinerary(List.of(Leg.ride(net.trips.get(0), 0, 1), Leg.ride(net.trips.get(1), 0, 1)));
        check(!Checker.check(net, List.of(Booking.served(new Request(0, "R", 0, 2, t("07:59")), bad))).isEmpty(),
                "checker phải bắt lỗi chuyển tuyến 1 phút");
    }

    static void csaWalkClosedExcluded() {
        Network net = new Network();
        net.minTransfer = 60;
        net.addStop("A", 0, 0); net.addStop("H", 1, 0); net.addStop("W", 1, 1); net.addStop("B", 2, 1);
        net.addTrip("X", "X", 5, new int[]{0, 1}, new int[]{t("08:00"), t("08:10")}, new int[]{t("08:00"), t("08:10")});
        net.addTrip("Z", "Z", 5, new int[]{2, 3}, new int[]{t("08:14"), t("08:20")}, new int[]{t("08:14"), t("08:20")});
        net.addTrip("Z2", "Z", 5, new int[]{2, 3}, new int[]{t("08:30"), t("08:36")}, new int[]{t("08:30"), t("08:36")});
        net.addFootpath(1, 2, 120);  // H -> W 2 phút
        net.rebuildConnections();
        CsaRouter router = new CsaRouter(net);
        // 08:10 + 60s chuyển + 120s đi bộ = 08:13 <= 08:14 => kịp Z
        Itinerary it = router.route(0, 3, t("07:50"), null, null);
        eq(3, it.legs.size(), "ride + walk + ride");
        check(!it.legs.get(1).isRide(), "chặng giữa là đi bộ");
        eq(t("08:20"), it.arrivalTime(), "kịp Z lúc 08:14");
        // Loại chuyến Z => phải đi Z2
        Itinerary it2 = router.route(0, 3, t("07:50"), null, Set.of(net.tripByName("Z").id));
        eq(t("08:36"), it2.arrivalTime(), "loại Z thì đi Z2");
        // Đóng W từ 08:00 => không đi bộ được => không có đường
        net.stopByName("W").closedFrom = t("08:00");
        check(router.route(0, 3, t("07:50"), null, null) == null, "W đóng thì không còn đường");
        // Đóng W từ 08:25 (sau khi đã lên Z) => hành trình 08:20 vẫn hợp lệ
        net.stopByName("W").closedFrom = t("08:25");
        eq(t("08:20"), router.route(0, 3, t("07:50"), null, null).arrivalTime(), "đóng sau đó không ảnh hưởng");
    }

    static Network smallCity(long seed, int stops) {
        GenParams p = new GenParams();
        p.seed = seed;
        p.targetStops = stops;
        return new CityGenerator(p).generate();
    }

    static void csaMatchesReference() {
        Random rng = new Random(7);
        int queries = 0;
        for (long seed = 1; seed <= 3; seed++) {
            Network net = smallCity(seed, 50);
            CsaRouter router = new CsaRouter(net);
            for (int q = 0; q < 100; q++) {
                int o = rng.nextInt(net.stops.size()), d = rng.nextInt(net.stops.size());
                if (o == d) continue;
                int start = t("06:30") + rng.nextInt(3 * 3600);
                Itinerary it = router.route(o, d, start, null, null);
                int ref = ReferenceRouter.earliestArrival(net, o, d, start, rng);
                int got = it == null ? Integer.MAX_VALUE : it.arrivalTime();
                eq(ref, got, "seed " + seed + " " + o + "->" + d + " lúc " + Time.fmt(start));
                if (it != null) {
                    Booking b = Booking.served(new Request(0, "Q", o, d, start), it);
                    eq(List.of(), Checker.check(net, List.of(b)), "hành trình CSA phải qua được checker");
                }
                queries++;
            }
        }
        check(queries > 250, "đủ số truy vấn");
    }

    static void csaSeatAwareRespectsLedger() {
        Network net = smallCity(11, 50);
        Random rng = new Random(8);
        ReservationManager rm = new ReservationManager(new SegmentTreeSeatLedger());
        CsaRouter router = new CsaRouter(net);
        // Lấp đầy ngẫu nhiên nhiều đoạn
        for (Trip tr : net.trips)
            for (int s = 0; s < tr.segmentCount(); s++)
                if (rng.nextInt(3) == 0) rm.ledger().add(tr, s, s, tr.capacity);
        for (int q = 0; q < 150; q++) {
            int o = rng.nextInt(net.stops.size()), d = rng.nextInt(net.stops.size());
            if (o == d) continue;
            Itinerary it = router.route(o, d, t("06:40") + rng.nextInt(7200), rm.ledger(), null);
            if (it == null) continue;
            for (Leg l : it.rides()) check(rm.ledger().canRide(l.trip, l.boardIdx, l.alightIdx), "đi qua đoạn hết ghế: " + l);
        }
    }

    static void alternativesDistinct() {
        Network net = smallCity(12, 50);
        Random rng = new Random(9);
        AlternativeFinder af = new AlternativeFinder(new CsaRouter(net));
        int multi = 0;
        for (int q = 0; q < 60; q++) {
            int o = rng.nextInt(net.stops.size()), d = rng.nextInt(net.stops.size());
            if (o == d) continue;
            Request r = new Request(0, "Q", o, d, t("07:00") + rng.nextInt(3600));
            List<Itinerary> alts = af.find(r, 3, null);
            Set<String> sig = new HashSet<>();
            for (Itinerary it : alts) {
                check(sig.add(it.signature()), "trùng hành trình");
                eq(List.of(), Checker.check(net, List.of(Booking.served(r, it))), "phương án phải hợp lệ");
            }
            for (int i = 1; i < alts.size(); i++) check(alts.get(i - 1).arrivalTime() <= alts.get(i).arrivalTime(), "sắp theo giờ đến");
            if (alts.size() > 1) multi++;
        }
        check(multi > 10, "phần lớn truy vấn phải có >1 phương án (có " + multi + ")");
    }

    static void astarMatchesDijkstra() {
        Network net = smallCity(13, 50);
        AStarWalker w = new AStarWalker(net.map);
        Random rng = new Random(10);
        int n = net.map.width * net.map.height;
        long expA = 0, expD = 0;
        for (int k = 0; k < 100; k++) {
            int a = rng.nextInt(n), b = rng.nextInt(n);
            double ca = w.cost(a, b, true);
            int ea = w.lastExpanded;
            double cd = w.cost(a, b, false);
            int ed = w.lastExpanded;
            check(Math.abs(ca - cd) < 1e-9, "chi phí A* " + ca + " khác Dijkstra " + cd);
            check(ea <= ed, "A* mở nhiều nút hơn Dijkstra");
            expA += ea; expD += ed;
        }
        check(expA < expD, "A* phải tiết kiệm nút mở rộng tổng thể");
    }

    // =====================================================================================
    // Sinh dữ liệu
    // =====================================================================================

    static void wfcConstraintsHold() {
        WfcGenerator wfc = new WfcGenerator();
        for (long seed = 0; seed < 10; seed++) {
            CityMap m = wfc.generate(25, 25, new Random(seed));
            if (m == null) continue;   // cho phép thất bại -> generator thử seed khác
            assertMapConsistent(m);
        }
    }

    /**
     * Với bộ tile chỉ gồm góc cua, WFC hay rơi vào mâu thuẫn -> buộc phải quay lui.
     * Kiểm tra: quay lui thật sự xảy ra và bản đồ kết quả vẫn thoả mọi ràng buộc.
     */
    static void wfcBacktrackingWorks() {
        int totalBacktracks = 0, produced = 0;
        for (long seed = 0; seed < 150; seed++) {
            WfcGenerator wfc = new WfcGenerator();
            Arrays.fill(wfc.weights, 0);
            wfc.weights[0] = 3;
            for (int t : new int[]{3, 6, 9, 12}) wfc.weights[t] = 1;
            CityMap m = wfc.generate(20, 20, new Random(seed));
            totalBacktracks += wfc.lastBacktracks;
            if (m == null) continue;
            produced++;
            assertMapConsistent(m);
        }
        check(totalBacktracks > 0, "phải có ít nhất một lần quay lui trong 150 seed");
        check(produced >= 140, "đa số seed phải sinh được bản đồ (" + produced + ")");
        System.out.println("         (" + totalBacktracks + " lần quay lui trên 150 bản đồ, sinh thành công " + produced + ")");
    }

    static void assertMapConsistent(CityMap m) {
        {
            for (int y = 0; y < m.height; y++)
                for (int x = 0; x < m.width; x++) {
                    int mask = m.roadMask[m.idx(x, y)];
                    check(Integer.bitCount(mask) != 1, "có đường cụt tại " + x + "," + y);
                    if (x + 1 < m.width)
                        eq((mask & CityMap.E) != 0, (m.roadMask[m.idx(x + 1, y)] & CityMap.W) != 0, "mép Đông-Tây tại " + x + "," + y);
                    if (y + 1 < m.height)
                        eq((mask & CityMap.S) != 0, (m.roadMask[m.idx(x, y + 1)] & CityMap.N) != 0, "mép Nam-Bắc tại " + x + "," + y);
                    if (x == 0) check((mask & CityMap.W) == 0, "lối ra biên Tây");
                    if (y == 0) check((mask & CityMap.N) == 0, "lối ra biên Bắc");
                    if (x == m.width - 1) check((mask & CityMap.E) == 0, "lối ra biên Đông");
                    if (y == m.height - 1) check((mask & CityMap.S) == 0, "lối ra biên Nam");
                }
        }
    }

    static void generatorProperties() throws Exception {
        for (int target : new int[]{50, 100}) {
            GenParams p = new GenParams();
            p.seed = 21;
            p.targetStops = target;
            Network net = new CityGenerator(p).generate();
            check(net.stops.size() >= target, "số trạm " + net.stops.size() + " < " + target);
            check(net.linePaths.size() >= 5, "số tuyến " + net.linePaths.size() + " < 5");
            check(RoadGraph.isConnected(net.map), "bản đồ phải liên thông");
            boolean[] served = new boolean[net.stops.size()];
            for (Trip tr : net.trips) {
                for (int i = 0; i < tr.stopCount(); i++) {
                    served[tr.stops[i]] = true;
                    check(tr.dep[i] >= tr.arr[i], "dep < arr");
                    if (i > 0) check(tr.arr[i] > tr.dep[i - 1], "thời gian phải tăng");
                }
            }
            for (int s = 0; s < served.length; s++) check(served[s], "trạm " + s + " không có tuyến nào");
            // Tất định: cùng seed -> cùng file kịch bản
            Network again = new CityGenerator(p).generate();
            Path f1 = Files.createTempFile("a", ".txt"), f2 = Files.createTempFile("b", ".txt");
            ScenarioIO.save(new Scenario("x", net), f1);
            ScenarioIO.save(new Scenario("x", again), f2);
            eq(Files.readString(f1), Files.readString(f2), "cùng seed phải cho cùng thành phố");
        }
    }

    static void scenarioRoundTrip() throws Exception {
        Network net = smallCity(14, 50);
        Scenario sc = new Scenario("rt", net);
        sc.requests.addAll(new RequestGenerator(net, 3).generate(8));
        Path f = Files.createTempFile("rt", ".txt");
        ScenarioIO.save(sc, f);
        Scenario back = ScenarioIO.load(f);
        eq(net.stops.size(), back.network.stops.size(), "số trạm");
        eq(net.trips.size(), back.network.trips.size(), "số chuyến");
        eq(net.connections().size(), back.network.connections().size(), "số connection");
        eq(sc.requests.size(), back.requests.size(), "số yêu cầu");
        check(Arrays.equals(net.map.roadMask, back.network.map.roadMask), "bản đồ");
        CsaRouter r1 = new CsaRouter(net), r2 = new CsaRouter(back.network);
        for (int i = 0; i < sc.requests.size(); i++) {
            Itinerary a = r1.route(sc.requests.get(i), null, null), b = r2.route(back.requests.get(i), null, null);
            eq(a.arrivalTime(), b.arrivalTime(), "giờ đến của yêu cầu " + i);
        }
    }

    static void scenarioErrorsHaveLineNumbers() {
        String[][] bad = {
                {"STOP A 0 0", "STOP B 1 0", "TRIP T1 L1 2 A@08:00 X@08:10"},           // trạm X không tồn tại
                {"STOP A 0 0", "STOP B 1 0", "TRIP T1 L1 2 A@08:10 B@08:00"},           // thời gian đi lùi
                {"STOP A 0 0", "STOP B 1 0", "FLY A B"},                                // lệnh lạ
        };
        int[] expectLine = {3, 3, 3};
        for (int i = 0; i < bad.length; i++) {
            try {
                ScenarioIO.parse("bad", Arrays.asList(bad[i]));
                throw new AssertionError("file sai số " + i + " phải bị từ chối");
            } catch (IllegalArgumentException e) {
                check(e.getMessage().contains("dòng " + expectLine[i]), "thông báo phải có số dòng: " + e.getMessage());
            }
        }
        // REQ tham chiếu trạm sai cũng phải bị từ chối
        try {
            ScenarioIO.parse("bad", Arrays.asList("STOP A 0 0", "REQ R1 A Z 08:00"));
            throw new AssertionError("REQ tới trạm không tồn tại phải bị từ chối");
        } catch (IllegalArgumentException expected) { /* đúng */ }
    }

    // =====================================================================================
    // Điều phối
    // =====================================================================================

    static void conflictScenario() throws Exception {
        Scenario sc = load("demo_conflict.txt");
        Network net = sc.network;
        PlanResult fifo = new FifoPlanner(net).plan(sc.requests, new ReservationManager(new ArraySeatLedger()));
        eq(1, fifo.served(), "FIFO phục vụ");
        eq(Reason.NO_SEAT, fifo.bookings.get(1).reason, "R1 bị từ chối vì hết ghế");
        PlanResult hf = new HardestFirstPlanner(net, 3).plan(sc.requests, new ReservationManager(new ArraySeatLedger()));
        eq(2, hf.served(), "Hardest-first phục vụ");
        PlanResult bb = new BranchAndBoundPlanner(net, 3, true).plan(sc.requests, new ReservationManager(new ArraySeatLedger()));
        eq(2, bb.served(), "B&B phục vụ");
        for (PlanResult r : List.of(fifo, hf, bb)) eq(List.of(), Checker.check(net, r.bookings), r.plannerName + " hợp lệ");
    }

    /** Instance ngẫu nhiên có tranh chấp: sức chứa nhỏ, nhiều khách cùng hành lang. */
    static Scenario contested(long seed, int stops, int requests, int capacity) {
        GenParams p = new GenParams();
        p.seed = seed;
        p.targetStops = stops;
        p.capacity = capacity;
        Network net = new CityGenerator(p).generate();
        Scenario sc = new Scenario("rand" + seed, net);
        sc.requests.addAll(new RequestGenerator(net, seed * 7 + 1).generate(requests));
        return sc;
    }

    static void plannersAlwaysValid() {
        for (long seed = 1; seed <= 40; seed++) {
            Scenario sc = contested(seed, 50, 10, 1 + (int) (seed % 3));
            Network net = sc.network;
            for (Planner pl : List.of(new FifoPlanner(net), new HardestFirstPlanner(net, 3), new BranchAndBoundPlanner(net, 3, true))) {
                ReservationManager rm = new ReservationManager(seed % 2 == 0 ? new ArraySeatLedger() : new SegmentTreeSeatLedger());
                PlanResult res = pl.plan(sc.requests, rm);
                eq(sc.requests.size(), res.bookings.size(), "mỗi yêu cầu một kết quả");
                eq(List.of(), Checker.check(net, res.bookings), pl.name() + " seed " + seed);
                assertLedgerMatches(net, rm.ledger(), res.bookings);
            }
        }
    }

    static void branchAndBoundOptimal() {
        int strictlyBetter = 0;
        for (long seed = 1; seed <= 25; seed++) {
            Scenario sc = contested(seed + 100, 50, 7, 1);
            Network net = sc.network;
            PlanResult hf = new HardestFirstPlanner(net, 2).plan(sc.requests, new ReservationManager(new ArraySeatLedger()));
            BranchAndBoundPlanner bbp = new BranchAndBoundPlanner(net, 2, true);
            PlanResult bb = bbp.plan(sc.requests, new ReservationManager(new ArraySeatLedger()));
            BranchAndBoundPlanner brute = new BranchAndBoundPlanner(net, 2, false);
            PlanResult bf = brute.plan(sc.requests, new ReservationManager(new ArraySeatLedger()));
            check(!bbp.hitLimit && !brute.hitLimit, "không được chạm giới hạn nút ở instance nhỏ");
            check(bb.served() > hf.served() || (bb.served() == hf.served() && bb.totalTravelSeconds() <= hf.totalTravelSeconds()),
                    "B&B tệ hơn Hardest-first ở seed " + seed);
            eq(bf.served(), bb.served(), "B&B và brute force phải cùng số khách, seed " + seed);
            eq(bf.totalTravelSeconds(), bb.totalTravelSeconds(), "B&B và brute force cùng tổng thời gian, seed " + seed);
            check(bb.nodesExplored <= bf.nodesExplored, "B&B phải duyệt ít nút hơn brute force");
            if (bb.served() > hf.served()) strictlyBetter++;
        }
        System.out.println("         (B&B phục vụ nhiều hơn Hardest-first ở " + strictlyBetter + "/25 instance)");
    }

    static void checkerCatchesErrors() throws Exception {
        Scenario sc = load("demo_spec.txt");
        Network net = sc.network;
        Trip t1 = net.tripByName("T1");
        Request r1 = sc.requests.get(0), r2 = sc.requests.get(1);
        // 1) Hai người cùng ngồi đoạn B->D của T1 (sức chứa 1)
        Booking b1 = Booking.served(r1, new Itinerary(List.of(Leg.ride(t1, 0, 2))));
        Booking b2 = Booking.served(r2, new Itinerary(List.of(Leg.ride(t1, 1, 3))));
        check(Checker.check(net, List.of(b1, b2)).stream().anyMatch(e -> e.contains("sức chứa")), "phải bắt lỗi quá tải");
        // 2) Lên xe trước giờ sẵn sàng
        Request early = new Request(9, "R9", r1.origin, r1.dest, t("08:30"));
        check(!Checker.check(net, List.of(Booking.served(early, new Itinerary(List.of(Leg.ride(t1, 0, 2)))))).isEmpty(),
                "phải bắt lỗi lên chuyến đã chạy");
        // 3) Kết thúc sai trạm
        check(!Checker.check(net, List.of(Booking.served(r1, new Itinerary(List.of(Leg.ride(t1, 0, 3)))))).isEmpty(),
                "phải bắt lỗi sai đích");
        // 4) Trùng booking cho một yêu cầu
        check(!Checker.check(net, List.of(b1, b1)).isEmpty(), "phải bắt lỗi trùng booking");
        // 5) Unserved thiếu lý do không thể tạo được (factory bắt buộc lý do) — kiểm tra trạm đóng
        net.stopByName("D").closedFrom = t("08:20");
        check(!Checker.check(net, List.of(b1)).isEmpty(), "phải bắt lỗi xuống ở trạm đã đóng");
    }

    /** Sổ ghế (do planner/simulator cập nhật dần) phải đúng bằng số đếm lại từ danh sách booking. */
    static void assertLedgerMatches(Network net, SeatLedger ledger, Collection<Booking> bookings) {
        Map<Integer, int[]> count = new HashMap<>();
        for (Booking b : bookings) {
            if (!b.isServed()) continue;
            for (Leg l : b.itinerary.rides()) {
                int[] a = count.computeIfAbsent(l.trip.id, k -> new int[l.trip.segmentCount()]);
                for (int s = l.boardIdx; s < l.alightIdx; s++) a[s]++;
            }
        }
        for (Trip tr : net.trips) {
            int[] a = count.getOrDefault(tr.id, new int[tr.segmentCount()]);
            for (int s = 0; s < tr.segmentCount(); s++)
                eq(a[s], ledger.occupied(tr, s), "sổ ghế lệch với booking ở " + tr.name + " đoạn " + s);
        }
    }

    // =====================================================================================
    // Sự kiện động
    // =====================================================================================

    static void transferScenarioEvents() throws Exception {
        Scenario sc = load("demo_transfer.txt");
        Network net = sc.network;
        Planner pl = new HardestFirstPlanner(net, 3);
        ReservationManager rm = new ReservationManager(new ArraySeatLedger());
        PlanResult res = pl.plan(sc.requests, rm);
        eq(3, res.served(), "ban đầu phục vụ cả 3");
        Simulator sim = new Simulator(net, rm, pl);
        sim.load(res);
        for (Event e : sc.events) sim.schedule(e);

        var rep = sim.step();                                   // 08:03 X1 trễ 5'
        eq(List.of("R1", "R2"), rep.rebooked, "R1, R2 đặt lại sau khi lỡ chuyến nối");
        eq(t("08:34"), sim.booking(0).itinerary.arrivalTime(), "R1 sang Y2");
        eq(t("08:54"), sim.booking(1).itinerary.arrivalTime(), "R2 sang Y3 vì Y2 hết ghế đoạn H-Q");
        rep = sim.step();                                       // 08:12 yêu cầu mới R4
        eq(List.of("R4"), rep.rebooked, "R4 được phục vụ");
        rep = sim.step();                                       // 08:20 đóng Q
        eq(Reason.DISRUPTED, sim.booking(0).reason, "R1 đang ở H, đích đóng -> DISRUPTED");
        eq(Reason.STOP_CLOSED, sim.booking(2).reason, "R3 chưa đi, đích đóng -> STOP_CLOSED");
        check(sim.booking(1).isServed(), "R2 không xuống ở Q nên không bị ảnh hưởng");
        rep = sim.step();                                       // 08:30 mở lại Q
        check(sim.booking(2).isServed(), "R3 được phục vụ lại sau khi mở trạm");
        eq(Reason.DISRUPTED, sim.booking(0).reason, "R1 DISRUPTED không đặt lại từ origin");
        eq(List.of(), Checker.check(net, sim.bookings()), "cuối cùng vẫn hợp lệ");
        assertLedgerMatches(net, rm.ledger(), sim.bookings());
    }

    /**
     * R1 đi X1 (P 08:00 -> H 08:08) rồi chuyển sang Y1 (H 08:11:30). Lúc 08:12 R1 đã ngồi trên Y1.
     * Nếu lúc này có tin "X1 trễ 5 phút từ P" thì KHÔNG được dời giờ X1 ở P và H (xe đã chạy qua),
     * nếu không lần chuyển tuyến đã xảy ra sẽ trở thành "không hợp lệ" một cách vô lý.
     */
    static void delayCannotRewritePast() throws Exception {
        Scenario sc = load("demo_transfer.txt");
        Network net = sc.network;
        Planner pl = new HardestFirstPlanner(net, 3);
        ReservationManager rm = new ReservationManager(new ArraySeatLedger());
        Simulator sim = new Simulator(net, rm, pl);
        sim.load(pl.plan(sc.requests, rm));
        Trip x1 = net.tripByName("X1");
        eq("Y1", sim.booking(0).itinerary.rides().get(1).trip.name, "R1 ban đầu nối sang Y1");
        var rep = sim.apply(Event.delay(t("08:12"), x1.id, 0, 300));
        eq(t("08:08"), x1.arr[1], "giờ X1 tới H (quá khứ) không được đổi");
        eq(t("08:15"), x1.arr[2], "giờ tới R (trạm cuối, arr chưa xảy ra) giữ nguyên vì trễ tính từ lúc rời R");
        check(rep.note != null, "phải ghi chú việc điều chỉnh trạm bắt đầu trễ");
        eq("Y1", sim.booking(0).itinerary.rides().get(1).trip.name, "R1 vẫn trên Y1");
        eq(List.of(), Checker.check(net, sim.bookings()), "mọi booking vẫn hợp lệ");
        assertLedgerMatches(net, rm.ledger(), sim.bookings());
    }

    static void randomSimulationInvariants() {
        int events = 0, rebooked = 0;
        for (long seed = 1; seed <= 15; seed++) {
            Scenario sc = contested(seed + 300, seed % 3 == 0 ? 100 : 50, seed % 3 == 0 ? 30 : 10, 2);
            Network net = sc.network;
            Planner pl = new HardestFirstPlanner(net, 3);
            ReservationManager rm = new ReservationManager(new SegmentTreeSeatLedger());
            Simulator sim = new Simulator(net, rm, pl);
            sim.load(pl.plan(sc.requests, rm));
            Random rng = new Random(seed);
            int now = t("07:00");
            for (int k = 0; k < 12; k++) {
                now += 60 * (1 + rng.nextInt(6));
                int kind = rng.nextInt(4);
                // Một nửa sự kiện nhắm thẳng vào chuyến/trạm đang có khách (kể cả trạm xe ĐÃ rời — phải được xử lý
                // đúng nguyên tắc "quá khứ không đổi"); nửa còn lại chọn ngẫu nhiên.
                List<Booking> served = new ArrayList<>();
                for (Booking b : sim.bookings()) if (b.isServed()) served.add(b);
                boolean targeted = !served.isEmpty() && rng.nextBoolean();
                if (kind == 0) {
                    if (targeted) {
                        Leg l = served.get(rng.nextInt(served.size())).itinerary.rides().get(0);
                        sim.schedule(Event.delay(now, l.trip.id, l.boardIdx, 60 * (2 + rng.nextInt(10))));
                    } else {
                        Trip tr = net.trips.get(rng.nextInt(net.trips.size()));
                        sim.schedule(Event.delay(now, tr.id, rng.nextInt(tr.stopCount()), 60 * (2 + rng.nextInt(10))));
                    }
                } else if (kind == 1) {
                    if (targeted) {
                        Itinerary it = served.get(rng.nextInt(served.size())).itinerary;
                        sim.schedule(Event.closeStop(now, it.legs.get(rng.nextInt(it.legs.size())).toStop()));
                    } else sim.schedule(Event.closeStop(now, rng.nextInt(net.stops.size())));
                } else if (kind == 2) {
                    sim.schedule(Event.reopenStop(now, rng.nextInt(net.stops.size())));
                } else {
                    int o = rng.nextInt(net.stops.size()), d = (o + 1 + rng.nextInt(net.stops.size() - 1)) % net.stops.size();
                    sim.schedule(Event.newRequest(now, new Request(1000 + k, "N" + k, o, d, now)));
                }
                var rep = sim.step();
                events++;
                rebooked += rep.rebooked.size();
                eq(List.of(), Checker.check(net, sim.bookings()), "seed " + seed + " sau sự kiện " + rep);
                assertLedgerMatches(net, rm.ledger(), sim.bookings());
            }
        }
        check(events == 180 && rebooked > 0, "phải có sự kiện gây đặt lại (" + rebooked + ")");
    }
}
