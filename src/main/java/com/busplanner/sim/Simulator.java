package com.busplanner.sim;

import com.busplanner.check.Checker;
import com.busplanner.coord.PlanResult;
import com.busplanner.coord.Planner;
import com.busplanner.ds.MinHeap;
import com.busplanner.model.*;
import com.busplanner.routing.CsaRouter;
import com.busplanner.seats.ReservationManager;

import java.util.*;

/**
 * Bộ mô phỏng sự kiện rời rạc (discrete-event simulation) + replan cục bộ.
 *
 * Trạng thái: các booking hiện tại + sổ ghế (trong ReservationManager).
 * Chỉ mục ngược (inverse index) giúp tìm NHANH booking bị ảnh hưởng thay vì duyệt tất cả:
 *   byTrip[tripId] -> các request đang dùng chuyến đó
 *   byStop[stopId] -> các request lên/xuống/đi bộ ở trạm đó
 * Sự kiện xếp trong min-heap theo (time, seq) và được xử lý theo thứ tự thời gian.
 *
 * Khi một booking bị ảnh hưởng ở thời điểm T (giờ xảy ra sự kiện):
 *   1. Nếu hành trình vẫn hợp lệ với dữ liệu mới -> GIỮ NGUYÊN (giờ tự cập nhật theo chuyến).
 *   2. Nếu khách CHƯA bắt đầu đi (chặng đầu bắt đầu >= T) -> trả ghế, đặt lại từ origin, sớm nhất lúc T.
 *   3. Nếu khách ĐANG đi -> giữ nguyên phần đã đi; nếu đang ngồi trên xe thì thử mọi trạm xuống phía trước
 *      còn mở, từ đó tìm phần hành trình còn lại; chọn phương án đến đích sớm nhất.
 *      Không có phương án nào -> DISRUPTED.
 */
public class Simulator {
    private final Network net;
    private final ReservationManager rm;
    private final Planner planner;
    private final CsaRouter router;
    private final Map<Integer, Booking> bookings = new LinkedHashMap<>();
    private final Map<Integer, Set<Integer>> byTrip = new HashMap<>();
    private final Map<Integer, Set<Integer>> byStop = new HashMap<>();
    private final MinHeap<Event> events = new MinHeap<>(
            Comparator.comparingInt((Event e) -> e.time).thenComparingInt(e -> e.seq));
    public final List<ReplanReport> log = new ArrayList<>();

    public Simulator(Network net, ReservationManager rm, Planner planner) {
        this.net = net;
        this.rm = rm;
        this.planner = planner;
        this.router = new CsaRouter(net);
    }

    /** Nạp kết quả lập kế hoạch ban đầu (ghế đã được planner giữ sẵn trong rm). */
    public void load(PlanResult plan) {
        for (Booking b : plan.bookings) put(b);
    }

    public Collection<Booking> bookings() { return bookings.values(); }
    public Booking booking(int requestId) { return bookings.get(requestId); }
    public void schedule(Event e) { events.add(e); }
    public boolean hasPendingEvents() { return !events.isEmpty(); }
    public int pendingEvents() { return events.size(); }

    /** Xử lý sự kiện kế tiếp theo thời gian. */
    public ReplanReport step() { return apply(events.poll()); }

