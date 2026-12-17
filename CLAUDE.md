# CLAUDE.md — BusSeatPlanner (DSA đề A18)

File này là **nguồn ngữ cảnh gốc** cho mọi phiên làm việc với Claude về đồ án này (Claude Code, chat trong Project, chat mới).
Đọc hết file này trước khi trả lời hoặc sửa code. Nếu thông tin ở đây mâu thuẫn với code, **code thắng**: báo lại để sửa file này.

---

## 1. Dự án

- Môn **Data Structures and Algorithms** (Java), International University – VNU-HCMC. Nhóm 4 người.
- Đề **A18 – Many-to-Many Bus Journey and Seat Planner**: nhiều hành khách đi giữa các cặp trạm khác nhau trên mạng xe buýt có lịch chạy.
  Hệ thống tìm hành trình hợp lệ (chuyển tuyến, đi bộ), giữ ghế theo **từng đoạn** với sức chứa giới hạn, xử lý sự kiện động
  (trễ chuyến, đóng/mở trạm, yêu cầu mới) và **chỉ replan booking bị ảnh hưởng**, so sánh với baseline đặt chỗ theo thứ tự (FIFO).
- Ràng buộc của đề: ≥ 50 trạm, ≥ 5 tuyến, 5–10 yêu cầu; GUI có bản đồ, bảng yêu cầu, hành trình tô màu, dòng thời gian, mức chiếm ghế từng chuyến.
- Phần riêng của nhóm: thành phố **sinh hoàn toàn bằng Wave Function Collapse (WFC)**, lịch chạy theo logic thực tế, đi bộ chuyển tuyến bằng **A\***.

## 2. Hai repo — không được nhầm

| Repo | Vai trò |
|---|---|
| `LouisMal-si12/DSA---Pr---Many-to-Many-Bus-Journey-and-Seat-Planner-draft` | **Bản mẫu tham chiếu** (repo chứa file này). Đã chạy, đã kiểm thử. Dùng để đối chiếu, không sửa tuỳ tiện. |
| `LouisMal-si12/DSA---Pr---Many-to-Many-Bus-Journey-and-Seat-Planner` | **Repo nhóm tự viết lại**. Khi review code nhóm, so với bản mẫu và với "hợp đồng" ở mục 6. |

- Không tự push, merge, force-push hay đổi lịch sử git khi chưa được người dùng đồng ý trong chat.
  Không bao giờ yêu cầu, ghi ra hoặc lặp lại token/mật khẩu.

## 3. Lệnh (đã chạy thử, chạy từ thư mục gốc repo)

Yêu cầu: JDK 11+. Không có thư viện ngoài.

```bash
./scripts/run-tests.sh          # 26 test, ~5–7 giây; exit code ≠ 0 nếu có test lỗi
./scripts/run-demo.sh           # 3 kịch bản demo trên console
./scripts/run-gui.sh            # GUI Swing
./scripts/run-bench.sh --quick  # benchmark nhanh, ghi bench/results.md (bỏ --quick: bản đầy đủ, vài phút)
java -jar dist/BusSeatPlanner.jar   # GUI từ jar dựng sẵn
```

- `scripts/build.sh` biên dịch `src/main/java` + `src/test/java` vào `out/` với `javac --release 11`.
- Windows: các file `.bat` tương ứng (chưa chạy thử trên Windows thật).
- Maven: `pom.xml` có sẵn (`mvn compile exec:java`) nhưng **chưa chạy thử**.
- VS Code: đổi tên `vscode-config/` thành `.vscode/` để có cấu hình Run.
- Main class: `com.busplanner.gui.App`, `com.busplanner.app.DemoMain`, `com.busplanner.app.BenchmarkMain`, `com.busplanner.AllTests` (trong `src/test/java`).
- GUI có chế độ kịch bản tự động để chụp ảnh: `App --load demo_spec.txt --planner FIFO --run --select 1 --tab 0 --screenshot out.png --exit`.

