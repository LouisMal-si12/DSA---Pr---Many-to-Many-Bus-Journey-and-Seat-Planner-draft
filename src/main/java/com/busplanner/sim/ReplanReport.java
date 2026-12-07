package com.busplanner.sim;

import java.util.ArrayList;
import java.util.List;

/** Báo cáo sau khi xử lý một sự kiện: ai bị ảnh hưởng, ai giữ nguyên, ai được đặt lại, mất bao lâu. */
public class ReplanReport {
    public final Event event;
    public final List<String> affected = new ArrayList<>();
    public final List<String> kept = new ArrayList<>();
    public final List<String> rebooked = new ArrayList<>();
    public final List<String> nowUnserved = new ArrayList<>();
    public int untouched;
    public long nanos;
    /** Ghi chú thêm (ví dụ: sự kiện trễ bị điều chỉnh vì xe đã rời trạm). */
    public String note;

    public ReplanReport(Event event) { this.event = event; }

    public double millis() { return nanos / 1e6; }

    /** Một dòng tóm tắt; `eventText` thường là event.describe(net). */
    public String summary(String eventText) {
        return String.format("%s | ảnh hưởng=%d (giữ nguyên=%d, đặt lại/đặt mới=%d, không phục vụ=%d), không đụng tới=%d | replan %.3f ms%s",
                eventText, affected.size(), kept.size(), rebooked.size(), nowUnserved.size(), untouched, millis(),
                note == null ? "" : " | ghi chú: " + note);
    }

    @Override public String toString() { return summary(event.toString()); }
}
