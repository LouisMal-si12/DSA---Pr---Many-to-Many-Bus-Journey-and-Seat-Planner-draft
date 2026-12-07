package com.busplanner.seats;

import com.busplanner.model.Trip;

/**
 * Sổ ghế: đếm số ghế đã giữ trên từng đoạn của từng chuyến.
 * Đoạn được đánh chỉ số theo Trip: hành khách lên ở boardIdx, xuống ở alightIdx
 * chiếm các đoạn boardIdx .. alightIdx-1.
 * Có hai cài đặt: ArraySeatLedger (mảng, O(L)) và SegmentTreeSeatLedger (cây phân đoạn, O(log L)).
 */
public interface SeatLedger {
    /** Số ghế đang bị chiếm trên đoạn segIdx của chuyến trip. */
    int occupied(Trip trip, int segIdx);

    /** Số ghế lớn nhất đang bị chiếm trên các đoạn [fromSeg, toSeg] (bao gồm hai đầu). */
    int maxOccupied(Trip trip, int fromSeg, int toSeg);

    /** Cộng delta (+1 giữ ghế, -1 trả ghế) vào mọi đoạn [fromSeg, toSeg]. */
    void add(Trip trip, int fromSeg, int toSeg, int delta);

    /** Đoạn segIdx còn ít nhất một ghế trống? */
    default boolean hasSeat(Trip trip, int segIdx) {
        return occupied(trip, segIdx) < trip.capacity;
    }

    /** Có thể giữ ghế cho chặng lên ở boardIdx, xuống ở alightIdx không? */
    default boolean canRide(Trip trip, int boardIdx, int alightIdx) {
        return maxOccupied(trip, boardIdx, alightIdx - 1) < trip.capacity;
    }

    String name();
}