**Trước khi báo "xong" bất kỳ thay đổi code nào: chạy `./scripts/run-tests.sh` và phải ra `26 đạt, 0 lỗi`** (hoặc nhiều hơn nếu thêm test).

## 4. Cấu trúc

```
src/main/java/com/busplanner/
  ds/       LinkedQueue, ArrayStack, MinHeap, UnionFind, SegmentTree (lazy)       — tự cài, không dùng java.util thay thế
  model/    Stop, Trip, Connection, Footpath, Request, Leg, Itinerary, Booking, Reason, Network, CityMap, Time
  gen/      WfcGenerator, RoadGraph (Union-Find, BFS), AStarWalker, CityGenerator, GenParams, RequestGenerator   — Role 1
  io/       Scenario, ScenarioIO (file kịch bản .txt)                                                          — Role 1
  check/    Checker (kiểm tra độc lập)                                                                         — Role 1
  routing/  CsaRouter (Connection Scan Algorithm), AlternativeFinder (k phương án)                             — Role 2
  seats/    SeatLedger, ArraySeatLedger, SegmentTreeSeatLedger, ReservationManager                             — Role 3
  coord/    Planner, FifoPlanner, HardestFirstPlanner, BranchAndBoundPlanner, PlanResult                       — Role 3
  sim/      Event, Simulator, ReplanReport                                                                     — Role 4
  gui/      App, MainWindow, AppState, MapPanel, SeatPanel, TimelinePanel, Palette                             — Role 4
  app/      DemoMain, BenchmarkMain, Printer, Console
src/test/java/com/busplanner/   AllTests (26 test, không dùng JUnit), ReferenceRouter
scenarios/  demo_spec.txt (kịch bản bắt buộc của đề), demo_conflict.txt, demo_transfer.txt
docs/       00-tong-quan.md, role1..role4 *.md, benchmark.md, demo-output.txt, img/
```

Luồng dữ liệu: `CityGenerator`/`ScenarioIO` → `Network` + `List<Request>` → `Planner` (gọi `CsaRouter` + `ReservationManager`) →
`PlanResult` → `Simulator` (sự kiện, replan) → `Checker` sau mỗi bước → GUI đọc qua `AppState`.

## 5. Bất biến và quy tắc thiết kế — không được phá

1. **Thời gian luôn là `int` số giây tính từ 00:00.** `Time.parse("08:05") == 29100`. Không lưu giờ dạng `String` trong model.
2. **Ghế tính theo đoạn.** Lên ở chỉ số $b$, xuống ở $a$ thì chiếm các đoạn $b, \dots, a-1$. Kiểm tra còn ghế = max trên khoảng; giữ ghế = cộng trên khoảng.
3. **`Connection` chỉ giữ `(trip, segIdx)`** và đọc `dep`/`arr` trực tiếp từ `Trip`. `Leg` RIDE cũng chỉ giữ `(trip, boardIdx, alightIdx)`.
   Nhờ vậy khi chuyến bị trễ, mọi hành trình tự cập nhật giờ. Sau khi đổi giờ chuyến phải gọi `network.rebuildConnections()`.
4. **Quy tắc thời gian** (CSA, Checker, Simulator dùng chung; $T_{tr}$ = `minTransfer`, mặc định 120 s; $w$ = thời gian đi bộ):
   - Lên xe đầu tại origin: $dep \ge t_0$. Đi bộ từ origin rồi lên xe: $dep \ge t_0 + w$.
   - Chuyển tuyến tại cùng trạm: $dep \ge arr + T_{tr}$. Xuống xe, đi bộ, lên xe khác: $dep \ge arr + T_{tr} + w$.
   - Xuống xe rồi đi bộ tới đích: đến lúc $arr + w$. Ngồi tiếp trên cùng chuyến: không cần điều kiện.
