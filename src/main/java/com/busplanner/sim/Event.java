package com.busplanner.sim;

import com.busplanner.model.Request;
import com.busplanner.model.Time;

/** Sự kiện động. time = thời điểm sự kiện xảy ra (giây từ 00:00); seq giữ thứ tự khi trùng giờ. */
public final class Event {
    public enum Type { DELAY_TRIP, CLOSE_STOP, REOPEN_STOP, NEW_REQUEST }

    private static int counter = 0;

    public final Type type;
    public final int time;
    public final int seq;
    public final int tripId, fromIdx, delaySeconds;   // DELAY_TRIP
    public final int stopId;                          // CLOSE_STOP / REOPEN_STOP
    public final Request request;                     // NEW_REQUEST

    private Event(Type type, int time, int tripId, int fromIdx, int delaySeconds, int stopId, Request request) {
        this.type = type;
        this.time = time;
        this.seq = counter++;
        this.tripId = tripId;
        this.fromIdx = fromIdx;
        this.delaySeconds = delaySeconds;
        this.stopId = stopId;
        this.request = request;
    }

    public static Event delay(int time, int tripId, int fromIdx, int delaySeconds) {
        return new Event(Type.DELAY_TRIP, time, tripId, fromIdx, delaySeconds, -1, null);
    }

    public static Event closeStop(int time, int stopId) {
        return new Event(Type.CLOSE_STOP, time, -1, -1, 0, stopId, null);
    }

    public static Event reopenStop(int time, int stopId) {
        return new Event(Type.REOPEN_STOP, time, -1, -1, 0, stopId, null);
    }

    public static Event newRequest(int time, Request r) {
        return new Event(Type.NEW_REQUEST, time, -1, -1, 0, -1, r);
    }

    /** Mô tả dễ đọc, dùng tên trạm/chuyến thay cho chỉ số. */
    public String describe(com.busplanner.model.Network net) {
        switch (type) {
            case DELAY_TRIP: {
                com.busplanner.model.Trip t = net.trips.get(tripId);
                return Time.fmt(time) + " TRỄ chuyến " + t.name + " từ trạm " + net.stop(t.stops[fromIdx]).name
                        + " thêm " + delaySeconds / 60 + " phút";
            }
            case CLOSE_STOP: return Time.fmt(time) + " ĐÓNG trạm " + net.stop(stopId).name;
            case REOPEN_STOP: return Time.fmt(time) + " MỞ LẠI trạm " + net.stop(stopId).name;
            default: return Time.fmt(time) + " YÊU CẦU MỚI " + request.name + " " + net.stop(request.origin).name
                    + " → " + net.stop(request.dest).name + " (sẵn sàng " + Time.fmt(request.earliestDep) + ")";
        }
    }

    @Override public String toString() {
        switch (type) {
            case DELAY_TRIP: return Time.fmt(time) + " DELAY trip#" + tripId + " từ trạm thứ " + fromIdx + " +" + delaySeconds / 60 + " phút";
            case CLOSE_STOP: return Time.fmt(time) + " CLOSE stop#" + stopId;
            case REOPEN_STOP: return Time.fmt(time) + " REOPEN stop#" + stopId;
            default: return Time.fmt(time) + " NEW REQUEST " + request.name;
        }
    }
}
