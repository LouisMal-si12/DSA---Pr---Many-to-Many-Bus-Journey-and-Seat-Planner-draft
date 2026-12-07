package com.busplanner.gen;

import com.busplanner.ds.ArrayStack;
import com.busplanner.ds.LinkedQueue;
import com.busplanner.ds.UnionFind;
import com.busplanner.model.CityMap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Các thuật toán trên đồ thị ô đường của bản đồ:
 *   - Union-Find: tìm thành phần liên thông lớn nhất và xoá các mảnh đường bị cô lập.
 *   - BFS: đường ngắn nhất (theo số ô) giữa hai ô đường — dùng để vạch lộ trình xe buýt.
 * Đồ thị ngầm (implicit graph): đỉnh = ô có đường, cạnh = hai ô kề nhau có lối nối (CityMap.connected).
 */
public final class RoadGraph {
    private RoadGraph() {}

    /**
     * Giữ lại thành phần liên thông lớn nhất, xoá (đặt mask = 0) mọi ô đường khác.
     * @return số ô đường còn lại.
     */
    public static int keepLargestComponent(CityMap map) {
        int n = map.width * map.height;
        UnionFind uf = new UnionFind(n);
        for (int y = 0; y < map.height; y++)
            for (int x = 0; x < map.width; x++) {
                if (!map.isRoad(x, y)) continue;
                if (map.connected(x, y, 1)) uf.union(map.idx(x, y), map.idx(x + 1, y)); // Đông
                if (map.connected(x, y, 2)) uf.union(map.idx(x, y), map.idx(x, y + 1)); // Nam
            }
        int bestRoot = -1, bestSize = 0;
        for (int c = 0; c < n; c++) {
            if (map.roadMask[c] == 0) continue;
            int s = uf.componentSize(c);
            if (s > bestSize) { bestSize = s; bestRoot = uf.find(c); }
        }
        for (int c = 0; c < n; c++)
            if (map.roadMask[c] != 0 && uf.find(c) != bestRoot) map.roadMask[c] = 0;
        return bestSize;
    }

    /** Kiểm tra mọi ô đường nằm trong cùng một thành phần (BFS từ một ô bất kỳ). */
    public static boolean isConnected(CityMap map) {
        int start = -1;
        for (int c = 0; c < map.roadMask.length; c++) if (map.roadMask[c] != 0) { start = c; break; }
        if (start < 0) return false;
        int[] dist = bfsDistances(map, start);
        for (int c = 0; c < map.roadMask.length; c++) if (map.roadMask[c] != 0 && dist[c] < 0) return false;
        return true;
    }

    /** BFS từ ô start; dist[c] = số bước tới c, -1 nếu không tới được. */
    public static int[] bfsDistances(CityMap map, int start) {
        int[] dist = new int[map.width * map.height];
        Arrays.fill(dist, -1);
        LinkedQueue<Integer> q = new LinkedQueue<>();
        dist[start] = 0;
        q.enqueue(start);
        while (!q.isEmpty()) {
            int c = q.dequeue();
            int x = c % map.width, y = c / map.width;
            for (int d = 0; d < 4; d++) {
                if (!map.connected(x, y, d)) continue;
                int nc = map.idx(x + CityMap.DX[d], y + CityMap.DY[d]);
                if (dist[nc] >= 0) continue;
                dist[nc] = dist[c] + 1;
                q.enqueue(nc);
            }
        }
        return dist;
    }

    /** Đường ngắn nhất (danh sách ô, gồm cả 2 đầu) theo BFS, hoặc null nếu không có. */
    public static List<Integer> bfsPath(CityMap map, int from, int to) {
        int n = map.width * map.height;
        int[] parent = new int[n];
        Arrays.fill(parent, -2);
        LinkedQueue<Integer> q = new LinkedQueue<>();
        parent[from] = -1;
        q.enqueue(from);
        while (!q.isEmpty()) {
            int c = q.dequeue();
            if (c == to) break;
            int x = c % map.width, y = c / map.width;
            for (int d = 0; d < 4; d++) {
                if (!map.connected(x, y, d)) continue;
                int nc = map.idx(x + CityMap.DX[d], y + CityMap.DY[d]);
                if (parent[nc] != -2) continue;
                parent[nc] = c;
                q.enqueue(nc);
            }
        }
        if (parent[to] == -2) return null;
        ArrayStack<Integer> st = new ArrayStack<>();
        for (int c = to; c != -1; c = parent[c]) st.push(c);
        List<Integer> path = new ArrayList<>();
        while (!st.isEmpty()) path.add(st.pop());
        return path;
    }
}
