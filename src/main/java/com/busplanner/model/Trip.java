package com.busplanner.model;

/**
 * Một chuyến xe cụ thể (ví dụ: tuyến L1 rời bến lúc 07:10).
 * stops[i] là trạm thứ i; arr[i]/dep[i] là giờ đến/giờ rời trạm đó (giây tính từ 00:00).
 * "Đoạn" (segment) i là quãng đường từ stops[i] đến stops[i+1]; chuyến có stops.length-1 đoạn.
 * Một hành khách lên ở trạm b, xuống ở trạm a (b < a) chiếm ghế trên các đoạn b, b+1, ..., a-1.
 */
public final class Trip {
    public final int id;
    public final String name;
    public final String line;
    public final int capacity;
    public final int[] stops;
    public final int[] arr;
    public final int[] dep;

    public Trip(int id, String name, String line, int capacity, int[] stops, int[] arr, int[] dep) {
        if (stops.length < 2 || stops.length != arr.length || stops.length != dep.length)
            throw new IllegalArgumentException("Trip " + name + ": mảng stops/arr/dep không hợp lệ");
        for (int i = 0; i < stops.length; i++) {
            if (dep[i] < arr[i]) throw new IllegalArgumentException("Trip " + name + ": dep < arr tại " + i);
            if (i > 0 && arr[i] < dep[i - 1]) throw new IllegalArgumentException("Trip " + name + ": thời gian đi lùi tại " + i);
        }
        this.id = id;
        this.name = name;
        this.line = line;
        this.capacity = capacity;
        this.stops = stops;
        this.arr = arr;
        this.dep = dep;
    }

    public int stopCount() { return stops.length; }
    public int segmentCount() { return stops.length - 1; }

    /** Vị trí đầu tiên của trạm stopId trên chuyến này, hoặc -1. */
    public int indexOf(int stopId) {
        for (int i = 0; i < stops.length; i++) if (stops[i] == stopId) return i;
        return -1;
    }

    /**
     * Sự kiện trễ chuyến: mọi thời điểm từ trạm fromIdx trở về sau bị lùi thêm `seconds` giây.
     * Trạm fromIdx: giờ đến không đổi nếu xe đã tới, nên ta lùi giờ rời (dep) của nó và cả arr/dep phía sau.
     */
    public void delayFrom(int fromIdx, int seconds) {
        for (int i = fromIdx; i < stops.length; i++) {
            if (i > fromIdx) arr[i] += seconds;
            dep[i] += seconds;
        }
    }

    @Override public String toString() { return name; }
}
