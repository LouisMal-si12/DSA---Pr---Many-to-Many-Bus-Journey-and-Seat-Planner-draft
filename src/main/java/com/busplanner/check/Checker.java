package com.busplanner.check;

import com.busplanner.model.*;

import java.util.*;

/**
 * Bộ kiểm tra ĐỘC LẬP: không dùng CSA, không dùng SeatLedger, tự tính lại mọi thứ từ dữ liệu gốc.
 * Nếu solver có lỗi, checker phải bắt được. Trả về danh sách vi phạm (rỗng = hợp lệ).
 *
 * Kiểm tra:
 *   1. Hành trình bắt đầu ở origin, kết thúc ở dest, các chặng nối tiếp nhau đúng trạm.
 *   2. Chặng đầu tiên không khởi hành trước earliestDep.
 *   3. Thời gian chuyển tuyến: cùng trạm cần >= minTransfer; đi bộ cần minTransfer + walk (hoặc walk nếu chưa đi xe).
 *   4. Đi bộ chỉ được dùng trên footpath có thật, đúng thời gian.
 *   5. Không lên/xuống/đi bộ ở trạm đang đóng.
 *   6. Số khách trên mỗi đoạn của mỗi chuyến <= sức chứa.
 *   7. Mỗi yêu cầu có tối đa một booking.
 */
public final class Checker {
    private Checker() {}

    public static List<String> check(Network net, Collection<Booking> bookings) {
        List<String> errors = new ArrayList<>();
        Set<Integer> seenRequests = new HashSet<>();
        // Đếm ghế lại từ đầu: key = tripId, value = mảng đếm theo đoạn.
        Map<Integer, int[]> load = new HashMap<>();

        for (Booking b : bookings) {
            Request r = b.request;
            if (!seenRequests.add(r.id)) errors.add(r.name + ": có nhiều hơn một booking");
            if (!b.isServed()) {
                if (b.reason == null) errors.add(r.name + ": unserved nhưng thiếu reason code");
                continue;
            }
            List<Leg> legs = b.itinerary.legs;
            if (legs.isEmpty()) { errors.add(r.name + ": hành trình rỗng"); continue; }

            int pos = r.origin;
            int time = r.earliestDep;     // thời điểm sớm nhất có thể làm việc tiếp theo
            boolean riddenYet = false;
            boolean lastWasRide = false;

            for (Leg l : legs) {
                if (l.fromStop() != pos)
                    errors.add(r.name + ": chặng " + l + " bắt đầu ở trạm " + l.fromStop() + " nhưng khách đang ở " + pos);
                if (l.isRide()) {
                    Trip t = l.trip;
                    if (l.boardIdx < 0 || l.alightIdx >= t.stopCount() || l.boardIdx >= l.alightIdx)
                        errors.add(r.name + ": chỉ số lên/xuống sai trên " + t.name);
                    if (net.stop(t.stops[l.boardIdx]).closedAt(t.dep[l.boardIdx]))
                        errors.add(r.name + ": lên xe ở trạm " + net.stop(t.stops[l.boardIdx]).name + " khi trạm đang đóng");
                    if (net.stop(t.stops[l.alightIdx]).closedAt(t.arr[l.alightIdx]))
                        errors.add(r.name + ": xuống xe ở trạm " + net.stop(t.stops[l.alightIdx]).name + " khi trạm đang đóng");
                    int need = time + (lastWasRide ? net.minTransfer : 0);
                    if (t.dep[l.boardIdx] < need)
                        errors.add(r.name + ": lên " + t.name + " lúc " + Time.fmt(t.dep[l.boardIdx])
                                + " nhưng sớm nhất chỉ có mặt lúc " + Time.fmt(need));
                    int[] arr = load.computeIfAbsent(t.id, k -> new int[t.segmentCount()]);
                    for (int s = l.boardIdx; s < l.alightIdx; s++) arr[s]++;
                    time = t.arr[l.alightIdx];
                    pos = t.stops[l.alightIdx];
                    riddenYet = true;
                    lastWasRide = true;
                } else {
                    int w = net.walkSeconds(l.walkFrom, l.walkTo);
                    if (w < 0) errors.add(r.name + ": đi bộ " + l.walkFrom + "->" + l.walkTo + " không có footpath");
                    else if (w != l.walkSeconds) errors.add(r.name + ": thời gian đi bộ sai");
                    if (net.stop(l.walkTo).closedAt(time + l.walkSeconds))
                        errors.add(r.name + ": đi bộ tới trạm " + net.stop(l.walkTo).name + " khi trạm đang đóng");
                    boolean isLastLeg = l == legs.get(legs.size() - 1);
                    // Sau khi xuống xe, đi bộ sang chuyến khác cần thêm minTransfer; đi bộ tới đích thì không.
                    time += l.walkSeconds + (riddenYet && lastWasRide && !isLastLeg ? net.minTransfer : 0);
                    pos = l.walkTo;
                    lastWasRide = false;
                }
            }
            if (pos != r.dest) errors.add(r.name + ": kết thúc ở trạm " + pos + " thay vì " + r.dest);
            if (!riddenYet) errors.add(r.name + ": hành trình không có chặng xe buýt nào");
        }

        for (Map.Entry<Integer, int[]> e : load.entrySet()) {
            Trip t = net.trips.get(e.getKey());
            int[] a = e.getValue();
            for (int s = 0; s < a.length; s++)
                if (a[s] > t.capacity)
                    errors.add(t.name + ": đoạn " + s + " có " + a[s] + " khách > sức chứa " + t.capacity);
        }
        return errors;
    }
}