5. **Trạm đóng phụ thuộc thời gian** (`Stop.closedFrom`): cấm lên/xuống/đi bộ tới tại thời điểm $t \ge$ `closedFrom`. Xe vẫn chạy ngang qua trạm đóng.
6. **Quá khứ không đổi.** Sự kiện trễ lúc $T$ chỉ áp dụng từ trạm đầu tiên có $dep \ge T$. Đây là một bug thật đã gặp; có test `delayCannotRewritePast`.
7. **Giữ ghế "tất cả hoặc không"** qua `ReservationManager` (rollback bằng stack). Không gọi `SeatLedger.add` trực tiếp từ planner hay simulator.
8. **Checker độc lập**: không gọi CSA, không dùng `SeatLedger`, tự đếm lại từ dữ liệu gốc. Không được "sửa" Checker cho khớp solver.
9. **Bất biến sổ ghế**: sau mọi planner và mọi sự kiện, `ledger.occupied(t, s)` = số booking đang phục vụ phủ đoạn $s$ của chuyến $t$ (`assertLedgerMatches`).
10. **GUI không chứa thuật toán.** GUI chỉ gọi `AppState`, `AppState` gọi lõi. Mọi con số trên màn hình phải đến từ lõi.
11. **Tương thích Java 11** (`--release 11`): không dùng `record`, text block, switch expression, `Stream.toList()`.
12. **Cấu trúc dữ liệu cốt lõi tự cài** trong `ds/` (đây là môn DSA). `HashMap`/`ArrayList` dùng được cho việc phụ.

## 6. Hợp đồng giữa các role (không đổi chữ ký khi chưa báo cả nhóm)

```java
// Role 1
Network      new CityGenerator(GenParams).generate()
Scenario     ScenarioIO.load(Path)
List<String> Checker.check(Network, Collection<Booking>)          // rỗng = hợp lệ
// Role 2
Itinerary       CsaRouter.route(int origin, int dest, int startTime, SeatLedger ledgerOrNull, Set<Integer> excludedTripsOrNull)
List<Itinerary> AlternativeFinder.find(Request, int k, SeatLedger ledgerOrNull)
// Role 3
boolean    ReservationManager.reserve(Itinerary)                   // tất cả hoặc không
void       ReservationManager.release(Itinerary)
PlanResult Planner.plan(List<Request>, ReservationManager)
Booking    Planner.bookGreedy(Request, ReservationManager)
// Role 4
ReplanReport Simulator.apply(Event)
```

Mã lý do khi không phục vụ (`Reason`): `NO_ROUTE`, `NO_SEAT`, `STOP_CLOSED`, `INVALID_REQUEST`, `DISRUPTED`.

## 7. Quy ước code và kiểm thử

- Package gốc là `com.busplanner` (thư mục nguồn `src/main/java`). **Không** khai báo `package src.com.busplanner...`.
- Chú thích bằng tiếng Việt, thuật ngữ tiếng Anh trong ngoặc khi cần.
- Test viết trong `AllTests` dưới dạng hàm thường và đăng ký bằng `test("mô tả", AllTests::tenHam)`. Mỗi bug tìm được phải thành một test hồi quy.
- Ưu tiên kiểu test: so với cài đặt chuẩn / cài đặt tham chiếu / vét cạn, và kiểm tra bất biến sau thao tác ngẫu nhiên.
- Số liệu đưa vào tài liệu hay báo cáo phải đo từ chương trình (`BenchmarkMain`, `DemoMain`), không ước lượng tay.

## 8. Tài liệu

