package com.busplanner.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Toàn bộ dữ liệu mạng lưới: trạm, chuyến, đường đi bộ, và danh sách connection đã sắp xếp cho CSA.
 * Lưu ý: dữ liệu bản đồ lưới (nếu có) nằm trong `map` (có thể null với kịch bản viết tay).
 */
public final class Network {
    public static final int CELL_METERS = 100;

    public final List<Stop> stops = new ArrayList<>();
    public final List<Trip> trips = new ArrayList<>();
    /** footpathsFrom.get(s) = danh sách đường đi bộ xuất phát từ trạm s (danh sách kề). */
    public final List<List<Footpath>> footpathsFrom = new ArrayList<>();
    /** Thời gian chuyển tuyến tối thiểu (giây) khi xuống một chuyến rồi lên chuyến khác. */
    public int minTransfer = 120;
    /** Bản đồ lưới sinh bởi WFC (chỉ để vẽ GUI và tính đường đi bộ), có thể null. */
    public CityMap map;
    /** Lộ trình (dãy ô trên bản đồ) của từng tuyến theo chiều đi, để GUI vẽ; rỗng với kịch bản viết tay. */
    public final java.util.Map<String, int[]> linePaths = new java.util.LinkedHashMap<>();

    private List<Connection> connections = new ArrayList<>();

    public Stop addStop(String name, int x, int y) {
        Stop s = new Stop(stops.size(), name, x, y);
        stops.add(s);
        footpathsFrom.add(new ArrayList<>());
        return s;
    }

    public Trip addTrip(String name, String line, int capacity, int[] stopIds, int[] arr, int[] dep) {
        Trip t = new Trip(trips.size(), name, line, capacity, stopIds, arr, dep);
        trips.add(t);
        return t;
    }

    public void addFootpath(int a, int b, int seconds) {
        footpathsFrom.get(a).add(new Footpath(a, b, seconds));
    }

    public Stop stop(int id) { return stops.get(id); }

    public Stop stopByName(String name) {
        for (Stop s : stops) if (s.name.equals(name)) return s;
        throw new IllegalArgumentException("Không có trạm " + name);
    }

    public Trip tripByName(String name) {
        for (Trip t : trips) if (t.name.equals(name)) return t;
        throw new IllegalArgumentException("Không có chuyến " + name);
    }

    /** Thời gian đi bộ thuần từ a sang b nếu có footpath, ngược lại -1. */
    public int walkSeconds(int a, int b) {
        for (Footpath f : footpathsFrom.get(a)) if (f.to == b) return f.seconds;
        return -1;
    }

    /**
     * Tạo lại danh sách connection và sắp xếp theo giờ rời bến (dep) tăng dần.
     * Phải gọi lại sau khi thêm chuyến hoặc sau sự kiện trễ chuyến. O(C log C).
     * Khi dep bằng nhau, xếp theo (trip, segIdx) để các đoạn cùng chuyến giữ đúng thứ tự.
     */
    public void rebuildConnections() {
        List<Connection> list = new ArrayList<>();
        for (Trip t : trips)
            for (int i = 0; i < t.segmentCount(); i++) list.add(new Connection(t, i));
        list.sort(Comparator.comparingInt(Connection::dep)
                .thenComparingInt(Connection::arr)
                .thenComparingInt(c -> c.trip.id)
                .thenComparingInt(c -> c.segIdx));
        connections = list;
    }

    public List<Connection> connections() { return connections; }
}
