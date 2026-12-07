package com.busplanner.coord;

import com.busplanner.model.*;
import com.busplanner.routing.CsaRouter;
import com.busplanner.seats.ReservationManager;

import java.util.List;

/**
 * Một chiến lược điều phối: nhận cả lô yêu cầu, quyết định ai đi hành trình nào và giữ ghế.
 * Planner ghi trực tiếp vào ReservationManager được truyền vào (sổ ghế dùng chung của hệ thống).
 */
public abstract class Planner {
    protected final Network net;
    protected final CsaRouter router;

    protected Planner(Network net) {
        this.net = net;
        this.router = new CsaRouter(net);
    }

    public abstract String name();

    /** Lập kế hoạch; kết quả trả về theo đúng thứ tự của danh sách requests đầu vào. */
    public abstract PlanResult plan(List<Request> requests, ReservationManager rm);

    /**
     * Đặt cho MỘT khách theo kiểu tham lam: tìm hành trình sớm nhất còn ghế rồi giữ ghế ngay.
     * Nếu không được thì xác định lý do: trạm đóng / không có đường / hết ghế.
     */
    public Booking bookGreedy(Request r, ReservationManager rm) {
        Reason invalid = validate(r);
        if (invalid != null) return Booking.unserved(r, invalid);
        Itinerary it = router.route(r, rm.ledger(), null);
        if (it != null && rm.reserve(it)) return Booking.served(r, it);
        return Booking.unserved(r, explainFailure(r));
    }

    /** Lý do khi không đặt được: thử lại CSA bỏ qua ghế để phân biệt "không có đường" và "hết ghế". */
    public Reason explainFailure(Request r) {
        Reason invalid = validate(r);
        if (invalid != null) return invalid;
        if (router.route(r, null, null) != null) return Reason.NO_SEAT;
        if (net.stop(r.dest).hasClosure()) return Reason.STOP_CLOSED;
        return Reason.NO_ROUTE;
    }

    protected Reason validate(Request r) {
        if (r.origin < 0 || r.dest < 0 || r.origin >= net.stops.size() || r.dest >= net.stops.size()
                || r.origin == r.dest) return Reason.INVALID_REQUEST;
        if (net.stop(r.origin).closedAt(r.earliestDep)) return Reason.STOP_CLOSED;
        return null;
    }
}