    public ReplanReport apply(Event e) {
        long t0 = System.nanoTime();
        ReplanReport rep = new ReplanReport(e);
        Set<Integer> affected = new TreeSet<>();

        switch (e.type) {
            case DELAY_TRIP: {
                Trip trip = net.trips.get(e.tripId);
                // QUÁ KHỨ KHÔNG ĐỔI: không thể làm trễ một trạm mà xe đã rời trước thời điểm sự kiện.
                // Độ trễ chỉ áp dụng từ trạm đầu tiên có giờ rời >= e.time.
                int idx = e.fromIdx;
                while (idx < trip.stopCount() && trip.dep[idx] < e.time) idx++;
                if (idx == trip.stopCount()) {
                    rep.note = "chuyến đã chạy xong trước thời điểm sự kiện — bỏ qua";
                    break;
                }
                if (idx != e.fromIdx)
                    rep.note = "xe đã rời các trạm trước đó, trễ áp dụng từ trạm " + net.stop(trip.stops[idx]).name;
                trip.delayFrom(idx, e.delaySeconds);
                net.rebuildConnections();                       // giờ chạy đổi -> sắp lại connection
                affected.addAll(byTrip.getOrDefault(trip.id, Collections.emptySet()));
                break;
            }
            case CLOSE_STOP:
                net.stop(e.stopId).closedFrom = e.time;
                affected.addAll(byStop.getOrDefault(e.stopId, Collections.emptySet()));
                // Người đang bị từ chối không cần xét lại khi đóng thêm trạm.
                break;
            case REOPEN_STOP:
                net.stop(e.stopId).closedFrom = Stop.NEVER;
                // Thử phục vụ lại người bị từ chối khi CHƯA đi. Người DISRUPTED đang kẹt giữa đường
                // (không còn ở origin) nên không thể đặt lại từ đầu — cần nhân viên hỗ trợ trực tiếp.
                for (Booking b : bookings.values())
                    if (!b.isServed() && b.reason != Reason.DISRUPTED) affected.add(b.request.id);
                break;
            case NEW_REQUEST: {
                Request r = e.request;
                Booking b = bookFrom(r, e.time);
                put(b);
                rep.affected.add(r.name);
                (b.isServed() ? rep.rebooked : rep.nowUnserved).add(r.name);
                rep.untouched = bookings.size() - 1;
                rep.nanos = System.nanoTime() - t0;
                log.add(rep);
                return rep;
            }
        }

        List<Booking> list = new ArrayList<>();
        for (int rid : affected) list.add(bookings.get(rid));
        list.sort(Comparator.comparingInt((Booking b) -> b.request.earliestDep).thenComparingInt(b -> b.request.id));
        for (Booking b : list) {
            rep.affected.add(b.request.name);
            Booking nb = replan(b, e.time);
            if (nb == b) { (b.isServed() ? rep.kept : rep.nowUnserved).add(b.request.name); continue; }
            (nb.isServed() ? rep.rebooked : rep.nowUnserved).add(b.request.name);
        }
        rep.untouched = bookings.size() - affected.size();
        rep.nanos = System.nanoTime() - t0;
        log.add(rep);
        return rep;
    }

    /** @return chính b nếu giữ nguyên; ngược lại booking mới (đã được ghi vào hệ thống). */
    private Booking replan(Booking b, int now) {
        Request r = b.request;
        if (!b.isServed()) {
            Booking nb = bookFrom(r, now);
            if (!nb.isServed()) return b;                      // vẫn chưa phục vụ được -> giữ trạng thái cũ
            remove(b);
            put(nb);
            return nb;
        }
        if (Checker.check(net, Collections.singletonList(b)).isEmpty()) return b;   // vẫn hợp lệ

        List<Leg> legs = b.itinerary.legs;
        int[] start = new int[legs.size()], end = new int[legs.size()];
        int cur = r.earliestDep;
        for (int i = 0; i < legs.size(); i++) {
            Leg l = legs.get(i);
            start[i] = l.isRide() ? l.boardTime() : cur;
            end[i] = l.isRide() ? l.alightTime() : cur + l.walkSeconds;
            cur = end[i];
        }
        int started = 0;
        while (started < legs.size() && start[started] < now) started++;

        remove(b);                                              // trả toàn bộ ghế, lát nữa giữ lại phần cần

        if (started == 0) {                                     // chưa đi: đặt lại từ đầu
            Booking nb = bookFrom(r, now);
            put(nb);
            return nb;
        }

        // Đang đi: phần đã đi (prefix) giữ nguyên, chỉ thay phần còn lại.
        List<Leg> prefix = new ArrayList<>(legs.subList(0, started));
        Leg last = prefix.get(prefix.size() - 1);
        Itinerary best = null;

        if (last.isRide() && last.alightTime() >= now) {
            // Đang ngồi trên xe: thử mọi trạm xuống phía trước (giờ đến >= now) còn mở.
            Trip trip = last.trip;
            for (int j = last.boardIdx + 1; j < trip.stopCount(); j++) {
                if (trip.arr[j] < now || net.stop(trip.stops[j]).closedAt(trip.arr[j])) continue;
                List<Leg> pre = new ArrayList<>(prefix);
                pre.set(pre.size() - 1, Leg.ride(trip, last.boardIdx, j));
                Itinerary cand = complete(pre, trip.stops[j], trip.arr[j] + net.minTransfer, r.dest, now);
                if (cand != null && (best == null || cand.arrivalTime() < best.arrivalTime())) best = cand;
            }
        } else {
            // Đã xuống xe / đang đi bộ: tìm tiếp từ trạm cuối của prefix.
            // Quy tắc chuyển tuyến giống Checker: sau một chặng xe (kể cả khi đã đi bộ tiếp) cần thêm minTransfer.
            int anchor = last.toStop();
            boolean afterRide = last.isRide() || (started >= 2 && legs.get(started - 2).isRide());
            int readyAt = end[started - 1] + (afterRide ? net.minTransfer : 0);
            if (!net.stop(anchor).closedAt(end[started - 1]))
                best = complete(prefix, anchor, Math.max(readyAt, now), r.dest, now);
        }

        Booking nb;
        if (best != null && rm.reserve(best)) nb = Booking.served(r, best);
        else nb = Booking.unserved(r, Reason.DISRUPTED);
        put(nb);
        return nb;
    }

