package com.busplanner.seats;

import com.busplanner.model.Trip;

import java.util.HashMap;
import java.util.Map;

/**
 * Sổ ghế bản đơn giản: mỗi chuyến một mảng occ[] độ dài = số đoạn.
 * maxOccupied và add duyệt từng phần tử nên tốn O(L) với L = số đoạn của chặng.
 * Mảng được tạo lười (lazily) khi chuyến được dùng lần đầu.
 */
public class ArraySeatLedger implements SeatLedger {
    private final Map<Integer, int[]> occ = new HashMap<>();

    private int[] arrayOf(Trip trip) {
        return occ.computeIfAbsent(trip.id, k -> new int[trip.segmentCount()]);
    }

    @Override public int occupied(Trip trip, int segIdx) {
        int[] a = occ.get(trip.id);
        return a == null ? 0 : a[segIdx];
    }

    @Override public int maxOccupied(Trip trip, int fromSeg, int toSeg) {
        int[] a = occ.get(trip.id);
        if (a == null) return 0;
        int m = a[fromSeg];                  // không khởi tạo bằng 0: phải trả đúng max thật của đoạn
        for (int i = fromSeg + 1; i <= toSeg; i++) m = Math.max(m, a[i]);
        return m;
    }

    @Override public void add(Trip trip, int fromSeg, int toSeg, int delta) {
        int[] a = arrayOf(trip);
        for (int i = fromSeg; i <= toSeg; i++) a[i] += delta;
    }

    @Override public String name() { return "Array"; }
}
