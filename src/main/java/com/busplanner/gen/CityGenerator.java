package com.busplanner.gen;

import com.busplanner.model.CityMap;
import com.busplanner.model.Network;

import java.util.*;

/**
 * Sinh toàn bộ một thành phố: bản đồ (WFC) -> trạm -> tuyến -> lịch chạy -> đường đi bộ.
 * Mọi bước dùng chung một Random có seed cố định => cùng seed luôn ra cùng thành phố (reproducible).
 *
 * Pipeline:
 *   1. WFC sinh lưới ô đường; Union-Find giữ thành phần liên thông lớn nhất.
 *   2. Đặt trạm trên ô đường, ưu tiên giao lộ, cách nhau >= minStopSpacing ô.
 *   3. Vạch tuyến: chọn hai trạm đầu cuối xa nhau, BFS tìm đường ngắn nhất (đa số tuyến đi qua
 *      trạm trung tâm "hub" để tạo điểm chuyển tuyến như mạng xe buýt thật). Trạm nằm trên đường đi
 *      thuộc tuyến đó. Lặp tới khi đủ số trạm được phục vụ và đủ số tuyến.
 *   4. Bỏ các trạm không có tuyến nào đi qua, đánh số lại.
 *   5. Lịch chạy hai chiều cho mỗi tuyến: tần suất, tốc độ thay đổi theo giờ cao điểm, thời gian dừng.
 *   6. A* tính thời gian đi bộ giữa các cặp trạm gần nhau.
 */
public class CityGenerator {
    public final GenParams p;
    public int attemptsUsed;
    /** Thống kê lý do phải sinh lại (để báo cáo / debug): WFC thất bại, quá thưa, thiếu trạm, không vạch đủ tuyến. */
    public int failWfc, failSparse, failStops, failLines;
    public final WfcGenerator wfc = new WfcGenerator();

    public CityGenerator(GenParams p) { this.p = p; }

    /** Kết quả trung gian: một tuyến = danh sách ô đường đi + danh sách trạm (theo ô) dọc đường. */
    private static final class LinePlan {
        final String name;
        final List<Integer> pathCells;
        final List<Integer> stopCells = new ArrayList<>();
        final List<Integer> cellOffsets = new ArrayList<>(); // vị trí của mỗi trạm trong pathCells
        LinePlan(String name, List<Integer> pathCells) { this.name = name; this.pathCells = pathCells; }
    }

    public Network generate() {
        int size = p.gridSize();
        for (int attempt = 0; attempt < 60; attempt++) {
            attemptsUsed = attempt + 1;
            Random rng = new Random(p.seed * 1_000_003L + attempt);
            CityMap map = wfc.generate(size, size, rng);
            if (map == null) { failWfc++; continue; }
            int roads = RoadGraph.keepLargestComponent(map);
            if (roads < size * size * 0.25) { failSparse++; continue; }   // thành phố quá thưa

            List<Integer> stopCells = placeStops(map, rng);
            if (stopCells.size() < p.targetStops) { failStops++; continue; }

            List<LinePlan> lines = planLines(map, stopCells, rng);
            if (lines == null) { failLines++; continue; }

            return buildNetwork(map, lines, rng);
        }
        throw new IllegalStateException("Không sinh được thành phố đủ " + p.targetStops
                + " trạm sau 60 lần thử; hãy giảm targetStops hoặc minStopSpacing");
    }

    // ---------------------------------------------------------------- 2. Đặt trạm
    private List<Integer> placeStops(CityMap map, Random rng) {
        List<Integer> junctions = new ArrayList<>(), others = new ArrayList<>();
        for (int y = 0; y < map.height; y++)
            for (int x = 0; x < map.width; x++) {
                if (!map.isRoad(x, y)) continue;
                (map.degree(x, y) >= 3 ? junctions : others).add(map.idx(x, y));
            }
        Collections.shuffle(junctions, rng);
        Collections.shuffle(others, rng);
        List<Integer> order = new ArrayList<>(junctions);
        order.addAll(others);

        List<Integer> chosen = new ArrayList<>();
        for (int c : order) {
            int x = c % map.width, y = c / map.width;
            boolean farEnough = true;
            for (int s : chosen) {
                int sx = s % map.width, sy = s / map.width;
                if (Math.abs(sx - x) + Math.abs(sy - y) < p.minStopSpacing) { farEnough = false; break; }
            }
            if (farEnough) chosen.add(c);
        }
        return chosen;
    }

