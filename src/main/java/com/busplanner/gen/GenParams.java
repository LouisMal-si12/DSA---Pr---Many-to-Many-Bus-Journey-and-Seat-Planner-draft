package com.busplanner.gen;

import com.busplanner.model.Time;

/**
 * Tham số sinh thành phố. Các giá trị mặc định lấy logic từ xe buýt nội đô thực tế
 * (xem docs/role1-map-du-lieu.md, mục "Logic thực tế").
 */
public class GenParams {
    public long seed = 42;
    /** Số trạm muốn có (tối thiểu theo đề là 50). */
    public int targetStops = 60;
    /** Số tuyến tối thiểu (đề: 5) và tối đa (0 = tự tính theo số trạm). */
    public int minLines = 5, maxLines = 0;
    /** Khoảng cách tối thiểu giữa hai trạm, tính theo số ô (1 ô = 100 m). */
    public int minStopSpacing = 3;
    /** Bán kính tìm đường đi bộ chuyển tuyến (m). */
    public int walkRadiusMeters = 400;

    public int serviceStart = Time.parse("06:30");
    public int serviceEnd = Time.parse("09:30");
    public int peakStart = Time.parse("07:00");
    public int peakEnd = Time.parse("08:30");
    public int headwayPeakSec = 6 * 60;
    public int headwayOffPeakSec = 12 * 60;
    public double speedPeakKmh = 15;
    public double speedOffPeakKmh = 22;
    public int dwellSec = 30;
    public int capacity = 40;
    public int minTransferSec = 120;

    /** Số tuyến tối đa thực dùng: mỗi tuyến phục vụ trung bình ~8 trạm mới, nên cần khoảng targetStops/4 tuyến. */
    public int maxLinesEffective() {
        return maxLines > 0 ? maxLines : Math.max(14, targetStops / 4);
    }

    /** Kích thước lưới tự tính theo số trạm: khoảng 14 ô cho mỗi trạm. */
    public int gridSize() {
        return Math.max(18, (int) Math.ceil(Math.sqrt(targetStops * 14.0)));
    }
}
