package com.busplanner.model;

/** Kết quả cho một yêu cầu: hoặc có hành trình đã giữ ghế (itinerary != null), hoặc bị từ chối kèm lý do. */
public final class Booking {
    public final Request request;
    public final Itinerary itinerary;
    public final Reason reason;

    private Booking(Request request, Itinerary itinerary, Reason reason) {
        this.request = request;
        this.itinerary = itinerary;
        this.reason = reason;
    }

    public static Booking served(Request r, Itinerary it) { return new Booking(r, it, null); }
    public static Booking unserved(Request r, Reason reason) { return new Booking(r, null, reason); }

    public boolean isServed() { return itinerary != null; }

    /** Thời gian chờ = giờ lên xe đầu tiên - giờ sẵn sàng xuất phát. */
    public int waitSeconds() { return itinerary.firstBoardTime() - request.earliestDep; }

    /** Tổng thời gian hành trình = giờ đến đích - giờ sẵn sàng xuất phát. */
    public int travelSeconds() { return itinerary.arrivalTime() - request.earliestDep; }

    @Override public String toString() {
        return request.name + ": " + (isServed() ? itinerary.toString() : "UNSERVED(" + reason + ")");
    }
}
