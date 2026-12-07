# Benchmark — số liệu đo thật

> Mọi con số dưới đây do `BenchmarkMain` đo trực tiếp (không ước lượng, không bịa). Chạy lại: `./scripts/run-bench.sh`
> (đầy đủ, vài phút) hoặc `./scripts/run-bench.sh --quick`. Kết quả ghi đè `bench/results.md`.
> Máy khác sẽ cho thời gian (ms, µs) khác, nhưng **xu hướng** và các cột "Lỗi"/"Vi phạm" phải giống.

## Đọc nhanh — 6 kết luận

1. **Sinh thành phố nhanh và ổn định:** 50/100/200 trạm sinh trong 46/138/529 ms, thành công ngay lần thử đầu tiên.
2. **CSA rất nhanh:** trung bình 14 µs (50 trạm) đến 190 µs (200 trạm) mỗi truy vấn, nhờ dừng sớm chỉ xét 12–20% connection.
3. **Điều phối:** giờ cao điểm (xe dày) ba planner phục vụ như nhau. **Khi ghế khan hiếm (cuối ngày), Hardest-first và
   Branch&Bound phục vụ nhiều khách hơn FIFO**; Branch&Bound không bao giờ kém Hardest-first và thường đi nhanh hơn.
4. **Sổ ghế:** với chuyến 8–1000 trạm, **mảng nhanh hơn cây phân đoạn**; cây chỉ thắng ở 5000 trạm. Lý thuyết $O(\log n)$
   không tự động thắng khi $n$ nhỏ (hằng số, cache). Nhóm báo cáo trung thực điều này.
5. **Replan cục bộ** nhanh hơn lập lại toàn bộ khoảng 3 / 7 / 12 lần với 10 / 30 / 60 booking. Mỗi sự kiện chỉ đụng
   khoảng 2.2–2.5 booking.
6. **0 vi phạm** ở mọi cấu hình: mọi kế hoạch và mọi trạng thái sau sự kiện đều được Checker độc lập xác nhận.

## Phương pháp đo

- Thời gian đo bằng `System.nanoTime()`, sau một vòng khởi động (warm-up) để JIT biên dịch xong.
- Mỗi cấu hình chạy trên **nhiều thành phố khác nhau** (seed khác nhau) rồi lấy trung bình, tránh kết luận từ một trường hợp may mắn.
- Phân vị p50/p95 dùng phương pháp "nearest-rank".
- Yêu cầu hành khách sinh theo "hành lang nóng" (60–80% khách tranh nhau một chuyến) để có tranh chấp ghế thật.
- Sự kiện trong mục 5 **nhắm vào** chuyến/trạm đang có khách, để đo trường hợp có ảnh hưởng thật (không đo sự kiện "vô hại").

---

Máy chạy: Java 21.0.13.1, Linux amd64, 2 nhân. Chế độ đầy đủ.
Mọi thời gian là thời gian thật đo bằng System.nanoTime(), đã chạy khởi động (warm-up) trước khi đo.

## 1. Sinh thành phố (WFC + trạm + tuyến + lịch + A* đi bộ)

| Trạm mục tiêu | Lưới | Trạm thực tế | Tuyến | Chuyến | Connection | Đường đi bộ | Thời gian sinh (ms) |
|---|---|---|---|---|---|---|---|
| 50 | 27x27 | 52 | 11.0 | 484 | 4330 | 186 | 46 |
| 100 | 38x38 | 102 | 17.4 | 766 | 10956 | 324 | 138 |
| 200 | 53x53 | 201 | 33.4 | 1470 | 25863 | 658 | 529 |

Trung bình trên 5 seed mỗi cỡ. Lịch chạy 06:30–09:30, hai chiều mỗi tuyến.

## 2. Độ trễ truy vấn hành trình (CSA)

| Trạm | Connection | Truy vấn | TB (µs) | p50 (µs) | p95 (µs) | Connection quét TB | % đã quét |
|---|---|---|---|---|---|---|---|
| 51 | 3740 | 2000 (2000 có đường) | 14.0 | 12.5 | 27.3 | 439 | 11.7% |
| 104 | 8624 | 2000 (2000 có đường) | 39.9 | 31.2 | 75.2 | 1413 | 16.4% |
| 201 | 31812 | 2000 (2000 có đường) | 190.2 | 147.5 | 384.5 | 6225 | 19.6% |

Nhờ dừng sớm (`c.dep >= bestArr`) và bỏ qua connection trước giờ xuất phát, CSA chỉ xét một phần nhỏ danh sách.

## 3. So sánh điều phối: FIFO (baseline) vs Hardest-first vs Branch&Bound

Mỗi dòng: trung bình trên nhiều thành phố ngẫu nhiên (seed khác nhau). Yêu cầu sinh theo "hành lang nóng" để có tranh chấp ghế. Mọi kết quả đều được Checker độc lập xác nhận hợp lệ (cột Lỗi = tổng vi phạm).

Khung "cao điểm": yêu cầu 07:00–08:00, xe 6 phút/chuyến. Khung "cuối ngày": yêu cầu 09:00–09:25, dịch vụ kết thúc 09:30 nên chỉ còn 1–3 chuyến — ghế thật sự khan hiếm.

