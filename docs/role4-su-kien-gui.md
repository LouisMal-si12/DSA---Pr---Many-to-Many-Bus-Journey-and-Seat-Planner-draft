# Role 4 — Sự kiện động, replan cục bộ và GUI

> Bạn phụ trách phần **"thế giới thay đổi"**: chuyến trễ, trạm đóng, khách mới. Hệ thống chỉ được sửa những booking
> bị ảnh hưởng. Bạn cũng phụ trách **giao diện** mà thầy sẽ nhìn khi chấm, và là người **ghép** code của cả nhóm.
> Đọc [00-tong-quan.md](00-tong-quan.md) (đặc biệt mục 4) và lướt [role 2](role2-tim-hanh-trinh.md), [role 3](role3-ghe-dieu-phoi.md).

| File | Nội dung |
|---|---|
| `sim/Event.java` | 4 loại sự kiện: `DELAY_TRIP`, `CLOSE_STOP`, `REOPEN_STOP`, `NEW_REQUEST` |
| `sim/Simulator.java` | Hàng đợi sự kiện (min-heap), chỉ mục ngược, chính sách replan |
| `sim/ReplanReport.java` | Báo cáo mỗi sự kiện: ai bị ảnh hưởng, giữ nguyên / đặt lại / mất chỗ, thời gian |
| `gui/AppState.java` | "Model" của GUI: trạng thái + gọi lõi |
| `gui/MainWindow.java` | Cửa sổ chính: thanh công cụ, bảng, tab, ô sự kiện, nhật ký, thanh trạng thái |
| `gui/MapPanel.java`, `SeatPanel.java`, `TimelinePanel.java` | Ba hình vẽ chính |
| `gui/App.java` | Điểm khởi động + chế độ kịch bản tự động (chụp ảnh) |
| `app/DemoMain.java`, `app/BenchmarkMain.java` | Demo console và đo đạc |