    // ---------------------------------------------------------------- 3. Vạch tuyến
    private List<LinePlan> planLines(CityMap map, List<Integer> stopCells, Random rng) {
        Set<Integer> stopSet = new HashSet<>(stopCells);
        int hub = nearestTo(map, stopCells, map.width / 2, map.height / 2);
        Set<Integer> covered = new HashSet<>();
        List<LinePlan> lines = new ArrayList<>();
        int failures = 0;

        int maxLines = p.maxLinesEffective();
        while (lines.size() < maxLines && (covered.size() < p.targetStops || lines.size() < p.minLines)) {
            if (failures > 300) return null;
            // Trạm đầu: ưu tiên trạm chưa được phục vụ, xa hub (tuyến hướng tâm).
            List<Integer> pool = new ArrayList<>();
            for (int s : stopCells) if (!covered.contains(s)) pool.add(s);
            if (pool.isEmpty()) pool = new ArrayList<>(stopCells);
            int a = pickFar(map, pool, hub, rng);
            // Trạm cuối: xa trạm đầu, ưu tiên chưa được phục vụ.
            int b = pickFar(map, pool.size() > 1 ? pool : stopCells, a, rng);
            if (a == b) { failures++; continue; }

            boolean viaHub = lines.size() % 3 != 2 && a != hub && b != hub;
            List<Integer> path;
            if (viaHub) {
                List<Integer> p1 = RoadGraph.bfsPath(map, a, hub), p2 = RoadGraph.bfsPath(map, hub, b);
                if (p1 == null || p2 == null) { failures++; continue; }
                path = new ArrayList<>(p1);
                path.addAll(p2.subList(1, p2.size()));
                path = removeLoops(path);
            } else {
                path = RoadGraph.bfsPath(map, a, b);
                if (path == null) { failures++; continue; }
            }

            LinePlan lp = new LinePlan("L" + (lines.size() + 1), path);
            for (int i = 0; i < path.size(); i++)
                if (stopSet.contains(path.get(i))) { lp.stopCells.add(path.get(i)); lp.cellOffsets.add(i); }

            int newlyCovered = 0;
            for (int s : lp.stopCells) if (!covered.contains(s)) newlyCovered++;
            if (lp.stopCells.size() < 5 || newlyCovered < 2) { failures++; continue; }
            covered.addAll(lp.stopCells);
            lines.add(lp);
        }
        if (covered.size() < p.targetStops || lines.size() < p.minLines) return null;
        return lines;
    }

    /** Xoá vòng lặp trong đường đi: nếu một ô xuất hiện hai lần thì cắt bỏ đoạn giữa hai lần đó. */
    static List<Integer> removeLoops(List<Integer> path) {
        List<Integer> out = new ArrayList<>();
        Map<Integer, Integer> pos = new HashMap<>();
        for (int c : path) {
            Integer seen = pos.get(c);
            if (seen != null) {
                for (int i = out.size() - 1; i > seen; i--) pos.remove(out.remove(i));
            } else {
                pos.put(c, out.size());
                out.add(c);
            }
        }
        return out;
    }

    private int nearestTo(CityMap map, List<Integer> cells, int x, int y) {
        int best = cells.get(0), bestD = Integer.MAX_VALUE;
        for (int c : cells) {
            int d = Math.abs(c % map.width - x) + Math.abs(c / map.width - y);
            if (d < bestD) { bestD = d; best = c; }
        }
        return best;
    }

    /** Chọn ngẫu nhiên một ô trong nhóm 25% xa `from` nhất (theo Manhattan). */
    private int pickFar(CityMap map, List<Integer> pool, int from, Random rng) {
        List<Integer> sorted = new ArrayList<>(pool);
        int fx = from % map.width, fy = from / map.width;
        sorted.sort(Comparator.comparingInt((Integer c) -> -(Math.abs(c % map.width - fx) + Math.abs(c / map.width - fy))));
        int top = Math.max(1, sorted.size() / 4);
        return sorted.get(rng.nextInt(top));
    }

