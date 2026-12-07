package com.busplanner.gen;

import com.busplanner.ds.ArrayStack;
import com.busplanner.ds.LinkedQueue;
import com.busplanner.model.CityMap;

import java.util.Random;

/**
 * Wave Function Collapse (WFC), chế độ "simple tiled" trên lưới W x H.
 *
 * TILE: có 16 loại ô, đánh số theo roadMask 0..15 (bit 1=Bắc, 2=Đông, 4=Nam, 8=Tây).
 *   0 = khối nhà (không có đường); 5 = đường dọc; 10 = đường ngang; 15 = ngã tư; 7, 11, 13, 14 = ngã ba;
 *   3, 6, 12, 9 = góc cua. Các ô cụt (1, 2, 4, 8) bị cấm để mạng đường không có ngõ cụt.
 *
 * RÀNG BUỘC KỀ (adjacency): hai ô cạnh nhau phải "khớp mép": ô trái có lối sang Đông
 *   khi và chỉ khi ô phải có lối sang Tây (tương tự Bắc/Nam). Ô ở biên không được có lối ra ngoài.
 *
 * WAVE: wave[c] là một bitset 16 bit, bit t = 1 nghĩa là ô c vẫn có thể là tile t.
 *
 * VÒNG LẶP:
 *   1. Observe: chọn ô chưa quyết định có entropy (độ bất định) nhỏ nhất.
 *   2. Collapse: chọn ngẫu nhiên một tile cho ô đó theo trọng số.
 *   3. Propagate: dùng hàng đợi (queue) lan truyền — loại khỏi ô hàng xóm các tile không còn khớp mép,
 *      nếu ô hàng xóm bị thu hẹp thì đưa nó vào hàng đợi để lan tiếp.
 *   4. Nếu một ô hết khả năng (wave = 0) => mâu thuẫn (contradiction) => quay lui (backtrack):
 *      lấy trạng thái đã lưu trên stack, cấm lựa chọn vừa thử, lan truyền lại.
 */
public class WfcGenerator {
    public static final int TILE_COUNT = 16;
    private static final int ALL = 0xFFFF;

    /** Trọng số xuất hiện của từng tile (0 = cấm). Có thể chỉnh để thay đổi "phong cách" thành phố. */
    public final double[] weights = new double[TILE_COUNT];

    /** tilesWithBit[d] = bitset các tile có lối theo hướng d (0=N,1=E,2=S,3=W). */
    private final int[] tilesWithBit = new int[4];

    public int maxBacktracks = 5000;

    // Thống kê để báo cáo
    public int lastBacktracks, lastCollapses, lastPropagations;

    public WfcGenerator() {
        weights[0] = 7.0;                                  // khối nhà
        weights[5] = 3.0; weights[10] = 3.0;               // đường thẳng
        weights[15] = 1.2;                                 // ngã tư
        weights[7] = 0.6; weights[11] = 0.6; weights[13] = 0.6; weights[14] = 0.6; // ngã ba
        weights[3] = 0.35; weights[6] = 0.35; weights[12] = 0.35; weights[9] = 0.35; // góc
        // 1, 2, 4, 8 (đường cụt) giữ trọng số 0 => bị cấm
        for (int d = 0; d < 4; d++)
            for (int t = 0; t < TILE_COUNT; t++)
                if ((t & CityMap.DIR_BIT[d]) != 0) tilesWithBit[d] |= 1 << t;
    }

    private int allowedTiles() {
        int mask = 0;
        for (int t = 0; t < TILE_COUNT; t++) if (weights[t] > 0) mask |= 1 << t;
        return mask;
    }

    /** Một bản ghi trên stack quay lui: trạng thái wave TRƯỚC khi collapse ô `cell` thành `tile`. */
    private static final class Decision {
        final int[] snapshot;
        final int cell, tile;
        Decision(int[] snapshot, int cell, int tile) { this.snapshot = snapshot; this.cell = cell; this.tile = tile; }
    }

    /** @return bản đồ đã collapse hoàn toàn, hoặc null nếu vượt quá số lần quay lui cho phép. */
    public CityMap generate(int width, int height, Random rng) {
        lastBacktracks = lastCollapses = lastPropagations = 0;
        int n = width * height;
        int[] wave = new int[n];
        int base = allowedTiles();
        for (int c = 0; c < n; c++) wave[c] = base;

        // Ràng buộc biên: ô ở biên không được có lối đi ra ngoài bản đồ.
        LinkedQueue<Integer> queue = new LinkedQueue<>();
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++) {
                int c = y * width + x, before = wave[c];
                if (y == 0) wave[c] &= ~tilesWithBit[0];
                if (x == width - 1) wave[c] &= ~tilesWithBit[1];
                if (y == height - 1) wave[c] &= ~tilesWithBit[2];
                if (x == 0) wave[c] &= ~tilesWithBit[3];
                if (wave[c] != before) queue.enqueue(c);
            }
        if (!propagate(wave, queue, width, height)) return null;

