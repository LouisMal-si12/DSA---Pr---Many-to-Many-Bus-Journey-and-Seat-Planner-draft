# BusSeatPlanner — A18 Many-to-Many Bus Journey and Seat Planner

Đồ án DSA (International University – VNU-HCMC), đề **A18** trong *DSA Project Catalog*:
mô phỏng lập hành trình và đặt ghế cho **nhiều hành khách cùng lúc** trên mạng xe buýt có lịch chạy,
mỗi đoạn xe có số ghế giới hạn. Điểm riêng của nhóm: **thành phố được sinh hoàn toàn bằng
Wave Function Collapse (WFC)**, lịch chạy lấy logic từ xe buýt thật, đường đi bộ chuyển tuyến tính bằng **A\***.

> Toàn bộ thuật toán và cấu trúc dữ liệu cốt lõi (queue, stack, heap, union-find, segment tree, CSA, WFC, A\*,
> branch-and-bound…) đều **tự cài đặt**, không dùng thư viện ngoài. Chỉ cần **JDK 11 trở lên**.

![Giao diện với thành phố 100 trạm sinh bằng WFC](docs/img/05_wfc_city_100.png)

---

## 1. Chạy nhanh (5 phút)

### Cách nhanh nhất — file jar có sẵn (chỉ cần Java 11+)
```bash
java -jar dist/BusSeatPlanner.jar                                        # mở GUI
java -cp dist/BusSeatPlanner.jar com.busplanner.AllTests                 # chạy 26 test
java -cp dist/BusSeatPlanner.jar com.busplanner.app.DemoMain             # demo console
```
Trên Mac có thể bấm đúp `dist/BusSeatPlanner.jar`. GUI tự tìm thư mục `scenarios/` cạnh file jar.
Jar này được build từ đúng mã nguồn trong repo. Sửa code thì build lại bằng một trong các cách dưới.

### Cách A — VS Code (khuyên dùng khi sửa code)
1. Cài **JDK 11+** (ví dụ Temurin 21) và extension **Extension Pack for Java** trong VS Code.
2. **Chỉ làm một lần:** đổi tên thư mục `vscode-config` thành `.vscode` (có dấu chấm ở đầu). Thư mục này chứa sẵn các cấu hình chạy.
   Trên Mac/Linux: `mv vscode-config .vscode`. Trên Windows: `ren vscode-config .vscode`.
3. `File → Open Folder…` → chọn thư mục `BusSeatPlanner`.
4. Mở tab **Run and Debug** (`Cmd+Shift+D` trên Mac, `Ctrl+Shift+D` trên Windows), chọn một cấu hình rồi bấm ▶:
   - **1. GUI (Swing)** — giao diện đồ hoạ
   - **2. Demo console** — 3 kịch bản demo in ra terminal
   - **3. Chạy toàn bộ test** — 26 test tự động
   - **4. Benchmark (nhanh)** — đo hiệu năng, ghi `bench/results.md`

### Cách B — Terminal, không cần Maven
```bash
./scripts/run-tests.sh     # 26 test, khoảng 7 giây
./scripts/run-demo.sh      # 3 kịch bản demo trên console
./scripts/run-gui.sh       # mở GUI
./scripts/run-bench.sh --quick
```
Trên Windows dùng các file `.bat` tương ứng (`scripts\run-gui.bat`, …).
Nếu Mac/Linux báo `permission denied`, chạy một lần: `chmod +x scripts/*.sh`.

### Cách C — Maven
```bash
mvn compile exec:java                                                    # GUI
mvn compile exec:java -Dexec.mainClass=com.busplanner.app.DemoMain       # demo console
mvn package && java -jar target/bus-seat-planner-1.0.0.jar               # đóng gói jar chạy được
```

---

## 2. Demo bắt buộc của đề (trang 36 catalog)

Trong GUI bấm **Đề A18 (R1, R2)** → **▶ Chạy** → **Sự kiện kế tiếp của kịch bản**.

