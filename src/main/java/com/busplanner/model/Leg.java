package com.busplanner.model;

/**
 * Một chặng trong hành trình: hoặc đi xe (RIDE) trên một chuyến từ trạm boardIdx đến alightIdx,
 * hoặc đi bộ (WALK) giữa hai trạm.
 * Giờ của chặng RIDE luôn đọc từ Trip (nên tự cập nhật khi chuyến bị trễ).
 */
public final class Leg {
    public enum Kind { RIDE, WALK }

    public final Kind kind;
    // RIDE
    public final Trip trip;
    public final int boardIdx, alightIdx;
    // WALK
    public final int walkFrom, walkTo, walkSeconds;

    private Leg(Kind kind, Trip trip, int boardIdx, int alightIdx, int walkFrom, int walkTo, int walkSeconds) {
        this.kind = kind;
        this.trip = trip;
        this.boardIdx = boardIdx;
        this.alightIdx = alightIdx;
        this.walkFrom = walkFrom;
        this.walkTo = walkTo;
        this.walkSeconds = walkSeconds;
    }

    public static Leg ride(Trip trip, int boardIdx, int alightIdx) {
        if (boardIdx >= alightIdx) throw new IllegalArgumentException("boardIdx phải < alightIdx");
        return new Leg(Kind.RIDE, trip, boardIdx, alightIdx, -1, -1, 0);
    }

    public static Leg walk(int from, int to, int seconds) {
        return new Leg(Kind.WALK, null, -1, -1, from, to, seconds);
    }

    public boolean isRide() { return kind == Kind.RIDE; }
    public int fromStop() { return isRide() ? trip.stops[boardIdx] : walkFrom; }
    public int toStop() { return isRide() ? trip.stops[alightIdx] : walkTo; }
    public int boardTime() { return trip.dep[boardIdx]; }
    public int alightTime() { return trip.arr[alightIdx]; }

    @Override public String toString() {
        if (isRide())
            return trip.name + " " + trip.stops[boardIdx] + "(" + Time.fmt(boardTime()) + ")->"
                    + trip.stops[alightIdx] + "(" + Time.fmt(alightTime()) + ")";
        return "đi bộ " + walkFrom + "->" + walkTo + " " + walkSeconds + "s";
    }
}
