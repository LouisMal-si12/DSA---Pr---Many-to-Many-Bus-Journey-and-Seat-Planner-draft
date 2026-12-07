package com.busplanner.gen;

import com.busplanner.ds.MinHeap;
import com.busplanner.model.CityMap;
import com.busplanner.model.Network;

import java.util.Arrays;

/**
 * A* tìm đường ĐI BỘ ngắn nhất giữa hai ô trên bản đồ.
 * Người đi bộ đi được mọi ô (4 hướng), nhưng chi phí khác nhau:
 *   - ô đường: 1.0 (vỉa hè)
 *   - ô khối nhà: 1.6 (phải đi vòng qua hẻm, chậm hơn)
 * Heuristic h = khoảng cách Manhattan × 1.0 (chi phí nhỏ nhất của một bước),
 * không bao giờ đánh giá quá chi phí thật => admissible => A* cho kết quả tối ưu.
 * f(n) = g(n) + h(n); luôn mở rộng nút có f nhỏ nhất bằng min-heap.
 */
public class AStarWalker {
    public static final double ROAD_COST = 1.0, BLOCK_COST = 1.6;
    public static final double WALK_SPEED_MPS = 1.2;

    private final CityMap map;
    /** Số nút đã lấy ra khỏi heap ở lần tìm gần nhất (để so sánh A* với Dijkstra). */
    public int lastExpanded;

    public AStarWalker(CityMap map) { this.map = map; }

    private static final class Node {
        final int cell;
        final double f, g;
        Node(int cell, double g, double f) { this.cell = cell; this.g = g; this.f = f; }
    }

    private double stepCost(int cell) { return map.roadMask[cell] != 0 ? ROAD_COST : BLOCK_COST; }

    /** @param useHeuristic false => chạy như Dijkstra (h = 0) để so sánh số nút mở rộng. */
    public double cost(int fromCell, int toCell, boolean useHeuristic) {
        int n = map.width * map.height;
        double[] g = new double[n];
        Arrays.fill(g, Double.MAX_VALUE);
        boolean[] closed = new boolean[n];
        MinHeap<Node> open = new MinHeap<>((a, b) -> Double.compare(a.f, b.f));
        int tx = toCell % map.width, ty = toCell / map.width;
        g[fromCell] = 0;
        open.add(new Node(fromCell, 0, h(fromCell, tx, ty, useHeuristic)));
        lastExpanded = 0;
        while (!open.isEmpty()) {
            Node cur = open.poll();
            if (closed[cur.cell]) continue;              // bản ghi cũ (đã có đường tốt hơn)
            closed[cur.cell] = true;
            lastExpanded++;
            if (cur.cell == toCell) return cur.g;
            int x = cur.cell % map.width, y = cur.cell / map.width;
            for (int d = 0; d < 4; d++) {
                int nx = x + CityMap.DX[d], ny = y + CityMap.DY[d];
                if (!map.inside(nx, ny)) continue;
                int nc = map.idx(nx, ny);
                if (closed[nc]) continue;
                // chi phí bước = trung bình của ô rời và ô tới (đi nửa ô này, nửa ô kia)
                double ng = cur.g + (stepCost(cur.cell) + stepCost(nc)) / 2;
                if (ng < g[nc]) {
                    g[nc] = ng;
                    open.add(new Node(nc, ng, ng + h(nc, tx, ty, useHeuristic)));
                }
            }
        }
        return Double.POSITIVE_INFINITY;
    }

    private double h(int cell, int tx, int ty, boolean use) {
        if (!use) return 0;
        int x = cell % map.width, y = cell / map.width;
        return (Math.abs(x - tx) + Math.abs(y - ty)) * ROAD_COST;
    }

    /** Thời gian đi bộ (giây) giữa hai ô. */
    public int walkSeconds(int fromCell, int toCell) {
        double c = cost(fromCell, toCell, true);
        return (int) Math.round(c * Network.CELL_METERS / WALK_SPEED_MPS);
    }
}
