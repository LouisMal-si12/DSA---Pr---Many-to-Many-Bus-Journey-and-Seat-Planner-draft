# 00 — Tổng quan dự án (cả nhóm đọc trước)

> Mục tiêu của file này: một người **chưa biết gì** về dự án đọc xong sẽ hiểu bài toán, hiểu mọi thuật ngữ,
> biết dữ liệu chạy qua những module nào, và biết phần của mình nối với phần của người khác ở đâu.
> Phần chi tiết từng thuật toán nằm trong 4 file `role*.md`.

## Mục lục
1. [Bài toán A18 nói gì](#1-bài-toán-a18-nói-gì)
2. [Từ điển thuật ngữ](#2-từ-điển-thuật-ngữ)
3. [Mô hình dữ liệu](#3-mô-hình-dữ-liệu)
4. [Quy tắc thời gian — phần dễ sai nhất](#4-quy-tắc-thời-gian--phần-dễ-sai-nhất)
5. [Kiến trúc: dữ liệu chạy qua các module thế nào](#5-kiến-trúc)
6. [Chia việc 4 role và "hợp đồng" giữa các role](#6-chia-việc-4-role-và-hợp-đồng-giữa-các-role)
7. [File kịch bản](#7-file-kịch-bản)
8. [Ba kịch bản demo và kết quả](#8-ba-kịch-bản-demo-và-kết-quả)
9. [Chiến lược kiểm thử](#9-chiến-lược-kiểm-thử)
10. [Câu hỏi bảo vệ của đề và câu trả lời](#10-câu-hỏi-bảo-vệ-của-đề-và-câu-trả-lời)
11. [Lộ trình cho fresher: tự dựng lại dự án từ đầu](#11-lộ-trình-cho-fresher)
12. [Kiến thức Java tối thiểu để đọc code này](#12-kiến-thức-java-tối-thiểu)

---

## 1. Bài toán A18 nói gì

Một thành phố có mạng xe buýt với **lịch chạy cố định** (timetable). Cùng một lúc có **nhiều hành khách**, mỗi người đi
từ một trạm khác nhau tới một trạm khác nhau (**many-to-many**). Hệ thống phải:

1. Tìm cho mỗi khách một **hành trình hợp lệ** (có thể phải **chuyển tuyến**, có thể **đi bộ** sang trạm gần).
2. **Giữ ghế** cho khách trên từng **đoạn** xe đi qua. Mỗi chuyến có **sức chứa** giới hạn. Hai khách không được giữ cùng một ghế.
3. Khi ghế hết: cho khách đi **phương án khác** hoặc báo **không phục vụ** kèm **mã lý do** (reason code).
4. Xử lý **sự kiện động**: chuyến bị trễ, trạm bị đóng, khách mới xuất hiện. Chỉ sửa **booking bị ảnh hưởng**.
5. **So sánh** với một baseline đơn giản (đặt chỗ theo thứ tự đến trước).

Ràng buộc tối thiểu của đề: ≥ 50 trạm, ≥ 5 tuyến, 5–10 yêu cầu. Bản mở rộng: ≥ 100 trạm, lịch dày hơn.
Bắt buộc có GUI: bản đồ, bảng yêu cầu, hành trình tô màu, dòng thời gian, mức chiếm ghế từng chuyến.

**Phần nhóm tự thêm:** thành phố được **sinh hoàn toàn** bằng Wave Function Collapse (WFC). Lịch chạy theo logic thật:
tần suất dày giờ cao điểm, xe chậm hơn khi kẹt, có thời gian dừng trạm. Đi bộ chuyển tuyến tính bằng A\*.

## 2. Từ điển thuật ngữ

| Thuật ngữ | Tiếng Anh | Nghĩa trong dự án | Lớp Java |
|---|---|---|---|
| Trạm | Stop | Điểm xe dừng; có toạ độ ô trên bản đồ | `model.Stop` |
| Tuyến | Line | Một lộ trình cố định, ví dụ `L3`. Một tuyến có nhiều chuyến | chuỗi `Trip.line` |
| Chuyến | Trip | Một lần xe chạy cụ thể, ví dụ `L3>07:12` (tuyến L3, chiều đi, rời bến 07:12) | `model.Trip` |
| Đoạn | Segment | Quãng giữa hai trạm liên tiếp của một chuyến. Chuyến có $n$ trạm thì có $n-1$ đoạn | chỉ số `segIdx` |
| Connection | Connection | Một đoạn kèm giờ rời và giờ đến. Đây là đơn vị của thuật toán CSA | `model.Connection` |
| Đường đi bộ | Footpath | Đi bộ giữa hai trạm gần nhau (≤ 400 m), có thời gian đi bộ | `model.Footpath` |
| Yêu cầu | Request | Khách muốn đi từ `origin` tới `dest`, sẵn sàng từ `earliestDep` | `model.Request` |
| Chặng | Leg | Một phần hành trình: đi xe (RIDE) hoặc đi bộ (WALK) | `model.Leg` |
| Hành trình | Itinerary | Danh sách chặng theo thứ tự thời gian | `model.Itinerary` |
| Booking | Booking | Kết quả cho một yêu cầu: có hành trình (đã giữ ghế) hoặc bị từ chối kèm lý do | `model.Booking` |
| Mã lý do | Reason | `NO_ROUTE`, `NO_SEAT`, `STOP_CLOSED`, `INVALID_REQUEST`, `DISRUPTED` | `model.Reason` |
| Sổ ghế | Seat ledger | Bảng đếm số ghế đã giữ trên từng đoạn của từng chuyến | `seats.SeatLedger` |
| Planner | Planner | Chiến lược điều phối cả lô yêu cầu (FIFO, Hardest-first, Branch&Bound) | `coord.*` |
| Sự kiện | Event | Trễ chuyến / đóng trạm / mở lại trạm / yêu cầu mới | `sim.Event` |
| Replan | Replan | Lập lại kế hoạch cho những booking bị sự kiện ảnh hưởng | `sim.Simulator` |
| Checker | Checker | Bộ kiểm tra độc lập: tự đếm lại mọi thứ, không tin kết quả của solver | `check.Checker` |

Các mã lý do:

| Mã | Khi nào |
|---|---|
| `NO_ROUTE` | Kể cả khi mọi xe đều trống vẫn không có hành trình (hết chuyến, mạng không nối được) |
| `NO_SEAT` | Có hành trình nếu xe trống, nhưng mọi hành trình khả thi đều hết ghế ở ít nhất một đoạn |
| `STOP_CLOSED` | Trạm đi hoặc trạm đến đang bị đóng |
| `INVALID_REQUEST` | Dữ liệu sai (đi = đến, trạm không tồn tại) |
| `DISRUPTED` | Khách **đang đi giữa đường** thì gặp sự cố và không còn cách nào đi tiếp |

## 3. Mô hình dữ liệu

```
Network ─┬─ stops: List<Stop>                 Stop(id, name, x, y, closedFrom)
         ├─ trips: List<Trip>                 Trip(id, name, line, capacity, stops[], arr[], dep[])
         ├─ footpathsFrom: List<List<Footpath>>   danh sách kề: footpathsFrom[s] = các đường đi bộ từ s
         ├─ connections: List<Connection>    (sinh ra từ trips, đã SẮP XẾP theo giờ rời)
         ├─ minTransfer: int                  thời gian chuyển tuyến tối thiểu (giây)
         └─ map: CityMap (có thể null)        lưới ô đường do WFC sinh, chỉ để vẽ + tính đi bộ

Request(id, name, origin, dest, earliestDep)
   │  planner quyết định
   ▼
Booking ─┬─ served:   Itinerary = [Leg, Leg, ...]   Leg = RIDE(trip, boardIdx, alightIdx) | WALK(from, to, seconds)
         └─ unserved: Reason
```

Bốn điều cần nhớ:

- **Thời gian luôn là số nguyên giây tính từ 00:00.** Ví dụ 08:05 = $8 \times 3600 + 5 \times 60 = 29100$.
  Lớp `Time` chỉ dùng để đổi qua lại chuỗi `"HH:MM"`.
- **Một chặng RIDE chỉ lưu tham chiếu tới Trip và hai chỉ số** (`boardIdx`, `alightIdx`), không lưu giờ. Giờ được đọc
  trực tiếp từ `trip.dep[boardIdx]` và `trip.arr[alightIdx]`. Vì vậy khi chuyến bị trễ, mọi hành trình dùng chuyến đó
  **tự cập nhật giờ** mà không phải sửa gì.
- **Khách lên ở trạm thứ $b$, xuống ở trạm thứ $a$ thì chiếm các đoạn $b, b+1, \dots, a-1$.**
  Ví dụ T1 có các trạm A(0), B(1), D(2), E(3). Khách đi A→D chiếm đoạn 0 (A–B) và đoạn 1 (B–D), không chiếm đoạn 2 (D–E).
  Đây là lý do sổ ghế phải đếm theo **đoạn**, không theo cả chuyến.
- `Connection` là **một đoạn của một chuyến**: `c.from() = trip.stops[segIdx]`, `c.to() = trip.stops[segIdx+1]`,
  `c.dep() = trip.dep[segIdx]`, `c.arr() = trip.arr[segIdx+1]`.

## 4. Quy tắc thời gian — phần dễ sai nhất

Ba thành phần dùng **chung** một bộ quy tắc: CSA (tìm đường), Checker (kiểm tra) và Simulator (replan).
Nếu ba bên hiểu khác nhau thì checker sẽ báo lỗi một hành trình mà CSA cho là đúng.

Ký hiệu: $T_{tr}$ = `minTransfer` (mặc định 120 giây), $w$ = thời gian đi bộ thuần của một footpath,
$t_0$ = `earliestDep` của khách.

| Tình huống | Điều kiện để lên chuyến tiếp theo (giờ rời $dep$) |
|---|---|
| Chặng xe đầu tiên, lên ngay tại origin | $dep \ge t_0$ |
| Đi bộ từ origin sang trạm khác rồi lên xe (chưa đi xe nào) | $dep \ge t_0 + w$ |
| Xuống xe rồi lên xe khác **tại cùng trạm** | $dep \ge arr_{truoc} + T_{tr}$ |
| Xuống xe, **đi bộ** sang trạm khác rồi lên xe | $dep \ge arr_{truoc} + T_{tr} + w$ |
| Xuống xe rồi **đi bộ tới đích** (không lên xe nữa) | giờ tới đích $= arr_{truoc} + w$ |
| **Ngồi tiếp** trên cùng một chuyến qua trạm | không cần điều kiện gì (vẫn ở trên xe) |

**Ví dụ tính tay** (kịch bản `demo_transfer`): R1 đi X1 tới H lúc 08:08:00, muốn nối sang Y1 rời H lúc 08:11:30.

$$08{:}08{:}00 + T_{tr} = 08{:}08{:}00 + 120\,s = 08{:}10{:}00 \le 08{:}11{:}30 \Rightarrow \text{kịp}$$

Nếu X1 trễ 5 phút thì X1 tới H lúc 08:13:00:

$$08{:}13{:}00 + 120\,s = 08{:}15{:}00 > 08{:}11{:}30 \Rightarrow \text{lỡ Y1, phải đặt lại}$$

**Trạm đóng phụ thuộc thời gian:** `Stop.closedFrom` lưu thời điểm bắt đầu đóng. Một hoạt động (lên, xuống, đi bộ tới)
tại thời điểm $t$ bị cấm khi $t \ge closedFrom$. Hoạt động **trong quá khứ** (trước lúc đóng) vẫn hợp lệ.
Xe vẫn **chạy ngang qua** trạm đóng, khách ngồi trên xe đi tiếp bình thường.

**Quá khứ không đổi:** sự kiện "trễ chuyến" lúc $T$ chỉ được dời giờ của những trạm mà xe **chưa rời** tại thời điểm $T$
(xem role 4, mục "câu chuyện con bug").

## 5. Kiến trúc

```
                 ┌────────────────── Role 1 ──────────────────┐
  GenParams ───► │ WFC → Union-Find → đặt trạm → BFS vạch tuyến│
  (seed, số trạm)│ → lịch chạy → A* đi bộ  ⇒  Network          │ ◄─── ScenarioIO (đọc file .txt)
                 └───────────────────────┬────────────────────┘
                                         │ Network + List<Request>
                 ┌───────── Role 2 ──────▼──────────┐
                 │ CsaRouter.route(origin, dest,    │  hỏi "còn ghế không?"  ┌──── Role 3 ─────┐
                 │   start, ledger, excludedTrips)  │ ─────────────────────► │ SeatLedger      │
                 │ AlternativeFinder.find(r, k)     │                        │ (mảng / segtree)│
                 └───────────────┬──────────────────┘                        │ ReservationMgr  │
                                 │ Itinerary                                  │ (rollback)      │
                 ┌───────────────▼──────── Role 3 ───────────────┐            └───────▲─────────┘
                 │ Planner: FIFO | Hardest-first | Branch&Bound   │── reserve/release ─┘
                 └───────────────┬────────────────────────────────┘
                                 │ PlanResult (List<Booking>)
                 ┌───────────────▼──────── Role 4 ───────────────┐
                 │ Simulator: event queue (min-heap) + chỉ mục    │──► Checker (Role 1) kiểm tra lại
                 │ ngược trip/stop→booking + replan cục bộ        │    sau MỖI sự kiện
                 └───────────────┬────────────────────────────────┘
                                 │
                 ┌───────────────▼──────── Role 4 ───────────────┐
                 │ GUI Swing: AppState (model) + MapPanel,        │
                 │ SeatPanel, TimelinePanel, bảng, sự kiện        │
                 └────────────────────────────────────────────────┘
```

Nguyên tắc thiết kế:
- **GUI không chứa thuật toán.** GUI chỉ gọi `AppState`, `AppState` gọi lõi. Muốn đổi GUI (ví dụ sang JavaFX) không phải sửa lõi.
- **Interface tách cài đặt.** `SeatLedger` có hai cài đặt (mảng, segment tree), `Planner` có ba cài đặt.
  Benchmark so sánh chúng trên cùng dữ liệu.
- **Checker độc lập.** Checker không gọi CSA, không dùng SeatLedger. Nó tự đếm lại từ dữ liệu gốc.
  Nếu solver sai, checker phải bắt được (đã có test cố tình cài lỗi để chứng minh).

## 6. Chia việc 4 role và "hợp đồng" giữa các role

| Role | Package / file chính | Thuật toán & cấu trúc dữ liệu thể hiện | Tài liệu |
|---|---|---|---|
| **1. Map + dữ liệu + checker** | `gen/*`, `io/*`, `check/Checker`, `ds/UnionFind` | WFC + backtracking (stack), lan truyền (queue), Union-Find, BFS, A\* (min-heap), Checker | [role1](role1-map-du-lieu.md) |
| **2. Tìm hành trình** | `routing/*`, `model/Connection` | Connection Scan Algorithm, sắp xếp, danh sách liên kết truy vết, stack, BFS trên tập loại trừ | [role2](role2-tim-hanh-trinh.md) |
| **3. Ghế + điều phối** | `seats/*`, `coord/*`, `ds/SegmentTree` | Mảng đếm, segment tree + lazy, rollback bằng stack, FIFO (queue), Hardest-first (heap), Branch&Bound | [role3](role3-ghe-dieu-phoi.md) |
| **4. Sự kiện + GUI** | `sim/*`, `gui/*`, `app/*` | Event queue (min-heap), chỉ mục ngược (HashMap), replan cục bộ, Swing | [role4](role4-su-kien-gui.md) |

"Hợp đồng" (các hàm role này gọi của role kia). Đừng đổi chữ ký các hàm này mà không báo cả nhóm:

```java
// Role 1 cung cấp
Network   CityGenerator(GenParams).generate()
Scenario  ScenarioIO.load(Path)
List<String> Checker.check(Network, Collection<Booking>)     // rỗng = hợp lệ

// Role 2 cung cấp
Itinerary CsaRouter.route(int origin, int dest, int startTime, SeatLedger ledgerOrNull, Set<Integer> excludedTripsOrNull)
List<Itinerary> AlternativeFinder.find(Request, int k, SeatLedger ledgerOrNull)

// Role 3 cung cấp
boolean   ReservationManager.reserve(Itinerary)   // tất cả hoặc không gì cả
void      ReservationManager.release(Itinerary)
PlanResult Planner.plan(List<Request>, ReservationManager)
Booking   Planner.bookGreedy(Request, ReservationManager)

// Role 4 cung cấp
ReplanReport Simulator.apply(Event)
```

## 7. File kịch bản

Kịch bản là file văn bản, mỗi dòng một lệnh. Viết tay được, đọc được khi chấm bài. Ví dụ đầy đủ: `scenarios/demo_spec.txt`.

```
NAME demo-spec
MIN_TRANSFER 120                         # giây
STOP A 1 1                               # tên, toạ độ ô x y (để vẽ)
TRIP T1 L1 1 A@08:05 B@08:10 D@08:25     # chuyến, tuyến, sức chứa, trạm@giờ ...
TRIP X1 X 3 P@08:00 H@08:08-08:08:30     # trạm@giờĐến-giờĐi khi có thời gian dừng
FOOT2 H W 150                            # đi bộ hai chiều H <-> W 150 giây (FOOT = một chiều)
REQ R1 A D 08:00                         # khách, đi, đến, sẵn sàng
EVENT 08:11 DELAY T2 B 10                # lúc 08:11, T2 trễ 10 phút từ trạm B
EVENT 08:20 CLOSE Q                      # đóng trạm Q
EVENT 08:30 REOPEN Q                     # mở lại trạm Q
EVENT 08:12 REQ R4 P Z 08:12             # yêu cầu mới phát sinh
```

Thành phố sinh bằng WFC có thể **lưu** ra file (nút "Lưu kịch bản…" trong GUI). File lưu kèm bản đồ (`MAP`/`ROW`)
và lộ trình tuyến (`LINEPATH`), để nhóm chia sẻ đúng một thành phố cho nhau. Viết sai cú pháp thì chương trình báo lỗi kèm **số dòng**.

## 8. Ba kịch bản demo và kết quả

Output đầy đủ: [`demo-output.txt`](demo-output.txt). Chạy lại bằng `./scripts/run-demo.sh`.

### 8.1 Kịch bản của đề (`demo_spec.txt`)
T1 (1 ghế): A 08:05 → B 08:10 → D 08:25 → E 08:27. T2 (1 ghế): B 08:12 → C 08:22 → E 08:32.

| Khách | Hành trình | Đến nơi |
|---|---|---|
| R1 A→D | [T1] A 08:05 → D 08:25 | 08:25 |
| R2 B→E | [T2] B 08:12 → E 08:32 (T1 đoạn B–D đã đầy vì R1) | 08:32 |

Sự kiện 08:11: T2 trễ 10 phút từ B. R2 **giữ nguyên** hành trình (vẫn hợp lệ), giờ đến tự đổi thành 08:42.
R1 không bị đụng tới. Checker: 0 vi phạm.

![Kịch bản đề](img/01_spec_plan.png)

### 8.2 Tranh chấp ghế (`demo_conflict.txt`)
Cùng mạng, nhưng R2 gửi yêu cầu **trước** R1:

| Planner | R2 (B→E) | R1 (A→D) | Phục vụ |
|---|---|---|---|
| FIFO | T1 B→E (đến 08:27) | **NO_SEAT** (T1 đoạn B–D đã bị R2 giữ) | 1/2 |
| Hardest-first | T2 B→E (đến 08:32) | T1 A→D | **2/2** |
| Branch&Bound | T2 | T1 | **2/2** |

Vì sao: R1 chỉ có **1** phương án (T1), còn R2 có **2** (T1 hoặc T2). Xếp người ít lựa chọn trước thì cả hai đều đi được.
R2 đến muộn hơn 5 phút, đổi lại R1 có chuyến. Đây là câu trả lời cho "design decision to defend" của đề.

![So sánh planner](img/03_conflict_compare.png)

### 8.3 Chuyển tuyến + sự cố (`demo_transfer.txt`)
Hai tuyến X (P→H→R) và Y (K→H→Q→Z) cắt nhau ở H.

| Thời điểm | Sự kiện | Kết quả |
|---|---|---|
| ban đầu | — | R1: X1 + Y1 (chuyển ở H), R2: X1 + Y1, R3: Y2. Phục vụ 3/3 |
| 07:59 | X1 trễ 5 phút từ P | R1, R2 lỡ Y1 ở H → R1 sang Y2; R2 sang **Y3** vì Y2 đoạn H–Q đã đầy (R1 + R3) |
| 08:12 | Yêu cầu mới R4 P→Z | X2 + Y3 |
| 08:20 | Đóng trạm Q | R1 đang chờ ở H (đã đi X1) mà đích đóng → **DISRUPTED**; R3 chưa đi → **STOP_CLOSED**; R2, R4 không xuống ở Q nên không bị đụng tới |
| 08:30 | Mở lại Q | R3 được phục vụ lại bằng Y3. R1 vẫn DISRUPTED (đang ở giữa đường, không đặt lại từ origin) |

Checker sau mỗi sự kiện: 0 vi phạm.

![Sự kiện và ghế](img/04_transfer_events_seats.png)

## 9. Chiến lược kiểm thử

Chạy `./scripts/run-tests.sh`. Kết quả hiện tại: **26/26 đạt** (khoảng 7 giây).

| Loại test | Ý tưởng | Ví dụ |
|---|---|---|
| So với cài đặt chuẩn | Cấu trúc dữ liệu tự viết phải cho cùng kết quả với `java.util` | `MinHeap` vs `PriorityQueue` trên 20 000 thao tác ngẫu nhiên |
| So với cài đặt tham chiếu | Viết một thuật toán **khác hẳn**, chậm nhưng hiển nhiên đúng, rồi so | CSA vs `ReferenceRouter` (thả lỏng lặp kiểu Bellman-Ford) trên 300 truy vấn |
| So với vét cạn | Thuật toán tối ưu phải bằng vét cạn trên dữ liệu nhỏ | Branch&Bound vs Brute force trên 25 instance |
| Bất biến (invariant) | Điều luôn đúng dù chạy gì | Sau mọi sự kiện ngẫu nhiên: checker = 0 lỗi **và** sổ ghế = đếm lại từ booking |
| Kịch bản cố định | Kết quả biết trước, kiểm tra từng con số | Kịch bản đề: R2 phải tới E lúc 08:32 |
| Checker phải bắt lỗi | Cố tình đưa dữ liệu sai vào checker | Hai khách cùng ngồi một ghế → phải báo "sức chứa" |
| Test hồi quy | Mỗi bug tìm được thành một test | "Sự kiện trễ không được sửa quá khứ" |

**Đã kiểm chứng test có tác dụng:** khi cố tình gỡ bản sửa của bug "sửa quá khứ", test tương ứng báo lỗi ngay
(kỹ thuật này gọi là *mutation testing*).

## 10. Câu hỏi bảo vệ của đề và câu trả lời

**"Chọn hành trình sớm nhất cho từng người có luôn tối đa số khách được phục vụ không?"**
Không. Phản ví dụ: kịch bản 8.2. Hành trình sớm nhất của R2 (T1) chiếm đúng ghế mà R1 cần, trong khi R2 còn T2.
Benchmark khung "cuối ngày" (ghế khan hiếm): FIFO phục vụ trung bình 7.93/10, Hardest-first và Branch&Bound 8.20/10
(50 trạm, 1 ghế). Xem [benchmark.md](benchmark.md).

**"Những sự kiện / đoạn nào cần theo dõi sức chứa khi khách lên xuống ở các trạm khác nhau?"**
Theo dõi theo **đoạn** (giữa hai trạm liên tiếp), vì một ghế được dùng lại khi khách trước xuống.
Khách lên ở $b$, xuống ở $a$ chiếm đoạn $[b, a-1]$. Kiểm tra còn ghế chính là truy vấn **max trên một khoảng**,
còn giữ ghế là **cộng trên một khoảng**. Đó là lý do có segment tree (role 3).

**"Làm sao điều phối khi các hành trình nhanh nhất của từng người xung đột trên một chuyến ít ghế?"**
Ba cấp độ, đánh đổi chất lượng và thời gian tính: FIFO (nhanh nhất, kém nhất khi khan hiếm) →
Hardest-first (heuristic, rẻ) → Branch&Bound (tối ưu trong tập ứng viên, tốn thời gian gấp khoảng 2–13 lần
Hardest-first theo benchmark: khoảng 0.2 giây với 60 khách khi giới hạn 400 000 nút; trong GUI giới hạn mặc định là
3 triệu nút nên có thể mất khoảng 1 giây).

**"Replan có cập nhật chỉ những booking bị ảnh hưởng không?"**
Có. Chỉ mục ngược `trip → booking` và `stop → booking` lấy ra đúng những booking liên quan.
Benchmark: trung bình 2.2–2.5 booking bị ảnh hưởng mỗi sự kiện. Replan cục bộ nhanh hơn lập lại toàn bộ khoảng 3–12 lần.

## 11. Lộ trình cho fresher

Muốn tự dựng lại dự án từ con số 0? Làm theo thứ tự này. Mỗi bước có test chạy được ngay, đừng nhảy bước.

| Bước | Việc | Kiểm tra xong khi | Role đọc |
|---|---|---|---|
| 1 | Viết `LinkedQueue`, `ArrayStack`, `MinHeap` | Test so với `ArrayDeque`/`PriorityQueue` đạt | 1, 3 |
| 2 | Viết `model/*` + `Time` | `Time.parse("08:05") == 29100` | cả nhóm |
| 3 | Viết `ScenarioIO.parse` cho STOP/TRIP/REQ | Nạp được `demo_spec.txt` | 1 |
| 4 | Viết `CsaRouter` **không** ghế, **không** đi bộ | R1 tới D lúc 08:25 | 2 |
| 5 | Thêm `minTransfer`, footpath vào CSA | Test chuyển tuyến 1 phút bị từ chối | 2 |
| 6 | Viết `ArraySeatLedger` + `ReservationManager` | Test rollback đạt | 3 |
| 7 | CSA có ghế (`ledger != null`) | R2 bị đẩy sang T2 | 2 + 3 |
| 8 | `Checker` | Bắt được hai khách cùng ghế | 1 |
| 9 | `FifoPlanner`, `HardestFirstPlanner` | Kịch bản tranh chấp: 1/2 và 2/2 | 3 |
| 10 | `Simulator` + `Event` | Kịch bản chuyển tuyến chạy đúng từng sự kiện | 4 |
| 11 | WFC + `CityGenerator` | Bản đồ khớp mép, liên thông, ≥ 50 trạm | 1 |
| 12 | `SegmentTree` + `BranchAndBoundPlanner` | Bằng brute force trên instance nhỏ | 3 |
| 13 | GUI | Ảnh chụp giống `docs/img/` | 4 |
| 14 | Benchmark | `bench/results.md` có số liệu, 0 lỗi | cả nhóm |

## 12. Kiến thức Java tối thiểu

Nếu đã lâu không viết Java, đây là những gì cần biết để đọc được toàn bộ code. Mỗi mục có ví dụ **lấy từ chính dự án**.

| Khái niệm | Ý nghĩa ngắn | Ví dụ trong dự án |
|---|---|---|
| `final` trên trường | Gán một lần trong constructor, không đổi được nữa | `public final int capacity;` trong `Trip` |
| `static` | Thuộc về lớp, không cần tạo đối tượng | `Time.parse("08:05")`, `Checker.check(...)` |
| Generic `<T>` | Viết một lần, dùng cho mọi kiểu | `LinkedQueue<Integer>`, `MinHeap<Event>` |
| `interface` | "Hợp đồng": liệt kê hàm phải có, chưa có thân hàm | `SeatLedger` có 2 cài đặt: `ArraySeatLedger`, `SegmentTreeSeatLedger` |
| `abstract class` | Lớp cha có sẵn một phần code, lớp con viết phần còn lại | `Planner` có sẵn `bookGreedy`; lớp con viết `plan` |
| `default` method trong interface | Hàm có sẵn thân trong interface | `SeatLedger.canRide(...)` dùng `maxOccupied` |
| Lớp lồng `static` | Lớp nhỏ chỉ dùng nội bộ | `CsaRouter.Pred`, `WfcGenerator.Decision` |
| `enum` | Tập giá trị cố định | `Reason { NO_ROUTE, NO_SEAT, ... }`, `Leg.Kind { RIDE, WALK }` |
| Factory method | Hàm `static` thay cho constructor, đặt tên rõ nghĩa | `Leg.ride(...)`, `Leg.walk(...)`, `Booking.served(...)`, `Event.delay(...)` |
| Lambda `x -> ...` | Hàm ngắn viết tại chỗ | `byTrip.computeIfAbsent(id, k -> new HashSet<>())` |
| `Comparator.comparingInt(...).thenComparingInt(...)` | So sánh theo nhiều khoá lần lượt | sắp connection theo `(dep, arr, trip, segIdx)` trong `Network` |
| `Map.computeIfAbsent(key, f)` | Lấy giá trị; nếu chưa có thì tạo bằng `f` rồi lưu | tạo mảng ghế lười trong `ArraySeatLedger` |
| `HashMap` / `HashSet` | Tra cứu trung bình $O(1)$ theo khoá | chỉ mục ngược `trip → booking` |
| `@SuppressWarnings("unchecked")` | Báo trình biên dịch "tôi biết ép kiểu này an toàn" | ép `Object[]` về `T` trong `ArrayStack` |
| Bit mask `&`, `\|`, `<<` | Lưu nhiều cờ đúng/sai trong một số nguyên | `wave[c]` của WFC: bit $t$ = ô còn có thể là tile $t$ |
| `try { ... } finally { ... }` | Khối `finally` luôn chạy, kể cả khi `return` | `Simulator.complete` luôn trả ghế tạm |
| `SwingUtilities.invokeLater/invokeAndWait` | Mọi thao tác giao diện phải chạy trên luồng giao diện (EDT) | `App.runScript` |

Hai lỗi người mới hay gặp khi đọc code này:
- **`==` so sánh tham chiếu, không so sánh nội dung.** So chuỗi phải dùng `.equals`. Trong dự án, `l.trip == t` là **cố ý** so tham chiếu
  (cùng một đối tượng Trip).
- **Số nguyên chia số nguyên ra số nguyên.** `150 / 60 = 2`, không phải 2.5. Vì vậy code thời gian dùng giây nguyên
  và chỉ đổi ra phút (`/ 60.0`) khi in.
