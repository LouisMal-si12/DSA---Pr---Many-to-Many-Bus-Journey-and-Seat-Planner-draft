package com.busplanner.app;

import com.busplanner.coord.PlanResult;
import com.busplanner.model.*;
import com.busplanner.seats.SeatLedger;

import java.util.Collection;
import java.util.List;

/** In kết quả ra console dạng bảng dễ đọc (dùng cho demo, test và báo cáo). */
public final class Printer {
    private Printer() {}

    public static String describe(Network net, Itinerary it) {
        StringBuilder sb = new StringBuilder();
        for (Leg l : it.legs) {
            if (sb.length() > 0) sb.append("  →  ");
            if (l.isRide())
                sb.append(String.format("[%s] %s %s → %s %s", l.trip.name,
                        net.stop(l.fromStop()).name, Time.fmt(l.boardTime()),
                        net.stop(l.toStop()).name, Time.fmt(l.alightTime())));
            else
                sb.append(String.format("đi bộ %s → %s (%ds)", net.stop(l.walkFrom).name, net.stop(l.walkTo).name, l.walkSeconds));
        }
        return sb.toString();
    }

    public static void printBookings(Network net, Collection<Booking> bookings) {
        System.out.printf("  %-5s %-6s %-6s %-6s  %-9s  %s%n", "Khách", "Đi", "Đến", "Sẵn", "Đến nơi", "Hành trình / lý do");
        for (Booking b : bookings) {
            Request r = b.request;
            String arr = b.isServed() ? Time.fmt(b.itinerary.arrivalTime()) : "-";
            String detail = b.isServed() ? describe(net, b.itinerary) : "UNSERVED: " + b.reason;
            System.out.printf("  %-5s %-6s %-6s %-6s  %-9s  %s%n", r.name, net.stop(r.origin).name,
                    net.stop(r.dest).name, Time.fmt(r.earliestDep), arr, detail);
        }
    }

    public static void printPlan(Network net, PlanResult res) {
        System.out.println("  >> " + res);
        printBookings(net, res.bookings);
    }

    /** Vẽ mức chiếm ghế từng đoạn của các chuyến có người đi, ví dụ: T1 [A■B■D□E] cap=1. */
    public static void printSeats(Network net, SeatLedger ledger, List<Trip> trips) {
        for (Trip t : trips) {
            int used = 0;
            for (int s = 0; s < t.segmentCount(); s++) used = Math.max(used, ledger.occupied(t, s));
            if (used == 0) continue;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < t.stopCount(); i++) {
                sb.append(net.stop(t.stops[i]).name);
                if (i < t.segmentCount()) sb.append(" ").append(ledger.occupied(t, i)).append("/").append(t.capacity).append(" ");
            }
            System.out.printf("  %-10s %s%n", t.name, sb);
        }
    }

    public static void printChecker(List<String> errors) {
        if (errors.isEmpty()) System.out.println("  Checker độc lập: HỢP LỆ (0 vi phạm)");
        else {
            System.out.println("  Checker độc lập: " + errors.size() + " VI PHẠM");
            for (String e : errors) System.out.println("    - " + e);
        }
    }
}
