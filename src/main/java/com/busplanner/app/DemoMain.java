package com.busplanner.app;

import com.busplanner.check.Checker;
import com.busplanner.coord.*;
import com.busplanner.io.Scenario;
import com.busplanner.io.ScenarioIO;
import com.busplanner.model.Booking;
import com.busplanner.model.Network;
import com.busplanner.seats.ArraySeatLedger;
import com.busplanner.seats.ReservationManager;
import com.busplanner.sim.Event;
import com.busplanner.sim.ReplanReport;
import com.busplanner.sim.Simulator;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Chạy các kịch bản demo trên console (không cần GUI).
 * Cách chạy: xem README.md. Tham số tuỳ chọn: thư mục chứa kịch bản (mặc định "scenarios").
 */
public class DemoMain {
    public static void main(String[] args) throws Exception {
        Console.useUtf8();
        Path dir = Path.of(args.length > 0 ? args[0] : "scenarios");

        title("1. KỊCH BẢN CỦA ĐỀ A18 — R1 (A→D) và R2 (B→E), T1 chỉ có 1 ghế");
        runScenario(ScenarioIO.load(dir.resolve("demo_spec.txt")), new String[]{"fifo"});

        title("2. TRANH CHẤP GHẾ — cùng mạng, nhưng R2 gửi yêu cầu trước R1");
        Scenario conflict = ScenarioIO.load(dir.resolve("demo_conflict.txt"));
        compareAll(conflict);

        title("3. CHUYỂN TUYẾN + SỰ KIỆN ĐỘNG (trễ chuyến, đóng trạm, yêu cầu mới, mở lại trạm)");
        runScenario(ScenarioIO.load(dir.resolve("demo_transfer.txt")), new String[]{"hardest"});
    }

    static void title(String s) {
        System.out.println();
        System.out.println("=".repeat(100));
        System.out.println(s);
        System.out.println("=".repeat(100));
    }

    /** So sánh các planner trên cùng một kịch bản; mỗi planner chạy trên một sổ ghế mới. */
    static void compareAll(Scenario sc) {
        Network net = sc.network;
        for (Planner p : List.of(new FifoPlanner(net), new HardestFirstPlanner(net, 3),
                new BranchAndBoundPlanner(net, 3, true), new BranchAndBoundPlanner(net, 3, false))) {
            ReservationManager rm = new ReservationManager(new ArraySeatLedger());
            PlanResult res = p.plan(sc.requests, rm);
            System.out.println();
            Printer.printPlan(net, res);
            Printer.printSeats(net, rm.ledger(), net.trips);
            Printer.printChecker(Checker.check(net, res.bookings));
        }
    }

    static void runScenario(Scenario sc, String[] plannerKind) {
        Network net = sc.network;
        Planner p = plannerKind[0].equals("fifo") ? new FifoPlanner(net) : new HardestFirstPlanner(net, 3);
        ReservationManager rm = new ReservationManager(new ArraySeatLedger());
        PlanResult res = p.plan(sc.requests, rm);
        System.out.println("Kế hoạch ban đầu:");
        Printer.printPlan(net, res);
        System.out.println("Ghế theo đoạn:");
        Printer.printSeats(net, rm.ledger(), net.trips);
        Printer.printChecker(Checker.check(net, res.bookings));

        if (sc.events.isEmpty()) return;
        Simulator sim = new Simulator(net, rm, p);
        sim.load(res);
        for (Event e : sc.events) sim.schedule(e);
        while (sim.hasPendingEvents()) {
            ReplanReport rep = sim.step();
            System.out.println();
            System.out.println("Sự kiện: " + rep.summary(rep.event.describe(net)));
            if (!rep.affected.isEmpty())
                System.out.println("  bị ảnh hưởng: " + rep.affected + " | giữ nguyên: " + rep.kept
                        + " | đặt lại: " + rep.rebooked + " | không phục vụ được: " + rep.nowUnserved);
            List<Booking> all = new ArrayList<>(sim.bookings());
            all.sort((a, b) -> Integer.compare(a.request.id, b.request.id));
            Printer.printBookings(net, all);
            Printer.printSeats(net, rm.ledger(), net.trips);
            Printer.printChecker(Checker.check(net, all));
        }
    }
}