    // ---------------------------------------------------------------- 4–6. Dựng Network
    private Network buildNetwork(CityMap map, List<LinePlan> lines, Random rng) {
        Network net = new Network();
        net.map = map;
        net.minTransfer = p.minTransferSec;

        // 4. Đánh số lại chỉ những trạm có tuyến đi qua, theo thứ tự quét bản đồ (trên xuống, trái sang).
        TreeSet<Integer> served = new TreeSet<>();
        for (LinePlan lp : lines) served.addAll(lp.stopCells);
        Map<Integer, Integer> cellToStop = new HashMap<>();
        for (int c : served) {
            int id = net.stops.size();
            net.addStop(String.format("S%02d", id + 1), c % map.width, c / map.width);
            cellToStop.put(c, id);
        }

        // 5. Lịch chạy
        for (LinePlan lp : lines) {
            int[] pathArr = new int[lp.pathCells.size()];
            for (int i = 0; i < pathArr.length; i++) pathArr[i] = lp.pathCells.get(i);
            net.linePaths.put(lp.name, pathArr);

            int k = lp.stopCells.size();
            int[] stopIds = new int[k];
            int[] gapCells = new int[k - 1];      // số ô đường giữa trạm i và i+1
            for (int i = 0; i < k; i++) stopIds[i] = cellToStop.get(lp.stopCells.get(i));
            for (int i = 0; i + 1 < k; i++) gapCells[i] = lp.cellOffsets.get(i + 1) - lp.cellOffsets.get(i);
            addTrips(net, lp.name, ">", stopIds, gapCells, rng);
            addTrips(net, lp.name, "<", reverse(stopIds), reverse(gapCells), rng);
        }

        // 6. Đường đi bộ (A*) giữa các trạm gần nhau, cả hai chiều.
        AStarWalker walker = new AStarWalker(map);
        double radiusCells = p.walkRadiusMeters / (double) Network.CELL_METERS;
        for (int i = 0; i < net.stops.size(); i++)
            for (int j = i + 1; j < net.stops.size(); j++) {
                var a = net.stop(i);
                var b = net.stop(j);
                if (Math.hypot(a.x - b.x, a.y - b.y) > radiusCells) continue;
                int sec = walker.walkSeconds(map.idx(a.x, a.y), map.idx(b.x, b.y));
                net.addFootpath(i, j, sec);
                net.addFootpath(j, i, sec);
            }

        net.rebuildConnections();
        return net;
    }

    private void addTrips(Network net, String line, String dir, int[] stopIds, int[] gapCells, Random rng) {
        int offset = rng.nextInt(p.headwayPeakSec);
        int t0 = p.serviceStart + offset;
        int n = stopIds.length;
        while (t0 < p.serviceEnd) {
            int[] arr = new int[n], dep = new int[n];
            int t = t0;
            for (int i = 0; i < n; i++) {
                arr[i] = t;
                dep[i] = (i == 0 || i == n - 1) ? t : t + p.dwellSec;
                if (i + 1 < n) {
                    boolean peak = dep[i] >= p.peakStart && dep[i] < p.peakEnd;
                    double speedMps = (peak ? p.speedPeakKmh : p.speedOffPeakKmh) / 3.6;
                    t = dep[i] + (int) Math.round(gapCells[i] * Network.CELL_METERS / speedMps);
                }
            }
            String name = line + dir + com.busplanner.model.Time.fmt(t0);
            net.addTrip(name, line, p.capacity, stopIds, arr, dep);
            boolean peak = t0 >= p.peakStart && t0 < p.peakEnd;
            t0 += peak ? p.headwayPeakSec : p.headwayOffPeakSec;
        }
    }

    private static int[] reverse(int[] a) {
        int[] r = new int[a.length];
        for (int i = 0; i < a.length; i++) r[i] = a[a.length - 1 - i];
        return r;
    }
}
