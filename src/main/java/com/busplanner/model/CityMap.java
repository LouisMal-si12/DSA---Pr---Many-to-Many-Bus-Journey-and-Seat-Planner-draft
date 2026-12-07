package com.busplanner.model;

/**
 * Bản đồ lưới W x H. Mỗi ô có một "tile" mô tả đường nối với 4 phía.
 * roadMask bit: 1 = Bắc (y-1), 2 = Đông (x+1), 4 = Nam (y+1), 8 = Tây (x-1). 0 = không có đường (nhà/công viên).
 */
public final class CityMap {
    public static final int N = 1, E = 2, S = 4, W = 8;
    public static final int[] DX = {0, 1, 0, -1};
    public static final int[] DY = {-1, 0, 1, 0};
    public static final int[] DIR_BIT = {N, E, S, W};

    public final int width, height;
    public final int[] roadMask;

    public CityMap(int width, int height, int[] roadMask) {
        this.width = width;
        this.height = height;
        this.roadMask = roadMask;
    }

    public int idx(int x, int y) { return y * width + x; }
    public boolean inside(int x, int y) { return x >= 0 && y >= 0 && x < width && y < height; }
    public boolean isRoad(int x, int y) { return roadMask[idx(x, y)] != 0; }

    /** Có đi được (bằng xe) từ ô (x,y) theo hướng d (0..3) sang ô kề không. */
    public boolean connected(int x, int y, int d) {
        int nx = x + DX[d], ny = y + DY[d];
        if (!inside(nx, ny)) return false;
        int opposite = (d + 2) % 4;
        return (roadMask[idx(x, y)] & DIR_BIT[d]) != 0 && (roadMask[idx(nx, ny)] & DIR_BIT[opposite]) != 0;
    }

    /** Số hướng có đường ra khỏi ô (bậc của nút); >= 3 là giao lộ. */
    public int degree(int x, int y) { return Integer.bitCount(roadMask[idx(x, y)]); }
}
