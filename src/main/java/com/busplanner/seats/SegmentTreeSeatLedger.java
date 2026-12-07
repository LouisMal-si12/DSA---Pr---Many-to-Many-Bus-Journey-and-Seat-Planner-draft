package com.busplanner.seats;

import com.busplanner.ds.SegmentTree;
import com.busplanner.model.Trip;

import java.util.HashMap;
import java.util.Map;

/**
 * Sổ ghế bản nâng cao: mỗi chuyến một SegmentTree (range add + range max), mọi thao tác O(log L).
 * Có lợi khi chuyến có rất nhiều trạm và có rất nhiều truy vấn; với chuyến ngắn, bản mảng có thể nhanh hơn
 * vì hằng số nhỏ — đây chính là điều benchmark cần cho thấy.
 */
public class SegmentTreeSeatLedger implements SeatLedger {
    private final Map<Integer, SegmentTree> trees = new HashMap<>();

    private SegmentTree treeOf(Trip trip) {
        return trees.computeIfAbsent(trip.id, k -> new SegmentTree(trip.segmentCount()));
    }

    @Override public int occupied(Trip trip, int segIdx) {
        SegmentTree t = trees.get(trip.id);
        return t == null ? 0 : t.get(segIdx);
    }

    @Override public int maxOccupied(Trip trip, int fromSeg, int toSeg) {
        SegmentTree t = trees.get(trip.id);
        return t == null ? 0 : t.rangeMax(fromSeg, toSeg);
    }

    @Override public void add(Trip trip, int fromSeg, int toSeg, int delta) {
        treeOf(trip).rangeAdd(fromSeg, toSeg, delta);
    }

    @Override public String name() { return "SegmentTree"; }
}