    /**
     * Ghép prefix với phần còn lại từ trạm `at` (sẵn sàng lúc `readyAt`) tới dest.
     * Chỉ kiểm tra ghế, KHÔNG giữ ghế (giữ ghế làm ở replan sau khi chọn phương án tốt nhất).
     */
    private Itinerary complete(List<Leg> prefix, int at, int readyAt, int dest, int now) {
        Itinerary pre = new Itinerary(prefix);
        if (!rm.reserve(pre)) return null;                      // prefix mới (nếu kéo dài) phải còn ghế
        try {
            if (at == dest) return pre;
            Itinerary suffix = router.route(at, dest, Math.max(readyAt, now), rm.ledger(), null);
            if (suffix == null) return null;
            List<Leg> all = new ArrayList<>(prefix);
            all.addAll(suffix.legs);
            return new Itinerary(all);
        } finally {
            rm.release(pre);
        }
    }

    /**
     * Đặt cho khách r nhưng không cho lên chuyến nào rời bến trước `now` (quá khứ không đổi được).
     * Booking trả về vẫn gắn với request GỐC, để thời gian chờ được tính từ lúc khách thật sự sẵn sàng.
     */
    private Booking bookFrom(Request r, int now) {
        Request at = r.earliestDep >= now ? r : new Request(r.id, r.name, r.origin, r.dest, now);
        Booking nb = planner.bookGreedy(at, rm);
        return nb.isServed() ? Booking.served(r, nb.itinerary) : Booking.unserved(r, nb.reason);
    }

    private void put(Booking b) {
        bookings.put(b.request.id, b);
        if (!b.isServed()) return;
        for (Leg l : b.itinerary.legs) {
            if (l.isRide()) byTrip.computeIfAbsent(l.trip.id, k -> new HashSet<>()).add(b.request.id);
            byStop.computeIfAbsent(l.fromStop(), k -> new HashSet<>()).add(b.request.id);
            byStop.computeIfAbsent(l.toStop(), k -> new HashSet<>()).add(b.request.id);
        }
    }

    private void remove(Booking b) {
        bookings.remove(b.request.id);
        if (!b.isServed()) return;
        rm.release(b.itinerary);
        for (Leg l : b.itinerary.legs) {
            if (l.isRide()) { Set<Integer> s = byTrip.get(l.trip.id); if (s != null) s.remove(b.request.id); }
            Set<Integer> a = byStop.get(l.fromStop()); if (a != null) a.remove(b.request.id);
            Set<Integer> z = byStop.get(l.toStop()); if (z != null) z.remove(b.request.id);
        }
    }
}