| Bước | Đề yêu cầu | Chương trình cho ra |
|---|---|---|
| 1 | R1: A→D, R2: B→E, cả hai sẵn sàng từ 08:00 | 2 yêu cầu trong bảng |
| 2 | Cả hai muốn dùng T1 (1 ghế) | R1 giữ ghế T1 A→D (qua đoạn B–D) |
| 3 | Người còn lại đi chuyến khác hoặc unserved | R2 đi T2 B 08:12 → E 08:32 |
| 4 | Trễ một chuyến | T2 trễ 10 phút: R2 **giữ nguyên** hành trình, tới E lúc 08:42; R1 không bị đụng tới |

Kịch bản **Tranh chấp ghế** trả lời câu hỏi của đề *"chọn hành trình sớm nhất cho từng người có luôn tối đa
số khách được phục vụ không?"*: **không**. FIFO phục vụ 1/2; Hardest-first và Branch&Bound phục vụ 2/2.

Kịch bản **Chuyển tuyến + sự cố** có chuyển tuyến, trễ chuyến làm lỡ chuyến nối, đóng trạm, yêu cầu mới và mở lại trạm.
Output console đầy đủ của cả ba kịch bản: [`docs/demo-output.txt`](docs/demo-output.txt).

---

## 3. Cấu trúc mã nguồn

```
src/main/java/com/busplanner/
├── ds/        Cấu trúc dữ liệu tự cài: LinkedQueue, ArrayStack, MinHeap, UnionFind, SegmentTree
├── model/     Stop, Trip, Connection, Leg, Itinerary, Request, Booking, Reason, Network, CityMap, Time
├── gen/       WfcGenerator, RoadGraph (BFS, Union-Find), AStarWalker, CityGenerator, GenParams, RequestGenerator
├── io/        Scenario, ScenarioIO (đọc/ghi file kịch bản dạng văn bản)
├── routing/   CsaRouter (Connection Scan Algorithm), AlternativeFinder (k phương án)
├── seats/     SeatLedger, ArraySeatLedger, SegmentTreeSeatLedger, ReservationManager (rollback)
├── coord/     Planner, FifoPlanner, HardestFirstPlanner, BranchAndBoundPlanner, PlanResult
├── sim/       Event, Simulator (event queue + replan cục bộ), ReplanReport
├── check/     Checker (kiểm tra độc lập)
├── app/       DemoMain, BenchmarkMain, Printer, Console
└── gui/       App, MainWindow, AppState, MapPanel, SeatPanel, TimelinePanel, Palette
src/test/java/com/busplanner/   AllTests (26 test), ReferenceRouter (bộ định tuyến tham chiếu)
scenarios/     demo_spec.txt, demo_conflict.txt, demo_transfer.txt
scripts/       build / run-gui / run-demo / run-tests / run-bench (.sh cho Mac/Linux, .bat cho Windows)
vscode-config/ cấu hình chạy cho VS Code — đổi tên thành .vscode (xem mục 1)
dist/          BusSeatPlanner.jar — bản build sẵn, chạy bằng java -jar
bench/         results.md — kết quả benchmark gần nhất
docs/          Tài liệu cho từng role + ảnh chụp GUI + kết quả benchmark
```

## 4. Tài liệu — đọc theo thứ tự

