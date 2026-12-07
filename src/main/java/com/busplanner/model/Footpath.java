package com.busplanner.model;

/** Đường đi bộ chuyển tuyến giữa hai trạm gần nhau; seconds = thời gian đi bộ thuần (chưa cộng thời gian chuyển tối thiểu). */
public final class Footpath {
    public final int from, to, seconds;

    public Footpath(int from, int to, int seconds) {
        this.from = from;
        this.to = to;
        this.seconds = seconds;
    }
}