| Khung | Trạm | Yêu cầu | Ghế/chuyến | Planner | Phục vụ TB | Chờ TB (phút) | Đi TB (phút) | Tính toán TB (ms) | Lỗi |
|---|---|---|---|---|---|---|---|---|---|
| cao điểm | 50 | 10 | 1 | FIFO baseline | 10.00 / 10 | 4.3 | 18.6 | 1.21 | 0 |
| cao điểm | 50 | 10 | 1 | Hardest-first | 10.00 / 10 | 4.1 | 18.4 | 3.16 | 0 |
| cao điểm | 50 | 10 | 1 | Branch&Bound | 10.00 / 10 | 4.1 | 18.2 | 6.70 | 0 |
| cao điểm | 100 | 30 | 2 | FIFO baseline | 30.00 / 30 | 3.4 | 23.2 | 3.24 | 0 |
| cao điểm | 100 | 30 | 2 | Hardest-first | 30.00 / 30 | 3.3 | 23.2 | 12.06 | 0 |
| cao điểm | 100 | 30 | 2 | Branch&Bound | 30.00 / 30 | 3.4 | 23.1 | 94.06 | 0 |
| cao điểm | 200 | 60 | 3 | FIFO baseline | 60.00 / 60 | 3.1 | 30.2 | 22.88 | 0 |
| cao điểm | 200 | 60 | 3 | Hardest-first | 60.00 / 60 | 3.2 | 30.1 | 72.00 | 0 |
| cao điểm | 200 | 60 | 3 | Branch&Bound | 60.00 / 60 | 3.2 | 30.1 | 203.77 | 0 |
| cuối ngày | 50 | 10 | 1 | FIFO baseline | 7.93 / 10 | 5.0 | 17.5 | 0.48 | 0 |
| cuối ngày | 50 | 10 | 1 | Hardest-first | 8.20 / 10 | 5.4 | 17.7 | 1.61 | 0 |
| cuối ngày | 50 | 10 | 1 | Branch&Bound | 8.20 / 10 | 5.0 | 16.5 | 3.18 | 0 |
| cuối ngày | 50 | 10 | 2 | FIFO baseline | 9.13 / 10 | 4.3 | 16.6 | 0.34 | 0 |
| cuối ngày | 50 | 10 | 2 | Hardest-first | 9.13 / 10 | 4.6 | 16.8 | 1.19 | 0 |
| cuối ngày | 50 | 10 | 2 | Branch&Bound | 9.20 / 10 | 4.6 | 16.0 | 2.35 | 0 |
| cuối ngày | 100 | 30 | 2 | FIFO baseline | 22.07 / 30 | 4.2 | 21.6 | 2.61 | 0 |
| cuối ngày | 100 | 30 | 2 | Hardest-first | 22.07 / 30 | 4.4 | 22.6 | 8.03 | 0 |
| cuối ngày | 100 | 30 | 2 | Branch&Bound | 22.40 / 30 | 4.3 | 21.2 | 101.98 | 0 |
| cuối ngày | 200 | 60 | 3 | FIFO baseline | 38.07 / 60 | 3.6 | 25.7 | 16.53 | 0 |
| cuối ngày | 200 | 60 | 3 | Hardest-first | 38.53 / 60 | 4.2 | 27.0 | 49.00 | 0 |
| cuối ngày | 200 | 60 | 3 | Branch&Bound | 38.60 / 60 | 4.1 | 26.2 | 199.36 | 0 |

## 4. Sổ ghế: mảng O(L) vs cây phân đoạn O(log L)

Mỗi phép thử: chọn ngẫu nhiên một chặng [lên, xuống) trên một chuyến dài L trạm, kiểm tra `canRide` rồi giữ/trả ghế.

| Số trạm mỗi chuyến L | Thao tác | Mảng (ns/thao tác) | Cây phân đoạn (ns/thao tác) | Nhanh hơn |
|---|---|---|---|---|
| 8 | 1000000 | 52 | 95 | Mảng |
| 20 | 1000000 | 60 | 155 | Mảng |
| 50 | 1000000 | 73 | 224 | Mảng |
| 200 | 1000000 | 115 | 404 | Mảng |
| 1000 | 1000000 | 449 | 493 | Mảng |
| 5000 | 1000000 | 1955 | 737 | Cây phân đoạn |

Chuyến xe buýt thật thường có 10–40 trạm, nên trong bài này mảng đơn giản thường đủ nhanh; cây phân đoạn chỉ thắng rõ khi chuyến rất dài. Đây là lý do hệ thống để hai cài đặt dùng chung interface `SeatLedger`.

## 5. Replan cục bộ khi có sự kiện vs lập lại toàn bộ

| Trạm | Booking | Sự kiện | Replan cục bộ TB (ms) | p95 (ms) | Lập lại toàn bộ TB (ms) | Booking bị ảnh hưởng TB | Vi phạm sau sự kiện |
|---|---|---|---|---|---|---|---|
| 50 | 10 | 120 | 1.295 | 6.267 | 3.494 | 2.24 | 0 |
| 100 | 30 | 120 | 2.103 | 4.103 | 14.869 | 2.21 | 0 |
| 200 | 60 | 120 | 6.631 | 11.929 | 77.004 | 2.52 | 0 |

Replan cục bộ chỉ đụng tới booking có trong chỉ mục ngược (trip→booking, stop→booking), các booking khác giữ nguyên ghế và hành trình.

## 6. A* vs Dijkstra cho đường đi bộ trên bản đồ

| Lưới | Truy vấn | Nút mở rộng TB (A*) | Nút mở rộng TB (Dijkstra) | Tiết kiệm | Chi phí khác nhau |
|---|---|---|---|---|---|
| 27x27 | 400 | 71 | 356 | 80% | 0 |
| 53x53 | 400 | 182 | 1364 | 87% | 0 |

