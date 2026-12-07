package com.busplanner.coord;

import com.busplanner.model.*;
import com.busplanner.routing.AlternativeFinder;
import com.busplanner.seats.ReservationManager;

import java.util.*;

/**
 * Branch-and-bound: tìm cách gán tốt nhất trong tập ứng viên.
 *
 * Mục tiêu (so sánh theo thứ tự từ điển — lexicographic):
 *   1. Số khách được phục vụ: càng NHIỀU càng tốt.
 *   2. Tổng thời gian hành trình: càng ÍT càng tốt.
 *
 * Mỗi khách có một danh sách ứng viên = k hành trình thay thế (xe trống) + hành trình mà
 * Hardest-first đã chọn cho khách đó, cộng thêm lựa chọn "không phục vụ".
 * Cây tìm kiếm: tầng i quyết định cho khách thứ i. Ở mỗi nút ta thử giữ ghế (reserve);
 * nếu không đủ ghế thì nhánh đó bị loại ngay. Quay lui (backtrack) bằng cách trả ghế (release).
 *
 * Cắt nhánh (bound): giả sử mọi khách còn lại đều được phục vụ với hành trình nhanh nhất của họ.
 * Nếu kể cả vậy vẫn không hơn lời giải tốt nhất hiện có thì bỏ nhánh.
 * Lời giải ban đầu (incumbent) = kết quả Hardest-first, nên kết quả không bao giờ tệ hơn Hardest-first.
 *
 * Với prune = false, lớp này trở thành brute force (vét cạn) dùng để kiểm chứng trên dữ liệu nhỏ.
 */
public class BranchAndBoundPlanner extends Planner {
    private final int k;
    private final boolean prune;
    public long nodeLimit = 3_000_000;

    private List<Request> order;
    private List<List<Itinerary>> cands;
    private long[] minTravelSuffix;     // minTravelSuffix[i] = tổng thời gian nhỏ nhất của khách i..n-1
    private Itinerary[] current, best;
    private int bestServed;
    private long bestTravel;
    private long nodes;
    private ReservationManager rm;
    public boolean hitLimit;

    public BranchAndBoundPlanner(Network net, int k, boolean prune) {
        super(net);
        this.k = k;
        this.prune = prune;
    }

    @Override public String name() { return prune ? "Branch&Bound" : "Brute force"; }

    @Override public PlanResult plan(List<Request> requests, ReservationManager rm) {
        long t0 = System.nanoTime();
        this.rm = rm;
        int n = requests.size();

        // 1) Lời giải ban đầu từ Hardest-first (chạy trên chính sổ ghế rồi trả lại ghế).
        PlanResult hf = new HardestFirstPlanner(net, k).plan(requests, rm);
        Map<Integer, Itinerary> hfChoice = new HashMap<>();
        for (Booking b : hf.bookings) if (b.isServed()) { hfChoice.put(b.request.id, b.itinerary); rm.release(b.itinerary); }

        // 2) Danh sách ứng viên cho từng khách.
        AlternativeFinder alt = new AlternativeFinder(router);
        Map<Integer, List<Itinerary>> candById = new HashMap<>();
        for (Request r : requests) {
            List<Itinerary> list = new ArrayList<>();
            if (validate(r) == null) {
                list.addAll(alt.find(r, k, null));
                Itinerary h = hfChoice.get(r.id);
                if (h != null && list.stream().noneMatch(x -> x.signature().equals(h.signature()))) list.add(h);
                list.sort(Comparator.comparingInt(Itinerary::arrivalTime));
            }
            candById.put(r.id, list);
        }

        // 3) Thứ tự duyệt: khách ít ứng viên trước (cây hẹp ở gốc -> cắt nhánh sớm hơn).
        order = new ArrayList<>(requests);
        order.sort(Comparator.comparingInt((Request r) -> candById.get(r.id).size()).thenComparingInt(r -> r.id));
        cands = new ArrayList<>();
        for (Request r : order) cands.add(candById.get(r.id));

        minTravelSuffix = new long[n + 1];
        for (int i = n - 1; i >= 0; i--) {
            long m = Long.MAX_VALUE;
            for (Itinerary it : cands.get(i)) m = Math.min(m, it.arrivalTime() - order.get(i).earliestDep);
            minTravelSuffix[i] = minTravelSuffix[i + 1] + (m == Long.MAX_VALUE ? 0 : m);
        }

        // 4) Incumbent = Hardest-first.
        current = new Itinerary[n];
        best = new Itinerary[n];
        bestServed = 0;
        bestTravel = 0;
        for (int i = 0; i < n; i++) {
            Itinerary h = hfChoice.get(order.get(i).id);
            best[i] = h;
            if (h != null) { bestServed++; bestTravel += h.arrivalTime() - order.get(i).earliestDep; }
        }
        if (!prune) { bestServed = -1; bestTravel = Long.MAX_VALUE; } // brute force: bắt đầu từ con số không

        nodes = 0;
        hitLimit = false;
        dfs(0, 0, 0);

        // 5) Giữ ghế thật cho lời giải tốt nhất và tạo kết quả.
        Map<Integer, Booking> byId = new HashMap<>();
        for (int i = 0; i < n; i++) {
            Request r = order.get(i);
            if (best[i] != null && rm.reserve(best[i])) byId.put(r.id, Booking.served(r, best[i]));
            else byId.put(r.id, Booking.unserved(r, explainFailure(r)));
        }
        PlanResult res = new PlanResult(name());
        for (Request r : requests) res.bookings.add(byId.get(r.id));
        res.nodesExplored = nodes;
        res.computeNanos = System.nanoTime() - t0;
        return res;
    }

    private boolean better(int served, long travel) {
        return served > bestServed || (served == bestServed && travel < bestTravel);
    }

    private void dfs(int i, int served, long travel) {
        if (nodes++ > nodeLimit) { hitLimit = true; return; }
        int n = order.size();
        if (i == n) {
            if (better(served, travel)) {
                bestServed = served;
                bestTravel = travel;
                best = current.clone();
            }
            return;
        }
        if (prune) {
            int maxServed = served + (n - i);
            if (maxServed < bestServed) return;
            if (maxServed == bestServed && travel + minTravelSuffix[i] >= bestTravel) return;
        }
        Request r = order.get(i);
        for (Itinerary it : cands.get(i)) {
            if (!rm.reserve(it)) continue;          // hết ghế -> nhánh này không khả thi
            current[i] = it;
            dfs(i + 1, served + 1, travel + (it.arrivalTime() - r.earliestDep));
            rm.release(it);                         // quay lui
            current[i] = null;
            if (hitLimit) return;
        }
        dfs(i + 1, served, travel);                 // lựa chọn: không phục vụ khách này
    }
}