## Mục lục
1. [Mô hình sự kiện rời rạc](#1-mô-hình-sự-kiện-rời-rạc)
2. [Chỉ mục ngược: tìm đúng booking bị ảnh hưởng](#2-chỉ-mục-ngược)
3. [Chính sách replan](#3-chính-sách-replan)
4. [Nguyên tắc "quá khứ không đổi" — câu chuyện một con bug](#4-quá-khứ-không-đổi)
5. [Chạy tay kịch bản chuyển tuyến](#5-chạy-tay-kịch-bản-chuyển-tuyến)
6. [Số đo replan](#6-số-đo-replan)
7. [Kiến trúc GUI](#7-kiến-trúc-gui)
8. [Hướng dẫn dùng GUI khi demo](#8-hướng-dẫn-dùng-gui-khi-demo)
9. [Chụp ảnh tự động và kiểm thử giao diện](#9-chụp-ảnh-tự-động)
10. [Tự viết lại từ đầu](#10-tự-viết-lại-từ-đầu)
11. [Câu hỏi thầy có thể hỏi](#11-câu-hỏi-thầy-có-thể-hỏi)

---

## 1. Mô hình sự kiện rời rạc

Thay vì mô phỏng từng giây, hệ thống chỉ "nhảy" tới những thời điểm **có chuyện xảy ra** (discrete-event simulation).
Các sự kiện được đưa vào `MinHeap<Event>` sắp theo `(time, seq)`. `seq` là số thứ tự tăng dần khi tạo, để hai sự kiện
cùng giờ được xử lý theo thứ tự thêm vào. Nhờ vậy kết quả **tất định**.

| Loại | Dữ liệu | Hiệu ứng lên mạng |
|---|---|---|
| `DELAY_TRIP` | chuyến, trạm bắt đầu trễ, số giây | `trip.delayFrom(idx, s)` rồi `net.rebuildConnections()` (sắp lại cho CSA) |
| `CLOSE_STOP` | trạm | `stop.closedFrom = time` |
| `REOPEN_STOP` | trạm | `stop.closedFrom = NEVER` |
| `NEW_REQUEST` | yêu cầu | không đổi mạng, chỉ đặt chỗ thêm |

`Simulator.step()` lấy sự kiện sớm nhất ra rồi gọi `apply(e)`. `apply` cũng có thể được gọi trực tiếp
(GUI dùng khi người dùng tự nhập sự kiện).

## 2. Chỉ mục ngược

Câu hỏi: chuyến T vừa trễ, **những booking nào** bị ảnh hưởng? Duyệt hết mọi booking thì mất $O(B \times L)$.
Thay vào đó `Simulator` duy trì hai bảng băm:

```
byTrip : Map<tripId, Set<requestId>>   # ai đang có chặng trên chuyến này
byStop : Map<stopId, Set<requestId>>   # ai lên / xuống / đi bộ tới-từ trạm này
```

Cập nhật trong `put(booking)` (thêm vào mọi tập liên quan) và `remove(booking)` (xoá khỏi mọi tập và **trả ghế**).
Tra cứu những booking bị ảnh hưởng chỉ mất $O(\text{số booking bị ảnh hưởng})$.

Một khách ngồi xe **chạy ngang qua** trạm bị đóng (không lên, không xuống ở đó) **không** nằm trong `byStop` của trạm đó,
và đúng là không bị ảnh hưởng.

## 3. Chính sách replan

Với mỗi booking bị ảnh hưởng, gọi $T$ là thời điểm xảy ra sự kiện:

| Tình huống | Cách xử lý | Kết quả trong báo cáo |
|---|---|---|
| Hành trình **vẫn hợp lệ** với dữ liệu mới (kiểm bằng Checker) | Không làm gì. Giờ tự cập nhật vì chặng RIDE đọc giờ từ Trip | **giữ nguyên** |
| Khách **chưa đi** (chặng đầu bắt đầu lúc $\ge T$) | Trả ghế, đặt lại **từ origin**, không lên chuyến nào rời trước $T$ | **đặt lại** hoặc **không phục vụ** |
| Khách **đang ngồi trên xe** (chặng đang đi có giờ lên $< T$ và giờ xuống $\ge T$) | Giữ phần đã đi. Thử **mọi trạm xuống phía trước** còn mở (giờ đến $\ge T$), từ đó tìm phần còn lại; chọn phương án tới đích sớm nhất | **đặt lại** (prefix + suffix mới) hoặc `DISRUPTED` |
| Khách **đã xuống xe / đang đi bộ** giữa hành trình | Giữ phần đã đi, tìm tiếp từ trạm cuối của phần đó (cộng `minTransfer` nếu vừa xuống xe) | **đặt lại** hoặc `DISRUPTED` |
| Booking **đang bị từ chối** (REOPEN) | Thử đặt lại từ origin, sớm nhất lúc $T$. **Bỏ qua** khách `DISRUPTED` vì họ không còn ở origin | **đặt lại** hoặc vẫn **không phục vụ** |

Hai chi tiết nhỏ nhưng quan trọng:
- Khi đặt lại, `bookFrom(r, T)` tạo một bản sao yêu cầu với giờ sẵn sàng $= \max(t_0, T)$ để không lên chuyến trong quá khứ,
  nhưng booking trả về gắn với **yêu cầu gốc**. Thời gian chờ vì vậy vẫn tính từ lúc khách thật sự sẵn sàng, phản ánh
  đúng thiệt hại do sự cố.
- Thứ tự đặt lại: ai sẵn sàng sớm hơn được xếp trước (gần với thứ tự thời gian thực nhất).

## 4. Quá khứ không đổi

### 4.1 Triệu chứng
Lần chạy benchmark đầu tiên, cột "vi phạm sau sự kiện" ở cấu hình 100 trạm báo **8** thay vì 0. Bộ test ngẫu nhiên lúc đó
vẫn đạt hết, vì nó sinh sự kiện kiểu khác.

### 4.2 Tái hiện
Viết một chương trình nhỏ in ra booking vi phạm:

```
07:24 TRỄ chuyến L1<07:12:53 từ trạm S100 thêm 6 phút
ERR R10: lên L17>07:09:27 lúc 07:22:21 nhưng sớm nhất chỉ có mặt lúc 07:28:17
   R10: đi bộ S101→S100 → [L1<07:12:53] S100 07:18:53 → S59 07:26:17 → [L17] S59 07:22:21 → ...
```

### 4.3 Nguyên nhân
Lúc **07:24** có tin "chuyến L1 trễ 6 phút **từ trạm S100**", nhưng xe đã **rời S100 lúc 07:12:53** rồi. Code cũ dời luôn
giờ ở S100 và các trạm sau, tức là **viết lại quá khứ**. R10 đã đi L1 và đã chuyển sang L17 lúc 07:22:21 (sự thật đã xảy ra);
sau khi dời giờ, lần chuyển tuyến đó "trở thành" không hợp lệ một cách vô lý.

### 4.4 Sửa
Sự kiện trễ lúc $T$ chỉ áp dụng từ **trạm đầu tiên mà xe chưa rời** ($dep \ge T$):

```java
int idx = e.fromIdx;
while (idx < trip.stopCount() && trip.dep[idx] < e.time) idx++;
if (idx == trip.stopCount()) { rep.note = "chuyến đã chạy xong ..."; break; }
trip.delayFrom(idx, e.delaySeconds);
```

Báo cáo ghi chú lại việc điều chỉnh (`ReplanReport.note`), để người dùng biết vì sao trạm bắt đầu trễ khác với họ nhập.

### 4.5 Phòng tái phát
- Test hồi quy tất định `delayCannotRewritePast`: R1 đã chuyển sang Y1, rồi có tin X1 trễ ở trạm đã rời.
  Giờ X1 tới H **không được đổi**, R1 vẫn trên Y1, checker 0 lỗi.
- Test ngẫu nhiên được mở rộng: một nửa sự kiện **nhắm thẳng** vào chuyến/trạm đang có khách (đúng kiểu đã lộ bug).
- **Đã kiểm chứng test có tác dụng:** cố tình xoá dòng `while` trên một bản sao code, test báo lỗi ngay. Kỹ thuật này
  gọi là *mutation testing*: một test tốt phải **đỏ** khi code sai.

**Bài học khi thuyết trình:** "Chúng em tìm ra bug nhờ benchmark có cột 'vi phạm', vì mọi kết quả đều chạy qua checker độc lập.
Sau đó chúng em biến bug thành test hồi quy và kiểm chứng test đó bắt được bug."

## 5. Chạy tay kịch bản chuyển tuyến

`scenarios/demo_transfer.txt`, $T_{tr} = 120$ s. Lịch rút gọn:

| Chuyến | Ghế | Lịch |
|---|---|---|
| X1 | 3 | P 08:00 → H 08:08 (rời 08:08:30) → R 08:15 |
| X2 | 3 | P 08:20 → H 08:28 → R 08:35 |
| Y1 | 2 | K 08:05 → H 08:11:30 → Q 08:19 → Z 08:24 |
| Y2 | 2 | K 08:20 → H 08:26:30 → Q 08:34 → Z 08:39 |
| Y3 | 3 | K 08:35 → H 08:41:30 → Q 08:49 → Z 08:54 |
| V1 | 2 | W 08:15 → Q 08:22 (W cách H 150 s đi bộ) |

**Ban đầu (Hardest-first):** R1 P→Q: X1 + Y1 (tới H 08:08, cộng 2 phút = 08:10 ≤ 08:11:30). R2 P→Z: X1 + Y1. R3 K→Q: Y2.
Y1 đoạn H–Q có 2/2 (R1 + R2).

**07:59 — X1 trễ 5 phút từ P** (xe chưa rời P nên áp dụng từ P). X1 tới H lúc 08:13.
$08{:}13 + 2' = 08{:}15 > 08{:}11{:}30$ nên R1, R2 lỡ Y1. Cả hai **chưa đi** (X1 giờ rời P 08:05 ≥ 07:59), nên đặt lại từ P:
- R1 (sẵn sàng sớm hơn, xếp trước): X1 + **Y2** (H 08:26:30), tới Q 08:34.
- R2: Y2 đoạn H–Q giờ đã 2/2 (R3 + R1), nên đi X1 + **Y3**, tới Z 08:54.
- Đi bộ H→W rồi V1? $08{:}13 + 120 + 150 = 08{:}17{:}30 > 08{:}15$ nên lỡ V1.

**08:12 — yêu cầu mới R4 P→Z (sẵn sàng 08:12):** X2 P 08:20 + Y3, tới Z 08:54.

**08:20 — đóng trạm Q:**
- R1 đã đi X1 (lên lúc 08:05 < 08:20), đang chờ Y2 ở H. Tìm tiếp từ H, nhưng đích Q đóng nên **DISRUPTED**.
- R3 lên Y2 tại K lúc 08:20, **không** sớm hơn 08:20 nên coi là chưa đi. Đặt lại từ K, đích đóng nên **STOP_CLOSED**.
- R2, R4 đi qua Q nhưng không xuống ở Q, nên **không bị đụng tới**.

**08:30 — mở lại Q:** thử lại người bị từ chối, trừ người DISRUPTED. R3: Y3 K 08:35 → Q 08:49 (Y3 có 3 ghế, đoạn K–H trống).
R1 vẫn DISRUPTED.

Sau **mỗi** sự kiện: checker 0 vi phạm, sổ ghế khớp với booking (test `transferScenarioEvents`).

Trạng thái lúc 08:20 (sau khi đóng Q) trên tab "Dòng thời gian". Vạch đỏ là thời điểm hiện tại; R1 DISRUPTED, R3 STOP_CLOSED,
R2 và R4 chờ ở H rồi đi Y3:

![Dòng thời gian sau sự kiện](img/07_transfer_timeline.png)

## 6. Số đo replan

Mỗi dòng 120 sự kiện (8 thành phố × 15 sự kiện), nhắm vào chuyến/trạm đang có khách:

| Trạm | Booking | Replan cục bộ TB | p95 | Lập lại toàn bộ TB | Bị ảnh hưởng TB / sự kiện | Vi phạm |
|---|---|---|---|---|---|---|
| 50 | 10 | 1.3 ms | 6.3 ms | 3.5 ms | 2.24 | 0 |
| 100 | 30 | 2.1 ms | 4.1 ms | 14.9 ms | 2.21 | 0 |
| 200 | 60 | 6.6 ms | 11.9 ms | 77.0 ms | 2.52 | 0 |

Mỗi sự kiện chỉ đụng tới khoảng 2–2.5 booking, bất kể tổng số booking, nên lợi ích của replan cục bộ **tăng theo quy mô**
(từ khoảng 3 lần ở 10 booking lên khoảng 12 lần ở 60 booking). Chi phí cố định còn lại chủ yếu là `rebuildConnections`
(sắp xếp lại) khi có trễ chuyến. Cải tiến có thể làm: chỉ xoá và chèn lại connection của chuyến bị trễ thay vì sắp lại tất cả.

## 7. Kiến trúc GUI

Mô hình **Model–View** đơn giản:

```
 MainWindow (View + điều khiển)      AppState (Model)                 Lõi
 ┌──────────────────────────┐  gọi  ┌───────────────────────┐  gọi  ┌──────────────┐
 │ nút Chạy, So sánh, Sinh, │ ────► │ load / run / compare / │ ────► │ Planner,     │
 │ ô sự kiện, bảng, tab     │       │ apply / nextScenario   │       │ Simulator,   │
 └──────────▲───────────────┘       └──────────┬────────────┘       │ Checker...   │
            │      fire() → refresh()          │                     └──────────────┘
            └──────────────────────────────────┘
   MapPanel / SeatPanel / TimelinePanel đọc AppState khi vẽ lại (paintComponent)
```

- **GUI không tự tính gì.** Mọi con số trên màn hình đến từ lõi; đề yêu cầu "All displayed decisions and measurements must
  come from the working program".
- `AppState.onChange(listener)` + `fire()`: mỗi khi trạng thái đổi, mọi panel vẽ lại. Đây là mẫu thiết kế **Observer**.
- `AppState` giữ một `Supplier<Scenario>` để **tải lại** kịch bản gốc (sự kiện làm thay đổi mạng; bấm Chạy lại thì cần dữ liệu sạch).
- **So sánh** chạy 3 planner trên **3 bản sao sạch** của kịch bản, không đụng vào trạng thái đang xem.

Ba hình vẽ đáp ứng đúng "WHAT YOUR GUI MUST SUPPORT" của đề:

| Đề yêu cầu | Ở đâu |
|---|---|
| Stop network | `MapPanel`: ô đường WFC, lộ trình tuyến (màu theo tuyến), trạm (to hơn nếu ≥ 3 tuyến), trạm đóng màu đỏ có X |
| Table of multiple passenger requests | Tab "Yêu cầu & hành trình": khách, đi, đến, sẵn sàng, lên xe, đến nơi, chờ, số lần đổi, hành trình / lý do |
| Colored journey lines | `MapPanel`: **mỗi khách một màu** (ô màu trong bảng khớp màu trên bản đồ), đi bộ là nét đứt, khách đang chọn nét dày có viền trắng và đánh dấu Đi/Đến |
| Departure and transfer timelines | Tab "Dòng thời gian": thanh chờ (xám), thanh đi xe (màu tuyến + tên chuyến), đi bộ (gạch chéo), vạch đỏ "bây giờ" (ảnh `img/02_spec_delay_timeline.png`) |
| Per-trip seat occupancy | Tab "Ghế theo đoạn": mỗi chuyến một hàng, mỗi đoạn một ô "đã đặt/sức chứa", màu xanh → cam → đỏ theo độ đầy; đoạn của khách đang chọn viền xanh |
| Live evidence: served/unserved, seat errors, query/replan latency | Thanh trạng thái: "Phục vụ x/y", "Checker: hợp lệ, 0 lỗi ghế", "Lập kế hoạch … ms", "Replan gần nhất … ms" |

## 8. Hướng dẫn dùng GUI khi demo

**Demo bắt buộc của đề (khoảng 1 phút):**
1. Bấm **Đề A18 (R1, R2)**, chọn planner **FIFO baseline**, bấm **▶ Chạy**.
2. Bảng: R1 đi T1 A→D 08:25, R2 đi T2 B→E 08:32. Bấm vào R2 để thấy hành trình trên bản đồ.
3. Tab **Ghế theo đoạn**: T1 đoạn A–B và B–D đều 1/1 (đỏ), D–E 0/1.
4. Bấm **Sự kiện kế tiếp của kịch bản (1)**: T2 trễ 10 phút. Nhật ký ghi "giữ nguyên [R2]". Tab **Dòng thời gian**
   có vạch "bây giờ 08:11", R2 tới 08:42.

**Câu hỏi "design decision":**
1. Bấm **Tranh chấp ghế**, bấm **So sánh 3 planner**: tab So sánh cho thấy FIFO 1/2, Hardest-first 2/2, Branch&Bound 2/2.
2. Chọn FIFO rồi Chạy: R1 "KHÔNG PHỤC VỤ: NO_SEAT". Chọn Hardest-first rồi Chạy: cả hai được phục vụ.

**Sự kiện tự nhập:** chọn loại sự kiện, nhập giờ "Lúc", chọn chuyến (chuyến đang có khách được đưa lên đầu danh sách, kèm số khách),
bấm **Áp dụng sự kiện**. Bấm vào một trạm trên bản đồ sẽ tự điền trạm đó vào ô sự kiện.

**Thành phố WFC:** chỉnh seed, số trạm, ghế/chuyến, số yêu cầu, khung giờ, rồi bấm **Sinh** → **▶ Chạy**.
Rê chuột lên trạm để xem tên và các tuyến đi qua. **Lưu kịch bản…** để chia sẻ đúng thành phố đó cho nhóm.

## 9. Chụp ảnh tự động

`App` nhận một "kịch bản thao tác" qua tham số dòng lệnh, chạy từng lệnh trên luồng giao diện (`invokeAndWait`),
rồi chụp cửa sổ ra PNG. Toàn bộ ảnh trong `docs/img/` được tạo bằng cách này, nên **ảnh chính là bằng chứng giao diện chạy được**:

```bash
java -cp out com.busplanner.gui.App --load demo_spec.txt --planner FIFO --run --select 1 \
     --tab 0 --screenshot docs/img/01_spec_plan.png --next --tab 2 --screenshot docs/img/02_spec_delay_timeline.png --exit
```

Lệnh hỗ trợ: `--dir`, `--load`, `--generate SEED STOPS CAP REQ [late]`, `--planner FIFO|Hardest|BB`, `--ledger array|tree`,
`--run`, `--compare`, `--next`, `--select N`, `--tab N`, `--screenshot FILE`, `--exit`.
Trên máy không có màn hình (server Linux) thì chạy qua `xvfb-run`.

## 10. Tự viết lại từ đầu

1. **`Event`** (factory method cho từng loại) và **`MinHeap<Event>`** theo `(time, seq)`. Kiểm tra: thêm 3 sự kiện lộn xộn, `poll` ra đúng thứ tự.
2. **`Simulator.put/remove`** với hai `HashMap<Integer, Set<Integer>>`. Kiểm tra: sau `remove`, sổ ghế về 0.
3. **`apply` cho `NEW_REQUEST`** (dễ nhất, chỉ cần `bookGreedy`).
4. **`apply` cho `CLOSE_STOP`** với chính sách "chưa đi → đặt lại từ đầu".
5. **`apply` cho `DELAY_TRIP`**: nhớ `rebuildConnections()` và nguyên tắc quá khứ không đổi.
6. **Trường hợp đang đi** (prefix + suffix, thử mọi trạm xuống phía trước).
7. Sau **mỗi** bước: `Checker.check` = rỗng, và `assertLedgerMatches`.
8. **GUI**: bắt đầu bằng `JFrame` + `MapPanel` chỉ vẽ trạm. Rồi thêm `JTable` + `AbstractTableModel`. Rồi `AppState` + `fire()`.
   Rồi `SeatPanel`, `TimelinePanel`. Cuối cùng là ô sự kiện.
9. **Chế độ chụp ảnh** để tự kiểm tra giao diện mà không cần bấm tay.

## 11. Câu hỏi thầy có thể hỏi

**Làm sao biết booking nào bị ảnh hưởng mà không duyệt hết?**
Chỉ mục ngược `byTrip`, `byStop`. Tra cứu tỉ lệ với số booking bị ảnh hưởng (trung bình khoảng 2.3), không phải tổng số booking.

**Vì sao không đặt lại tất cả cho đơn giản?**
(1) Chậm hơn 3–12 lần và càng tệ khi nhiều booking. (2) Quan trọng hơn: khách **đã được hứa** một hành trình; đặt lại tất cả có thể
đổi hành trình của người không liên quan. Đề cũng yêu cầu "update only the affected bookings where possible".

**Khách đang ngồi trên xe thì xử lý sao?**
Giữ phần đã đi, thử mọi trạm xuống phía trước còn mở, tìm phần còn lại bằng CSA, chọn phương án tới sớm nhất (mục 3).
Không có phương án thì `DISRUPTED`.

**Sự kiện trễ ở trạm xe đã rời thì sao?**
Không được viết lại quá khứ. Trễ chỉ áp dụng từ trạm đầu tiên xe chưa rời, có ghi chú trong báo cáo (mục 4).

**Vì sao dùng Swing mà không dùng JavaFX?**
JavaFX không còn nằm trong JDK, cần cài thêm. Swing có sẵn ở mọi JDK, và nhóm kiểm chứng được giao diện bằng ảnh chụp tự động.
Lõi tách hoàn toàn khỏi GUI (package `gui` chỉ gọi `AppState`), nên đổi framework không ảnh hưởng thuật toán.

**Vì sao event queue dùng heap mà không dùng danh sách đã sắp xếp?**
Sự kiện có thể được thêm **trong lúc chạy** (GUI nhập tay, hoặc sự kiện sinh sự kiện). Heap thêm $O(\log n)$, lấy nhỏ nhất $O(\log n)$;
danh sách sắp xếp phải chèn $O(n)$.
