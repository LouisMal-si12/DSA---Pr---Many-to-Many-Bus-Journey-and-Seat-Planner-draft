package com.busplanner.routing;

import com.busplanner.ds.ArrayStack;
import com.busplanner.model.*;
import com.busplanner.seats.SeatLedger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Connection Scan Algorithm (CSA) — tìm hành trình đến sớm nhất (earliest arrival) trên lịch chạy.
 *
 * Ý tưởng: mọi đoạn chạy (connection) được sắp theo giờ rời bến. Quét một lượt từ sớm đến muộn;
 * với mỗi connection c, nếu ta "đang ở trên chuyến" c.trip, hoặc đã có mặt ở trạm c.from kịp trước c.dep,
 * thì có thể dùng c, và cập nhật giờ sớm nhất có mặt ở c.to.
 * Vì quét theo thứ tự thời gian nên không cần priority queue như Dijkstra.
 *
 * Mảng trạng thái:
 *   ready[s]      : thời điểm sớm nhất có thể LÊN XE tại trạm s (đã cộng thời gian chuyển tuyến).
 *   readyPred[s]  : "vết" giải thích vì sao có ready[s] (để truy vết lại hành trình).
 *   boardConn[t]  : connection mà tại đó ta lên chuyến t (null = chưa ở trên chuyến t).
 *   boardPred[t]  : vết của trạm lên chuyến t tại thời điểm lên.
 *
 * Tuỳ chọn:
 *   ledger != null    : chỉ dùng đoạn còn ghế trống (seat-aware routing).
 *   excludedTrips      : không dùng các chuyến này (để sinh phương án thay thế).
 * Trạm đóng (Stop.closedAt(t)): không lên/xuống/đi bộ tới trạm đó ở thời điểm t, nhưng xe vẫn chạy ngang qua.
 */
public class CsaRouter {
    private final Network net;
    /** Số connection đã xét ở lần route gần nhất (để đo hiệu năng). */
    public long lastScanned;

    public CsaRouter(Network net) { this.net = net; }

    /**
     * Vết truy ngược, tạo thành một danh sách liên kết (linked list) bất biến:
     * mỗi Pred trỏ về Pred trước đó, đi ngược từ đích về điểm xuất phát.
     * Nhiều nhánh có thể dùng chung phần đuôi, nên không phải sao chép cả hành trình mỗi lần cập nhật.
     */
    private static final class Pred {
        final Leg leg;      // chặng dẫn tới trạng thái này (null = điểm xuất phát)
        final Pred prev;    // vết trước đó
        Pred(Leg leg, Pred prev) { this.leg = leg; this.prev = prev; }
    }

    private static final Pred ORIGIN = new Pred(null, null);

    public Itinerary route(Request r, SeatLedger ledger, Set<Integer> excludedTrips) {
        return route(r.origin, r.dest, r.earliestDep, ledger, excludedTrips);
    }

    /**
     * @param startTime thời điểm khách có mặt ở origin và sẵn sàng lên xe.
     * @return hành trình đến dest sớm nhất (có ít nhất một chặng xe buýt), hoặc null.
     */
    public Itinerary route(int origin, int dest, int startTime, SeatLedger ledger, Set<Integer> excludedTrips) {
        lastScanned = 0;
        if (origin == dest) return null;
        // Lưu ý: không chặn khi origin đang đóng — khách vẫn có thể đi bộ ra trạm khác;
        // việc lên xe tại trạm đóng đã bị chặn trong vòng quét (canBoard).

        int nStops = net.stops.size(), nTrips = net.trips.size();
        int[] ready = new int[nStops];
        Arrays.fill(ready, Integer.MAX_VALUE);
        Pred[] readyPred = new Pred[nStops];
        Connection[] boardConn = new Connection[nTrips];
        Pred[] boardPred = new Pred[nTrips];

        int bestArr = Integer.MAX_VALUE;
        Pred bestPred = null;

        // Khởi tạo: có mặt ở origin lúc startTime, và có thể đi bộ ngay sang các trạm lân cận.
        // (Hành trình chỉ toàn đi bộ không được tính là kết quả — bài toán là đi xe buýt.)
        ready[origin] = startTime;
        readyPred[origin] = ORIGIN;
        for (Footpath f : net.footpathsFrom.get(origin)) {
            int t = startTime + f.seconds;
            if (f.to == dest || net.stop(f.to).closedAt(t)) continue;
            if (t < ready[f.to]) {
                ready[f.to] = t;
                readyPred[f.to] = new Pred(Leg.walk(origin, f.to, f.seconds), ORIGIN);
            }
        }

        for (Connection c : net.connections()) {
            if (c.dep() < startTime) continue;           // xe chạy trước khi khách sẵn sàng
            if (c.dep() >= bestArr) break;                // mọi connection sau đều không cải thiện được nữa
            lastScanned++;
            Trip trip = c.trip;
            if (excludedTrips != null && excludedTrips.contains(trip.id)) continue;

            boolean seatOk = ledger == null || ledger.hasSeat(trip, c.segIdx);
            boolean onTrip = boardConn[trip.id] != null;

            if (onTrip && !seatOk) {
                // Đoạn này hết ghế: không thể ngồi tiếp qua đoạn này -> coi như đã rời chuyến.
                boardConn[trip.id] = null;
                onTrip = false;
            }
            if (!onTrip) {
                int from = c.from();
                boolean canBoard = seatOk && ready[from] <= c.dep() && !net.stop(from).closedAt(c.dep());
                if (!canBoard) continue;
                boardConn[trip.id] = c;
                boardPred[trip.id] = readyPred[from];
            }

            // Đang ở trên chuyến và đi qua connection c -> có thể xuống tại c.to lúc c.arr.
            int to = c.to();
            int arr = c.arr();
            if (net.stop(to).closedAt(arr)) continue;     // không được xuống ở trạm đang đóng
            Connection b = boardConn[trip.id];
            Pred afterRide = new Pred(Leg.ride(trip, b.segIdx, c.segIdx + 1), boardPred[trip.id]);

            if (to == dest && arr < bestArr) { bestArr = arr; bestPred = afterRide; }

            int readyHere = arr + net.minTransfer;
            if (readyHere < ready[to]) { ready[to] = readyHere; readyPred[to] = afterRide; }

            for (Footpath f : net.footpathsFrom.get(to)) {
                if (f.to == dest) {
                    int t = arr + f.seconds;
                    if (t < bestArr && !net.stop(dest).closedAt(t)) {
                        bestArr = t;
                        bestPred = new Pred(Leg.walk(to, f.to, f.seconds), afterRide);
                    }
                } else {
                    int t = arr + net.minTransfer + f.seconds;
                    if (t < ready[f.to] && !net.stop(f.to).closedAt(t)) {
                        ready[f.to] = t;
                        readyPred[f.to] = new Pred(Leg.walk(to, f.to, f.seconds), afterRide);
                    }
                }
            }
        }

        if (bestPred == null) return null;
        return buildItinerary(bestPred);
    }

    /** Đi ngược chuỗi Pred (từ đích về gốc), đẩy vào stack rồi pop ra để có thứ tự xuôi. */
    private Itinerary buildItinerary(Pred last) {
        ArrayStack<Leg> stack = new ArrayStack<>();
        for (Pred p = last; p != null && p.leg != null; p = p.prev) stack.push(p.leg);
        List<Leg> legs = new ArrayList<>();
        while (!stack.isEmpty()) legs.add(stack.pop());
        return new Itinerary(legs);
    }
}