| File | Nội dung |
|---|---|
| `README.md` | Cách chạy, cấu trúc, giới hạn đã biết |
| `docs/00-tong-quan.md` | Thuật ngữ, mô hình dữ liệu, quy tắc thời gian, kiến trúc, lộ trình tự viết lại, kiến thức Java tối thiểu |
| `docs/role1-map-du-lieu.md` | WFC, Union-Find, BFS, lịch chạy, A\*, ScenarioIO, Checker |
| `docs/role2-tim-hanh-trinh.md` | CSA (có bảng chạy tay trên kịch bản đề), chuyển tuyến, ghế, k phương án |
| `docs/role3-ghe-dieu-phoi.md` | Ghế theo đoạn, segment tree + lazy, rollback, FIFO / Hardest-first / Branch&Bound |
| `docs/role4-su-kien-gui.md` | Event queue, replan cục bộ, "quá khứ không đổi", GUI |
| `docs/benchmark.md` | Số liệu đo thật và cách đọc |

Mỗi tài liệu role có mục "Tự viết lại từ đầu" và "Câu hỏi thầy có thể hỏi".

## 9. Nhóm

| Role | Phụ trách | Người |
|---|---|---|
| 1 | Bản đồ + dữ liệu + Checker | (chưa ghi) |
| 2 | Tìm hành trình (CSA) | Nguyên — **trưởng nhóm** |
| 3 | Ghế + điều phối | (chưa ghi) |
| 4 | Sự kiện + GUI | Khánh |

Chủ hai repo: tài khoản `LouisMal-si12` (thành viên khác). Thứ tự làm thống nhất: model chung → (CSA ∥ sổ ghế ∥ Checker ∥ khung GUI)
→ CSA có ghế → FIFO, Hardest-first → Simulator → phần nâng cao (WFC, A\*, SegmentTree, B&B, GUI đầy đủ) → benchmark, báo cáo.

## 10. Khi review code của repo nhóm

Đi theo thứ tự này, dừng ở bước đầu tiên bị lỗi và báo lỗi đó trước:
1. **Biên dịch được không**: `javac --release 11` toàn bộ nguồn. Lỗi cú pháp, thiếu class, sai `package` thì báo kèm file:dòng.
2. **Package và model**: có đúng `com.busplanner.*`, thời gian là `int` giây, `Connection` không giữ bản sao giờ (mục 5.1, 5.3)?
3. **Hợp đồng**: chữ ký có khớp mục 6 không? Chỗ lệch thì ghi rõ "bản mẫu: …, repo nhóm: …".
4. **Bất biến**: quy tắc thời gian (5.4), trạm đóng (5.5), quá khứ không đổi (5.6), giữ ghế tất cả hoặc không (5.7).
5. **Môn DSA**: cấu trúc cốt lõi tự cài chưa, hay đang dùng `java.util.PriorityQueue` / `ArrayDeque` thay thế.
6. **Test**: có test cho phần mới chưa; chạy được không.

Mỗi nhận xét gắn mức độ: **chặn** (không chạy / sai kết quả), **nên sửa** (lệch hợp đồng, phá bất biến), **gợi ý**.
Không tự sửa code của thành viên khác trong repo nhóm; đưa đề xuất (diff) để người dùng chuyển cho họ.

Trả lời bằng tiếng Việt, thuật ngữ tiếng Anh trong ngoặc; công thức viết bằng LaTeX. Cách làm việc riêng với từng người
(mức độ giải thích, cách dạy) nằm trong project instructions, không nằm trong file này.

## 11. Giới hạn đã biết của bản mẫu

- Đi bộ chỉ một bước (không nối footpath liên tiếp); generator tạo footpath giữa mọi cặp trạm trong 400 m nên thực tế không mất hành trình.
- Khách `DISRUPTED` được trả toàn bộ ghế, kể cả chặng đã đi (đơn giản hoá).
- Branch&Bound tối ưu **trong tập ứng viên** (k phương án + lời giải Hardest-first), có `nodeLimit`.
- Mảng nhanh hơn segment tree với chuyến dưới khoảng 1000 trạm (đã đo); segment tree giữ lại sau interface `SeatLedger`.
- GUI chưa chạy thử trên màn hình Mac thật (đã chạy trên Xvfb và jar trên Java 11); Maven và `.bat` chưa chạy thử.