        ArrayStack<Decision> stack = new ArrayStack<>();
        while (true) {
            int cell = lowestEntropyCell(wave, rng);
            if (cell < 0) break;                              // mọi ô đã quyết định -> xong
            int tile = weightedPick(wave[cell], rng);
            stack.push(new Decision(wave.clone(), cell, tile));
            wave[cell] = 1 << tile;
            lastCollapses++;
            queue.enqueue(cell);
            boolean ok = propagate(wave, queue, width, height);

            // Quay lui cho tới khi trạng thái hết mâu thuẫn.
            while (!ok) {
                if (stack.isEmpty() || ++lastBacktracks > maxBacktracks) return null;
                Decision d = stack.pop();
                System.arraycopy(d.snapshot, 0, wave, 0, n);
                wave[d.cell] &= ~(1 << d.tile);               // cấm lựa chọn đã dẫn tới mâu thuẫn
                queue = new LinkedQueue<>();
                queue.enqueue(d.cell);
                ok = wave[d.cell] != 0 && propagate(wave, queue, width, height);
            }
        }

        int[] roadMask = new int[n];
        for (int c = 0; c < n; c++) roadMask[c] = Integer.numberOfTrailingZeros(wave[c]);
        return new CityMap(width, height, roadMask);
    }

    /** Lan truyền ràng buộc. @return false nếu gặp ô không còn khả năng nào (mâu thuẫn). */
    private boolean propagate(int[] wave, LinkedQueue<Integer> queue, int width, int height) {
        while (!queue.isEmpty()) {
            int c = queue.dequeue();
            int x = c % width, y = c / width;
            for (int d = 0; d < 4; d++) {
                int nx = x + CityMap.DX[d], ny = y + CityMap.DY[d];
                if (nx < 0 || ny < 0 || nx >= width || ny >= height) continue;
                int nc = ny * width + nx;
                int opp = (d + 2) % 4;
                boolean canRoad = (wave[c] & tilesWithBit[d]) != 0;     // ô c còn tile nào mở lối hướng d?
                boolean canNoRoad = (wave[c] & ~tilesWithBit[d] & ALL) != 0;
                int keep = 0;
                if (canRoad) keep |= tilesWithBit[opp];                  // hàng xóm phải mở lối ngược lại
                if (canNoRoad) keep |= ~tilesWithBit[opp] & ALL;         // hoặc đóng lối ngược lại
                int narrowed = wave[nc] & keep;
                if (narrowed != wave[nc]) {
                    wave[nc] = narrowed;
                    lastPropagations++;
                    if (narrowed == 0) return false;
                    queue.enqueue(nc);
                }
            }
        }
        return true;
    }

    /**
     * Entropy Shannon có trọng số: H = log(ΣW) - Σ(w·log w)/ΣW.
     * Cộng thêm nhiễu rất nhỏ để phá hoà ngẫu nhiên (nhưng vẫn tất định theo seed).
     */
    private int lowestEntropyCell(int[] wave, Random rng) {
        int best = -1;
        double bestH = Double.MAX_VALUE;
        for (int c = 0; c < wave.length; c++) {
            if (Integer.bitCount(wave[c]) <= 1) continue;
            double sum = 0, sumWLogW = 0;
            for (int t = 0; t < TILE_COUNT; t++)
                if ((wave[c] & (1 << t)) != 0) { sum += weights[t]; sumWLogW += weights[t] * Math.log(weights[t]); }
            double h = Math.log(sum) - sumWLogW / sum + rng.nextDouble() * 1e-6;
            if (h < bestH) { bestH = h; best = c; }
        }
        return best;
    }

    private int weightedPick(int options, Random rng) {
        double sum = 0;
        for (int t = 0; t < TILE_COUNT; t++) if ((options & (1 << t)) != 0) sum += weights[t];
        double r = rng.nextDouble() * sum;
        int last = -1;
        for (int t = 0; t < TILE_COUNT; t++) {
            if ((options & (1 << t)) == 0) continue;
            last = t;
            r -= weights[t];
            if (r <= 0) return t;
        }
        return last;
    }
}
