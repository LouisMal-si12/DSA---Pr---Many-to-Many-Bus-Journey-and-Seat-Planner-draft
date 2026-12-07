package com.busplanner.coord;

import com.busplanner.ds.LinkedQueue;
import com.busplanner.model.Booking;
import com.busplanner.model.Network;
import com.busplanner.model.Request;
import com.busplanner.seats.ReservationManager;

import java.util.*;

/**
 * BASELINE theo đề: "simple valid booking-order baseline".
 * Đưa các yêu cầu vào hàng đợi theo thứ tự gửi tới; lần lượt lấy ra và cho mỗi người
 * hành trình sớm nhất còn ghế. Ai đến trước được ưu tiên trước.
 */
public class FifoPlanner extends Planner {
    public FifoPlanner(Network net) { super(net); }

    @Override public String name() { return "FIFO baseline"; }

    @Override public PlanResult plan(List<Request> requests, ReservationManager rm) {
        long t0 = System.nanoTime();
        LinkedQueue<Request> queue = new LinkedQueue<>();
        for (Request r : requests) queue.enqueue(r);
        Map<Integer, Booking> byId = new HashMap<>();
        while (!queue.isEmpty()) {
            Request r = queue.dequeue();
            byId.put(r.id, bookGreedy(r, rm));
        }
        PlanResult res = new PlanResult(name());
        for (Request r : requests) res.bookings.add(byId.get(r.id));
        res.computeNanos = System.nanoTime() - t0;
        return res;
    }
}
