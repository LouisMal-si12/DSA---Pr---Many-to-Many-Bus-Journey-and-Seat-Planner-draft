package com.busplanner.seats;

import com.busplanner.ds.ArrayStack;
import com.busplanner.model.Itinerary;
import com.busplanner.model.Leg;

/**
 * Giữ ghế cho cả hành trình theo kiểu "tất cả hoặc không gì cả" (all-or-nothing).
 * Hành trình có chuyển tuyến chiếm ghế trên nhiều chuyến; nếu chuyến thứ 2 hết ghế thì
 * ghế đã giữ ở chuyến thứ 1 phải được trả lại. Ta ghi mọi thao tác vào một stack và
 * khi thất bại thì pop ra để làm ngược lại (rollback) — giống "undo" trong trình soạn thảo.
 */
public class ReservationManager {
    private final SeatLedger ledger;

    public ReservationManager(SeatLedger ledger) { this.ledger = ledger; }

    public SeatLedger ledger() { return ledger; }

    /** @return true nếu đã giữ được ghế cho mọi chặng; false thì sổ ghế giữ nguyên như trước khi gọi. */
    public boolean reserve(Itinerary it) {
        ArrayStack<Leg> done = new ArrayStack<>();
        for (Leg leg : it.legs) {
            if (!leg.isRide()) continue;
            if (!ledger.canRide(leg.trip, leg.boardIdx, leg.alightIdx)) {
                // Rollback: trả lại ghế của các chặng đã giữ, theo thứ tự ngược (LIFO).
                while (!done.isEmpty()) {
                    Leg undo = done.pop();
                    ledger.add(undo.trip, undo.boardIdx, undo.alightIdx - 1, -1);
                }
                return false;
            }
            ledger.add(leg.trip, leg.boardIdx, leg.alightIdx - 1, +1);
            done.push(leg);
        }
        return true;
    }

    /** Trả ghế của một hành trình đã giữ (khi huỷ booking để replan). */
    public void release(Itinerary it) {
        for (Leg leg : it.legs)
            if (leg.isRide()) ledger.add(leg.trip, leg.boardIdx, leg.alightIdx - 1, -1);
    }
}
