package com.busplanner.model;

/** Thời gian trong chương trình luôn là số giây tính từ 00:00. Lớp này chỉ để đổi qua lại "HH:MM". */
public final class Time {
    private Time() {}

    public static int parse(String hhmm) {
        String[] p = hhmm.trim().split(":");
        int h = Integer.parseInt(p[0]), m = Integer.parseInt(p[1]);
        int s = p.length > 2 ? Integer.parseInt(p[2]) : 0;
        return h * 3600 + m * 60 + s;
    }

    public static String fmt(int seconds) {
        int h = seconds / 3600, m = (seconds % 3600) / 60, s = seconds % 60;
        return s == 0 ? String.format("%02d:%02d", h, m) : String.format("%02d:%02d:%02d", h, m, s);
    }
}
