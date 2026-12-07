package com.busplanner.routing;

import com.busplanner.ds.LinkedQueue;
import com.busplanner.model.Itinerary;
import com.busplanner.model.Leg;
import com.busplanner.model.Request;
import com.busplanner.seats.SeatLedger;

import java.util.*;

/**
 * Sinh tối đa k hành trình KHÁC NHAU cho một yêu cầu bằng cách loại dần các chuyến.
 *
 * Cách làm (duyệt theo chiều rộng trên "tập chuyến bị loại"):
 *   1. Hàng đợi bắt đầu với tập rỗng {}.
 *   2. Lấy một tập E ra, chạy CSA với E bị loại -> được hành trình P (nếu có).
 *   3. Nếu P chưa thấy bao giờ thì thêm vào kết quả.
 *   4. Với mỗi chuyến t mà P dùng, đẩy tập E ∪ {t} vào hàng đợi.
 * Dừng khi đủ k hành trình hoặc đã thử maxRuns lần CSA.
 * Các tập loại đã thử được ghi nhớ (HashSet) để không chạy lặp.
 */
public class AlternativeFinder {
    private final CsaRouter router;
    public int maxRuns = 30;

    public AlternativeFinder(CsaRouter router) { this.router = router; }

    public List<Itinerary> find(Request r, int k, SeatLedger ledger) {
        List<Itinerary> result = new ArrayList<>();
        Set<String> seenSignatures = new HashSet<>();
        Set<Set<Integer>> triedSets = new HashSet<>();
        LinkedQueue<Set<Integer>> queue = new LinkedQueue<>();
        queue.enqueue(new TreeSet<>());
        int runs = 0;

        while (!queue.isEmpty() && result.size() < k && runs < maxRuns) {
            Set<Integer> excluded = queue.dequeue();
            if (!triedSets.add(excluded)) continue;
            runs++;
            Itinerary it = router.route(r, ledger, excluded);
            if (it == null) continue;
            if (seenSignatures.add(it.signature())) result.add(it);
            for (Leg leg : it.rides()) {
                Set<Integer> next = new TreeSet<>(excluded);
                next.add(leg.trip.id);
                queue.enqueue(next);
            }
        }
        // Sắp theo giờ đến, rồi số lần chuyển tuyến.
        result.sort(Comparator.comparingInt(Itinerary::arrivalTime).thenComparingInt(Itinerary::transfers));
        return result;
    }
}
