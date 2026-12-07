package com.busplanner.coord;

import com.busplanner.ds.MinHeap;
import com.busplanner.model.Booking;
import com.busplanner.model.Network;
import com.busplanner.model.Request;
import com.busplanner.routing.AlternativeFinder;
import com.busplanner.seats.ReservationManager;

import java.util.*;

/**
 * Heuristic "khó trước" (most-constrained first).
 *
 * Nhận xét: người có ít phương án thay thế dễ bị "mắc kẹt" nếu người khác lấy mất ghế của họ,
 * trong khi người nhiều phương án vẫn còn đường khác. Vì vậy:
 *   1. Với mỗi yêu cầu, đếm số hành trình khác nhau (tối đa k) khi xe còn trống.
 *   2. Đưa vào min-heap với khoá (số phương án, giờ xuất phát, id).
 *   3. Lần lượt lấy người khó nhất ra và đặt tham lam như FIFO.
 * Không đảm bảo tối ưu, nhưng rẻ và thường hơn FIFO khi có tranh chấp ghế.
 */
public class HardestFirstPlanner extends Planner {
    private final int k;

    public HardestFirstPlanner(Network net, int k) {
        super(net);
        this.k = k;
    }

    @Override public String name() { return "Hardest-first"; }

    @Override public PlanResult plan(List<Request> requests, ReservationManager rm) {
        long t0 = System.nanoTime();
        AlternativeFinder alt = new AlternativeFinder(router);
        Map<Integer, Integer> options = new HashMap<>();
        for (Request r : requests)
            options.put(r.id, validate(r) != null ? 0 : alt.find(r, k, null).size());

        MinHeap<Request> heap = new MinHeap<>(Comparator
                .comparingInt((Request r) -> options.get(r.id))
                .thenComparingInt(r -> r.earliestDep)
                .thenComparingInt(r -> r.id));
        for (Request r : requests) heap.add(r);

        Map<Integer, Booking> byId = new HashMap<>();
        while (!heap.isEmpty()) {
            Request r = heap.poll();
            byId.put(r.id, bookGreedy(r, rm));
        }
        PlanResult res = new PlanResult(name());
        for (Request r : requests) res.bookings.add(byId.get(r.id));
        res.computeNanos = System.nanoTime() - t0;
        return res;
    }
}
