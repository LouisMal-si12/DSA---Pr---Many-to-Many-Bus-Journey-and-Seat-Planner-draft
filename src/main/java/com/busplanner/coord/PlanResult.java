package com.busplanner.coord;

import com.busplanner.model.Booking;

import java.util.ArrayList;
import java.util.List;

/** Kết quả của một lần lập kế hoạch cho cả lô yêu cầu, kèm các chỉ số để so sánh. */
public class PlanResult {
    public final String plannerName;
    public final List<Booking> bookings = new ArrayList<>();
    public long computeNanos;
    /** Số nút đã duyệt (chỉ có ý nghĩa với branch-and-bound / brute force). */
    public long nodesExplored;

    public PlanResult(String plannerName) { this.plannerName = plannerName; }

    public int served() {
        int n = 0;
        for (Booking b : bookings) if (b.isServed()) n++;
        return n;
    }

    public int unserved() { return bookings.size() - served(); }

    public double avgWaitMinutes() {
        long sum = 0; int n = 0;
        for (Booking b : bookings) if (b.isServed()) { sum += b.waitSeconds(); n++; }
        return n == 0 ? 0 : sum / 60.0 / n;
    }

    public double avgTravelMinutes() {
        long sum = 0; int n = 0;
        for (Booking b : bookings) if (b.isServed()) { sum += b.travelSeconds(); n++; }
        return n == 0 ? 0 : sum / 60.0 / n;
    }

    public long totalTravelSeconds() {
        long sum = 0;
        for (Booking b : bookings) if (b.isServed()) sum += b.travelSeconds();
        return sum;
    }

    public double computeMillis() { return computeNanos / 1e6; }

    @Override public String toString() {
        return String.format("%-14s served=%d/%d  avgWait=%.1f'  avgTravel=%.1f'  time=%.2fms",
                plannerName, served(), bookings.size(), avgWaitMinutes(), avgTravelMinutes(), computeMillis());
    }
}
