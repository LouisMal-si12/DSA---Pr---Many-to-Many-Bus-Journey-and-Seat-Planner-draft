package com.busplanner;

import com.busplanner.model.*;

import java.util.*;

/**
 * Bộ định tuyến THAM CHIẾU, cố ý viết khác hẳn CSA để kiểm chứng CSA:
 * không sắp xếp connection, mà lặp "thả lỏng" (relaxation) trên mọi connection theo thứ tự ngẫu nhiên
 * cho tới khi không còn gì thay đổi (giống Bellman-Ford). Chậm nhưng dễ tin là đúng.
 * Chỉ trả về giờ đến sớm nhất (không dựng hành trình), không xét ghế.
 */
public final class ReferenceRouter {
    private ReferenceRouter() {}

    public static int earliestArrival(Network net, int origin, int dest, int start, Random shuffleRng) {
        int n = net.stops.size();
        int[] ready = new int[n];
        Arrays.fill(ready, Integer.MAX_VALUE);
        ready[origin] = start;
        for (Footpath f : net.footpathsFrom.get(origin))
            if (f.to != dest) ready[f.to] = Math.min(ready[f.to], start + f.seconds);

        // reachable[trip][seg] = có thể đang ở trên chuyến trip khi đi đoạn seg
        Map<Integer, boolean[]> onboard = new HashMap<>();
        for (Trip t : net.trips) onboard.put(t.id, new boolean[t.segmentCount()]);

        List<Connection> conns = new ArrayList<>(net.connections());
        int best = Integer.MAX_VALUE;
        boolean changed = true;
        while (changed) {
            changed = false;
            Collections.shuffle(conns, shuffleRng);
            for (Connection c : conns) {
                if (c.dep() < start) continue;
                Trip t = c.trip;
                boolean[] ob = onboard.get(t.id);
                boolean can = ob[c.segIdx]
                        || (c.segIdx > 0 && ob[c.segIdx - 1])
                        || ready[c.from()] <= c.dep();
                if (!can) continue;
                if (!ob[c.segIdx]) { ob[c.segIdx] = true; changed = true; }
                int arr = c.arr(), to = c.to();
                if (to == dest && arr < best) { best = arr; changed = true; }
                if (arr + net.minTransfer < ready[to]) { ready[to] = arr + net.minTransfer; changed = true; }
                for (Footpath f : net.footpathsFrom.get(to)) {
                    if (f.to == dest) {
                        if (arr + f.seconds < best) { best = arr + f.seconds; changed = true; }
                    } else if (arr + net.minTransfer + f.seconds < ready[f.to]) {
                        ready[f.to] = arr + net.minTransfer + f.seconds;
                        changed = true;
                    }
                }
            }
        }
        return best;
    }
}