| File | Dành cho | Nội dung |
|---|---|---|
| [docs/00-tong-quan.md](docs/00-tong-quan.md) | **Cả nhóm, đọc trước** | Bài toán, thuật ngữ, mô hình dữ liệu, quy tắc thời gian, kiến trúc, cách các role nối với nhau, câu hỏi bảo vệ |
| [docs/role1-map-du-lieu.md](docs/role1-map-du-lieu.md) | Role 1 | WFC, Union-Find, BFS, đặt trạm, vạch tuyến, lịch chạy, A\*, file kịch bản, Checker |
| [docs/role2-tim-hanh-trinh.md](docs/role2-tim-hanh-trinh.md) | Role 2 | Connection Scan Algorithm từng bước, chuyển tuyến, đi bộ, ghế, k phương án |
| [docs/role3-ghe-dieu-phoi.md](docs/role3-ghe-dieu-phoi.md) | Role 3 | Ghế theo đoạn, segment tree + lazy, rollback, FIFO / Hardest-first / Branch&Bound |
| [docs/role4-su-kien-gui.md](docs/role4-su-kien-gui.md) | Role 4 | Event queue, replan cục bộ, nguyên tắc "quá khứ không đổi", GUI Swing |
| [docs/benchmark.md](docs/benchmark.md) | Cả nhóm | Số liệu đo thật và cách đọc |

Mỗi file role có: lý thuyết từ gốc → đi qua code từng dòng quan trọng → ví dụ tính tay → **cách tự viết lại
từ đầu theo từng bước** → cách kiểm thử → câu hỏi thầy có thể hỏi kèm gợi ý trả lời.

## 5. Kết quả kiểm chứng

- **26/26 test đạt trên cả Java 21 và Java 11** (đã chạy file jar trên OpenJDK 11.0.33). Trong đó có test so CSA với một bộ định tuyến tham chiếu viết theo cách khác hoàn toàn
  (300 truy vấn ngẫu nhiên), so Branch&Bound với vét cạn, và kiểm tra bất biến "sổ ghế luôn khớp danh sách booking"
  sau mọi sự kiện ngẫu nhiên.
- Mọi kết quả trong demo và benchmark đều qua **Checker độc lập**: 0 vi phạm.
- Số liệu benchmark: xem [docs/benchmark.md](docs/benchmark.md).

## 6. Quyết định kỹ thuật cần biết

- **GUI dùng Swing thay vì JavaFX.** JavaFX không còn nằm trong JDK, phải tải thêm thư viện. Swing có sẵn,
  chạy được ở mọi máy có JDK, và nhóm đã kiểm chứng được giao diện bằng ảnh chụp tự động (`docs/img/`).
  Mọi thuật toán nằm ngoài package `gui`, nên nếu muốn đổi sang JavaFX chỉ cần viết lại package `gui`.
- **Mã nguồn tương thích Java 11** (biên dịch với `--release 11`), để máy nào trong nhóm cũng chạy được.
- **Không dùng JUnit**, vì bộ test tự viết (`AllTests`) chạy được cả khi không có mạng. Mỗi test là một hàm thường,
  fresher đọc là hiểu ngay.

## 7. Giới hạn đã biết (nói trước khi thầy hỏi)

- Mạng đi bộ chỉ có **một bước** (đi bộ từ trạm này sang trạm khác, không nối nhiều đoạn đi bộ liền nhau).
  Bộ sinh tạo footpath giữa **mọi** cặp trạm trong bán kính 400 m, nên trong thực tế điều này không làm mất hành trình.
- Khi khách bị **DISRUPTED** (đang đi giữa đường thì đích bị đóng), hệ thống trả lại toàn bộ ghế của khách đó,
  kể cả các chặng đã đi. Đây là đơn giản hoá cho bài toán đặt chỗ; một hệ thống thật sẽ chuyển cho nhân viên hỗ trợ.
- Branch&Bound tìm tối ưu **trong tập ứng viên** (k hành trình thay thế mỗi khách + lời giải Hardest-first),
  không phải tối ưu trên mọi hành trình có thể. Có giới hạn số nút (`nodeLimit`) để không treo máy.
- File `.bat` cho Windows chưa được chạy thử trên Windows thật (nhóm phát triển trên macOS/Linux).
- Các lệnh **Maven** (Cách C) chưa được chạy thử, vì môi trường build không có mạng để tải plugin Maven. `pom.xml` không có
  thư viện ngoài, chỉ dùng 3 plugin chuẩn. Cách B (script `javac`) và file jar đã được kiểm chứng.
