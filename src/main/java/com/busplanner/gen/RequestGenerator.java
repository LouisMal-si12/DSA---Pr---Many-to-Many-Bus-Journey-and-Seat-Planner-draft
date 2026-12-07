package com.busplanner.gen;

import com.busplanner.model.Network;
import com.busplanner.model.Request;
import com.busplanner.model.Time;
import com.busplanner.model.Trip;
import com.busplanner.routing.CsaRouter;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Sinh lô yêu cầu hành khách ngẫu nhiên (có seed).
 * Để có TRANH CHẤP GHẾ (thứ mà đề muốn thấy), một phần yêu cầu được sinh theo "hành lang nóng"
 * (hot corridor): lên và xuống dọc cùng một chuyến đông khách, giờ đi gần nhau — giống giờ tan tầm thật.
 * Mỗi yêu cầu sinh ra đều có ít nhất một hành trình khi xe còn trống (kiểm tra bằng CSA).
 */
public class RequestGenerator {
    private final Network net;
    private final Random rng;
    public int windowStart = Time.parse("07:00");
    public int windowEnd = Time.parse("08:00");
    /** Tỉ lệ yêu cầu thuộc hành lang nóng (0..1). */
    public double hotShare = 0.6;

    public RequestGenerator(Network net, long seed) {
        this.net = net;
        this.rng = new Random(seed);
    }

    public List<Request> generate(int count) {
        CsaRouter router = new CsaRouter(net);
        List<Request> out = new ArrayList<>();
        // Hành lang nóng: một chuyến dài trong khung giờ, khách lên ở nửa đầu và xuống ở nửa sau.
        Trip hot = pickHotTrip();
        int guard = 0;
        while (out.size() < count && guard++ < count * 200) {
            int o, d, t;
            if (hot != null && rng.nextDouble() < hotShare) {
                int n = hot.stopCount();
                int bi = rng.nextInt(Math.max(1, n / 2));
                int ai = n / 2 + rng.nextInt(n - n / 2);
                if (ai <= bi) continue;
                o = hot.stops[bi];
                d = hot.stops[ai];
                t = hot.dep[bi] - 60 * (2 + rng.nextInt(10));
            } else {
                o = rng.nextInt(net.stops.size());
                d = rng.nextInt(net.stops.size());
                t = windowStart + rng.nextInt(Math.max(1, windowEnd - windowStart));
            }
            if (o == d) continue;
            t = t / 60 * 60;   // làm tròn tới phút cho dễ đọc
            int id = out.size();
            Request r = new Request(id, "R" + (id + 1), o, d, t);
            if (router.route(r, null, null) == null) continue;
            out.add(r);
        }
        return out;
    }

    private Trip pickHotTrip() {
        Trip best = null;
        for (Trip tr : net.trips) {
            if (tr.dep[0] < windowStart || tr.dep[0] > windowEnd) continue;
            if (best == null || tr.stopCount() > best.stopCount() || (tr.stopCount() == best.stopCount() && rng.nextBoolean()))
                best = tr;
        }
        return best;
    }
}
