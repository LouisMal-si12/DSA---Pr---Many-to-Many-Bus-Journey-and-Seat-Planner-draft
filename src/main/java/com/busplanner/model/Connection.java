package com.busplanner.model;

/**
 * "Connection" = một đoạn chạy liền của một chuyến: rời trạm `from` lúc dep, đến trạm `to` lúc arr.
 * Đây là đơn vị cơ bản của Connection Scan Algorithm (CSA).
 * segIdx là chỉ số đoạn trong chuyến (from = trip.stops[segIdx], to = trip.stops[segIdx+1]).
 * dep/arr được đọc trực tiếp từ Trip nên khi chuyến bị trễ, chỉ cần sắp xếp lại danh sách.
 */
public final class Connection {
    public final Trip trip;
    public final int segIdx;

    public Connection(Trip trip, int segIdx) {
        this.trip = trip;
        this.segIdx = segIdx;
    }

    public int from() { return trip.stops[segIdx]; }
    public int to() { return trip.stops[segIdx + 1]; }
    public int dep() { return trip.dep[segIdx]; }
    public int arr() { return trip.arr[segIdx + 1]; }

    @Override public String toString() {
        return trip.name + "#" + segIdx + " " + from() + "->" + to() + " " + Time.fmt(dep()) + "-" + Time.fmt(arr());
    }
}
