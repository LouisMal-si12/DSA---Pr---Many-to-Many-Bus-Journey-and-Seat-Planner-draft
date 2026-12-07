package com.busplanner.model;

/** Một trạm xe buýt. (x, y) là toạ độ ô trên bản đồ lưới (mỗi ô = Network.CELL_METERS mét). */
public final class Stop {
    public static final int NEVER = Integer.MAX_VALUE;

    public final int id;
    public final String name;
    public final int x, y;
    /**
     * Thời điểm trạm bắt đầu bị đóng (sự kiện CLOSE), NEVER = đang mở.
     * Mọi hoạt động lên/xuống/đi bộ tại trạm ở thời điểm >= closedFrom đều bị cấm;
     * hoạt động trước thời điểm đó (đã xảy ra trong quá khứ) vẫn hợp lệ.
     */
    public int closedFrom = NEVER;

    public Stop(int id, String name, int x, int y) {
        this.id = id;
        this.name = name;
        this.x = x;
        this.y = y;
    }

    /** Trạm có bị đóng tại thời điểm t không. */
    public boolean closedAt(int t) { return t >= closedFrom; }

    /** Trạm đang có lệnh đóng (bất kể thời điểm). */
    public boolean hasClosure() { return closedFrom != NEVER; }

    @Override public String toString() { return name; }
}
