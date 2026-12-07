# Role 1 — Bản đồ, dữ liệu và Checker

> Bạn phụ trách **mọi thứ mà các role khác đứng lên trên**: thành phố (WFC), trạm, tuyến, lịch chạy, đường đi bộ (A\*),
> file kịch bản, và **Checker**, trọng tài độc lập của cả hệ thống.
> Đọc [00-tong-quan.md](00-tong-quan.md) trước để nắm thuật ngữ.

| File | Nội dung |
|---|---|
| `gen/WfcGenerator.java` | Wave Function Collapse + quay lui |
| `gen/RoadGraph.java` | Union-Find (giữ thành phần liên thông lớn nhất), BFS (đường ngắn nhất cho tuyến xe) |
| `gen/AStarWalker.java` | A\* đường đi bộ |
| `gen/CityGenerator.java`, `gen/GenParams.java` | Đặt trạm, vạch tuyến, lịch chạy, footpath |
| `gen/RequestGenerator.java` | Sinh yêu cầu hành khách (có "hành lang nóng" để tạo tranh chấp) |
| `io/ScenarioIO.java` | Đọc/ghi file kịch bản |
| `check/Checker.java` | Kiểm tra độc lập |
| `ds/UnionFind.java`, `ds/LinkedQueue.java`, `ds/ArrayStack.java`, `ds/MinHeap.java` | Cấu trúc dữ liệu tự cài |

## Mục lục
1. [Pipeline sinh thành phố](#1-pipeline-sinh-thành-phố)
2. [Wave Function Collapse](#2-wave-function-collapse-wfc)
3. [Union-Find: giữ thành phần liên thông lớn nhất](#3-union-find)
4. [Đặt trạm và vạch tuyến bằng BFS](#4-đặt-trạm-và-vạch-tuyến-bằng-bfs)
5. [Lịch chạy: logic lấy từ thực tế](#5-lịch-chạy-logic-lấy-từ-thực-tế)
6. [A\* cho đường đi bộ](#6-a-cho-đường-đi-bộ)
7. [Sinh yêu cầu hành khách](#7-sinh-yêu-cầu-hành-khách)
8. [File kịch bản (ScenarioIO)](#8-file-kịch-bản-scenarioio)
9. [Checker](#9-checker)
10. [Tự viết lại từ đầu — từng bước](#10-tự-viết-lại-từ-đầu)
11. [Câu hỏi thầy có thể hỏi](#11-câu-hỏi-thầy-có-thể-hỏi)

---

## 1. Pipeline sinh thành phố

`CityGenerator.generate()` chạy 6 bước. Mọi bước dùng chung **một** `Random` khởi tạo từ `seed`,
nên **cùng seed luôn ra cùng thành phố** (đề yêu cầu "reproducible scenario"; có test kiểm tra điều này).

```
1. WFC sinh lưới ô đường W×W        (W tự tính: ≈ √(số trạm × 14), 50 trạm → 27×27)
2. Union-Find: giữ thành phần liên thông lớn nhất; nếu < 25% số ô là đường → sinh lại
3. Đặt trạm trên ô đường, ưu tiên giao lộ, cách nhau ≥ 3 ô (300 m)
4. Vạch tuyến: chọn 2 trạm đầu cuối xa nhau, BFS tìm đường ngắn nhất, phần lớn tuyến đi qua "hub" trung tâm
   → lặp tới khi số trạm có tuyến ≥ mục tiêu và số tuyến ≥ 5
5. Bỏ trạm không có tuyến; sinh lịch chạy 2 chiều mỗi tuyến
6. A* tính thời gian đi bộ giữa mọi cặp trạm cách nhau ≤ 400 m
```

Nếu một lần thử thất bại (WFC mâu thuẫn quá nhiều, bản đồ quá thưa, không đủ trạm, không vạch đủ tuyến) thì thử lại với
`seed × 1 000 003 + lần_thử`, tối đa 60 lần. `CityGenerator.failWfc / failSparse / failStops / failLines` đếm lý do
thất bại để debug. Thực tế với tham số mặc định, 50, 100 và 200 trạm đều thành công **ngay lần đầu**.

Kết quả đo (trung bình 5 seed, xem [benchmark.md](benchmark.md)):

| Trạm mục tiêu | Lưới | Tuyến | Chuyến | Connection | Footpath | Thời gian sinh |
|---|---|---|---|---|---|---|
| 50 | 27×27 | 11 | 484 | 4 330 | 186 | 46 ms |
| 100 | 38×38 | 17 | 766 | 10 956 | 324 | 138 ms |
| 200 | 53×53 | 33 | 1 470 | 25 863 | 658 | 529 ms |

## 2. Wave Function Collapse (WFC)

### 2.1 Ý tưởng bằng lời
Hãy tưởng tượng một trò xếp hình: mỗi ô của bản đồ phải chọn một **mảnh ghép** (tile), và hai mảnh cạnh nhau phải
**khớp mép** (đường của ô này phải nối tiếp đường của ô kia). Lúc đầu mỗi ô "có thể là bất kỳ mảnh nào" (giống
trạng thái chồng chập, nên mới có tên *wave function*). Ta lặp:

1. **Quan sát (observe):** chọn ô **ít khả năng nhất** (entropy thấp nhất), vì ô ít lựa chọn thì dễ chọn sai nhất nếu để sau.
2. **Sụp đổ (collapse):** chọn ngẫu nhiên một mảnh cho ô đó, theo trọng số.
3. **Lan truyền (propagate):** loại khỏi các ô hàng xóm những mảnh không còn khớp mép; nếu hàng xóm bị thu hẹp thì
   lan tiếp sang hàng xóm của nó (dùng **hàng đợi**).
4. Nếu một ô **hết khả năng** thì gọi là mâu thuẫn (contradiction) → **quay lui** (backtrack): khôi phục trạng thái
   trước lần chọn gần nhất (lưu trên **stack**), cấm mảnh vừa chọn, lan truyền lại.

### 2.2 Bộ tile
Mỗi tile mô tả ô có đường đi ra hướng nào, mã hoá bằng 4 bit (`CityMap`):

$$\text{mask} = 1\cdot[\text{Bắc}] + 2\cdot[\text{Đông}] + 4\cdot[\text{Nam}] + 8\cdot[\text{Tây}]$$

| Mask | Hình | Ý nghĩa | Trọng số |
|---|---|---|---|
| 0 | ▒ | khối nhà, không có đường | 7.0 |
| 5 = Bắc+Nam | │ | đường dọc | 3.0 |
| 10 = Đông+Tây | ─ | đường ngang | 3.0 |
| 15 | ┼ | ngã tư | 1.2 |
| 7, 11, 13, 14 | ├ ┴ ┤ ┬ | ngã ba | 0.6 mỗi loại |
| 3, 6, 12, 9 | └ ┌ ┐ ┘ | góc cua | 0.35 mỗi loại |
| 1, 2, 4, 8 | ╵ ╶ ╷ ╴ | đường cụt | **0 (cấm)** |

Đường cụt bị cấm để xe buýt không phải quay đầu. Trọng số khối nhà lớn để thành phố có nhiều khối nhà giữa các con đường.
Muốn đổi "phong cách" thành phố thì chỉ cần sửa mảng `weights`.

**Biểu diễn khả năng của một ô:** `wave[c]` là số nguyên 16 bit, bit $t$ bằng 1 nghĩa là ô $c$ còn có thể là tile $t$.
Phép giao hai tập khả năng chỉ là phép `&`, nên rất nhanh.

### 2.3 Ràng buộc khớp mép — công thức lan truyền
Gọi `tilesWithBit[d]` là tập các tile có lối ra theo hướng $d$. Khi ô $c$ có tập khả năng $A$, hàng xóm $n$ theo hướng $d$
(hướng ngược lại là $\bar d$) chỉ được giữ:

$$\text{keep} = \big(\text{tilesWithBit}[\bar d] \text{ nếu } A \cap \text{tilesWithBit}[d] \neq \emptyset\big) \;\cup\; \big(\overline{\text{tilesWithBit}[\bar d]} \text{ nếu } A \setminus \text{tilesWithBit}[d] \neq \emptyset\big)$$

Nói bằng lời: nếu ô $c$ **còn có thể** mở lối sang $n$ thì $n$ được phép mở lối ngược lại; nếu $c$ **còn có thể** đóng lối
thì $n$ được phép đóng lối. Sau đó `wave[n] &= keep`.

### 2.4 Ví dụ tính tay (lưới 3×3, góc trên trái)
Tập tile được phép ban đầu (trọng số > 0): {0, 3, 5, 6, 7, 9, 10, 11, 12, 13, 14, 15}.

**Bước 1 — ràng buộc biên.** Ô (0,0) ở góc trên trái không được có lối Bắc (bit 1) và Tây (bit 8).
Lọc tập trên, chỉ còn tile không chứa bit 1 và bit 8: **{0, 6}** (khối nhà hoặc góc ┌).
Ô (1,0) ở biên trên, chỉ cấm Bắc: **{0, 6, 10, 12, 14}**.

**Bước 2 — entropy.** Công thức entropy Shannon có trọng số:

$$H = \ln\Big(\sum w_t\Big) - \frac{\sum w_t \ln w_t}{\sum w_t}$$

Ô (0,0) có {0, 6}, trọng số 7 và 0.35:

$$\sum w = 7.35,\quad \ln 7.35 = 1.9947$$
$$\sum w\ln w = 7\ln 7 + 0.35 \ln 0.35 = 7(1.9459) + 0.35(-1.0498) = 13.6213 - 0.3674 = 13.2539$$
$$H = 1.9947 - \frac{13.2539}{7.35} = 1.9947 - 1.8033 = 0.1914$$

Entropy rất thấp: gần như chắc chắn là khối nhà. Ô ở giữa bản đồ còn đủ 12 tile thì $H$ lớn hơn nhiều,
nên WFC sẽ quyết định các ô góc/biên trước.

**Bước 3 — giả sử collapse ô (0,0) thành tile 6 (┌, Đông + Nam).** Lan truyền:
- Hàng xóm Đông (1,0), tập {0, 6, 10, 12, 14}. Ô (0,0) chắc chắn mở lối Đông, nên (1,0) **phải** mở lối Tây (bit 8):
  giữ {10, 12, 14} (─ ┐ ┬).
- Hàng xóm Nam (0,1) ở biên trái, tập ban đầu không có bit Tây: {0, 3, 5, 6, 7}. Ô (0,0) mở lối Nam, nên (0,1)
  phải mở lối Bắc (bit 1): giữ {3, 5, 7} (└ │ ├).
- Hai ô này bị thu hẹp nên được đưa vào hàng đợi, và lan truyền tiếp sang hàng xóm của chúng.

### 2.5 Quay lui
`ArrayStack<Decision>` lưu trước mỗi lần collapse: bản sao `wave`, ô đã chọn, tile đã chọn. Khi lan truyền gặp ô rỗng:

```java
while (!ok) {
    Decision d = stack.pop();                         // lấy lần chọn gần nhất
    System.arraycopy(d.snapshot, 0, wave, 0, n);       // khôi phục trạng thái trước lần chọn đó
    wave[d.cell] &= ~(1 << d.tile);                    // cấm lựa chọn đã gây mâu thuẫn
    ok = wave[d.cell] != 0 && propagate(...);          // lan truyền lại; vẫn hỏng thì pop tiếp
}
```

Với bộ tile mặc định, mâu thuẫn **rất hiếm**: bộ tile giàu lựa chọn nên gần như luôn có tile khớp.
Test `wfcBacktrackingWorks` dùng bộ tile chỉ toàn góc cua để **ép** mâu thuẫn: 24 lần quay lui trên 150 bản đồ,
cả 150 bản đồ vẫn hợp lệ. Nhờ vậy code quay lui được kiểm thử thật chứ không chỉ "viết cho có".

### 2.6 Độ phức tạp
- Chọn ô entropy nhỏ nhất: duyệt cả lưới, $O(N \cdot T)$ với $N$ ô và $T = 16$ tile.
- Lan truyền: mỗi ô bị thu hẹp tối đa $T$ lần, mỗi lần xét 4 hàng xóm, nên tổng $O(N \cdot T)$ cho cả quá trình.
- Tổng: $O(N^2 \cdot T)$ do bước chọn ô lặp $N$ lần. Với $N = 53^2 = 2809$ vẫn dưới 0.5 giây.
  Muốn nhanh hơn thì dùng min-heap theo entropy (đề xuất cải tiến, chưa làm vì chưa cần).

## 3. Union-Find

WFC đảm bảo mép khớp, nhưng **không** đảm bảo mọi con đường nối với nhau: có thể có "hòn đảo" đường riêng lẻ.
Xe buýt cần một mạng liên thông, nên `RoadGraph.keepLargestComponent`:

1. Mỗi ô đường là một phần tử. Với mỗi cặp ô kề nhau có đường nối (`CityMap.connected`), gọi `union`.
2. Đếm kích thước từng tập, chọn tập lớn nhất.
3. Xoá (đặt `roadMask = 0`) mọi ô đường không thuộc tập đó.

`UnionFind` dùng hai tối ưu kinh điển: **nén đường** (path compression: `parent[x] = parent[parent[x]]`) và
**gộp theo kích thước** (union by size: gắn cây nhỏ vào cây lớn). Mỗi thao tác gần như $O(1)$ (chính xác là $O(\alpha(n))$,
với $\alpha$ là hàm Ackermann ngược, $\le 4$ với mọi $n$ thực tế).

Vì sao xoá được ô mà không làm hỏng ràng buộc khớp mép? Một thành phần liên thông là tập **đóng**: không ô nào trong
thành phần bị xoá có lối nối sang thành phần được giữ (nếu có thì chúng đã cùng tập).

## 4. Đặt trạm và vạch tuyến bằng BFS

**Đặt trạm** (`placeStops`): xét giao lộ (bậc ≥ 3) trước, rồi các ô đường khác, theo thứ tự xáo trộn ngẫu nhiên.
Nhận một ô nếu khoảng cách Manhattan tới mọi trạm đã chọn ≥ `minStopSpacing` = 3 ô = 300 m.
Logic thực tế: trạm xe buýt nội đô thường cách nhau 300–800 m và hay đặt ở ngã tư.

**Vạch tuyến** (`planLines`):
1. `hub` = trạm gần tâm bản đồ nhất, đóng vai bến trung chuyển.
2. Trạm đầu: chọn ngẫu nhiên trong nhóm 25% trạm **chưa có tuyến** xa hub nhất. Trạm cuối: tương tự, nhưng xa trạm đầu.
3. Cứ 3 tuyến thì 2 tuyến đi **qua hub** (BFS trạm đầu → hub, rồi hub → trạm cuối), 1 tuyến đi thẳng. Nhờ đó
   có nhiều điểm chuyển tuyến như mạng thật.
4. Nối hai đường BFS có thể tạo **vòng** (đi qua một ô hai lần). `removeLoops` cắt bỏ đoạn giữa hai lần xuất hiện.
5. Trạm của tuyến = các ô trạm nằm trên đường đi, theo thứ tự. Tuyến bị loại nếu có < 5 trạm hoặc phục vụ < 2 trạm mới.

**Vì sao dùng BFS mà không dùng Dijkstra?** Đồ thị ô đường **không trọng số** (mọi bước dài 1 ô = 100 m).
BFS cho đường ngắn nhất trong $O(V + E)$, đơn giản hơn Dijkstra $O(E \log V)$. `RoadGraph.bfsPath` lưu `parent[]`,
rồi đi ngược từ đích về gốc, đẩy vào **stack** để có thứ tự xuôi.

## 5. Lịch chạy: logic lấy từ thực tế

Tham số trong `GenParams`:

| Tham số | Giá trị | Logic thực tế |
|---|---|---|
| Khung giờ dịch vụ | 06:30 – 09:30 | Đủ bao phủ giờ cao điểm sáng |
| Giờ cao điểm | 07:00 – 08:30 | Tan tầm buổi sáng |
| Tần suất (headway) | 6 phút cao điểm, 12 phút ngoài giờ | Tuyến nội đô đông khách |
| Tốc độ xe | 15 km/h cao điểm, 22 km/h ngoài giờ | Kẹt xe giờ cao điểm |
| Thời gian dừng trạm (dwell) | 30 giây (không tính trạm đầu/cuối) | Khách lên xuống |
| Chuyển tuyến tối thiểu | 120 giây | Xuống xe, đi tới chỗ đón |
| Sức chứa | 40 (benchmark), 1–3 (demo tranh chấp) | Xe buýt 40 chỗ |
| Đi bộ | 1.2 m/s, bán kính 400 m | Ngưỡng khách chấp nhận đi bộ |

**Công thức thời gian chạy giữa hai trạm:**

$$t_{chay} = \frac{d}{v}, \qquad d = (\text{số ô giữa hai trạm}) \times 100\,\text{m}$$

Ví dụ hai trạm cách 4 ô, xe rời trạm lúc 07:30 (cao điểm):

$$d = 4 \times 100 = 400\,\text{m},\quad v = \frac{15}{3.6} = 4.1667\,\text{m/s},\quad t = \frac{400}{4.1667} = 96\,\text{s}$$

Ngoài giờ cao điểm: $v = 22/3.6 = 6.1111$ m/s, $t = 400/6.1111 = 65.45 \approx 65$ s.

**Mỗi chuyến:** $arr_0 = dep_0 = t_{xuat\,phat}$. Với $i \ge 1$: $arr_i = dep_{i-1} + t_{chay}$, và
$dep_i = arr_i + 30$ (trừ trạm cuối: $dep = arr$). Tốc độ được chọn theo giờ rời của từng đoạn, nên một chuyến
bắt đầu lúc 06:55 sẽ chạy nhanh ở đoạn đầu và chậm lại khi qua 07:00.

**Số chuyến mỗi chiều:** độ lệch xuất phát ngẫu nhiên trong $[0, 6)$ phút (để các tuyến không chạy đồng loạt).
06:30–07:00 ngoài giờ, cứ 12 phút một chuyến: khoảng 3 chuyến. 07:00–08:30 cao điểm, 90 phút / 6 phút = 15 chuyến.
08:30–09:30, 60 / 12 = 5 chuyến. Tổng khoảng **22–23 chuyến mỗi chiều**, khớp số đo
(50 trạm: 484 chuyến / 11 tuyến / 2 chiều = 22).

## 6. A\* cho đường đi bộ

Người đi bộ đi được **mọi ô** (4 hướng), nhưng đi trên vỉa hè (ô đường) nhanh hơn đi vòng qua hẻm (ô khối nhà).
Chi phí một bước giữa hai ô = **trung bình** chi phí hai ô (đi nửa ô này, nửa ô kia):

| Bước | Chi phí |
|---|---|
| đường → đường | $(1.0 + 1.0)/2 = 1.0$ |
| đường → nhà | $(1.0 + 1.6)/2 = 1.3$ |
| nhà → nhà | $(1.6 + 1.6)/2 = 1.6$ |

**Hàm A\*:** $f(n) = g(n) + h(n)$, với $g$ là chi phí thật từ điểm đầu tới $n$, $h$ là ước lượng còn lại.
Luôn mở rộng nút có $f$ nhỏ nhất, lấy từ `MinHeap`.

**Heuristic:** $h(n) = |x_n - x_{dich}| + |y_n - y_{dich}|$ (khoảng cách Manhattan × chi phí bước nhỏ nhất 1.0).

**Vì sao A\* cho kết quả tối ưu?**
- *Admissible* (không đánh giá quá): muốn tới đích phải đi **ít nhất** Manhattan bước, mỗi bước tốn **ít nhất** 1.0,
  nên $h(n) \le$ chi phí thật.
- *Consistent* (nhất quán): một bước làm Manhattan thay đổi tối đa 1, còn chi phí bước ≥ 1.0, nên
  $h(u) \le c(u,v) + h(v)$. Nhờ vậy khi một nút đã bị lấy ra khỏi heap thì đường tới nó là tối ưu, và mảng `closed[]` là đúng.

**Đổi chi phí ra giây:**

$$t_{di\,bo} = \frac{\text{cost} \times 100\,\text{m}}{1.2\,\text{m/s}}$$

Ví dụ 3 bước toàn đường: cost = 3.0, $t = 300/1.2 = 250$ s. Đây chính là con số "đi bộ S56 → S55 (250s)" của khách R3
trong thành phố seed 7, 100 trạm (ảnh `img/05_wfc_city_100.png`).

**Kiểm chứng:** test `astarMatchesDijkstra` chạy cùng truy vấn với $h = 0$ (tức Dijkstra). Chi phí luôn bằng nhau,
và A\* mở rộng ít nút hơn hoặc bằng. Benchmark: A\* tiết kiệm **80–87%** số nút so với Dijkstra.

Lazy deletion: `MinHeap` không có thao tác "giảm khoá" (decrease-key). Khi tìm được đường tốt hơn tới một ô, ta **thêm bản ghi mới**
vào heap. Bản ghi cũ vẫn nằm đó, và khi lấy ra sẽ bị bỏ qua nhờ `if (closed[cur.cell]) continue;`.

## 7. Sinh yêu cầu hành khách

`RequestGenerator.generate(n)`:
- Tỉ lệ `hotShare` (mặc định 60%) yêu cầu thuộc **hành lang nóng**: chọn một chuyến dài trong khung giờ; khách lên ở
  nửa đầu, xuống ở nửa sau, sẵn sàng trước giờ xe tới 2–11 phút. Những khách này **tranh nhau ghế** trên cùng đoạn,
  giống giờ tan tầm thật.
- Phần còn lại: điểm đi, điểm đến, giờ đi ngẫu nhiên trong khung.
- Chỉ nhận yêu cầu **có hành trình khi xe trống** (kiểm tra bằng CSA không ghế), để tỉ lệ "không phục vụ" phản ánh việc
  **thiếu ghế**, không phải do mạng không nối được.

Hai khung giờ dùng trong benchmark: cao điểm (07:00–08:00) và cuối ngày (09:00–09:25, dịch vụ hết lúc 09:30).

## 8. File kịch bản (ScenarioIO)

Định dạng: xem [00-tong-quan.md §7](00-tong-quan.md#7-file-kịch-bản). Điểm cài đặt đáng chú ý:
- `REQ` và `EVENT` được đọc **sau cùng** (lưu tạm trong `deferred`), vì chúng tham chiếu tới trạm và chuyến có thể
  được khai báo ở bất kỳ đâu trong file.
- Mọi lỗi được bọc lại kèm **số dòng** (test `scenarioErrorsHaveLineNumbers`).
- `save` ghi giờ dạng `HH:MM:SS` để không mất giây khi đọc lại (lịch sinh tự động có giây lẻ).
  Test `scenarioRoundTrip` ghi rồi đọc lại, so số trạm, số chuyến, bản đồ, và giờ đến của từng yêu cầu.

## 9. Checker

Checker là **trọng tài**: nó không tin bất kỳ kết quả nào, tự kiểm tra lại từ dữ liệu gốc. Nó **không** gọi CSA, **không**
dùng `SeatLedger`. Nếu CSA hoặc planner sai, checker phải bắt được.

Với mỗi booking, đi dọc các chặng, giữ hai biến: `pos` (khách đang ở trạm nào) và `time` (sớm nhất có thể làm việc tiếp theo):

| # | Kiểm tra | Thông báo lỗi ví dụ |
|---|---|---|
| 1 | Chặng bắt đầu đúng trạm khách đang đứng | `chặng ... bắt đầu ở trạm 3 nhưng khách đang ở 1` |
| 2 | Chỉ số lên < xuống, nằm trong chuyến | `chỉ số lên/xuống sai trên T1` |
| 3 | Lên xe không sớm hơn lúc có mặt (+ `minTransfer` nếu vừa xuống xe khác) | `lên T1 lúc 08:05 nhưng sớm nhất chỉ có mặt lúc 08:30` |
| 4 | Đi bộ trên footpath có thật, đúng thời gian | `đi bộ A->C không có footpath` |
| 5 | Không lên/xuống/đi bộ tới trạm **tại thời điểm** nó đang đóng | `xuống xe ở trạm D khi trạm đang đóng` |
| 6 | Kết thúc đúng đích, có ít nhất một chặng xe | `kết thúc ở trạm 4 thay vì 3` |
| 7 | Mỗi yêu cầu tối đa một booking; booking bị từ chối phải có lý do | `có nhiều hơn một booking` |
| 8 | **Đếm lại** số khách trên từng đoạn của từng chuyến ≤ sức chứa | `T1: đoạn 1 có 2 khách > sức chứa 1` |

Test `checkerCatchesErrors` cố tình đưa 5 loại dữ liệu sai vào và yêu cầu checker bắt được tất cả.

## 10. Tự viết lại từ đầu

Làm theo thứ tự này. Mỗi bước có cách kiểm tra cụ thể.

1. **`LinkedQueue`**: nút có `value`, `next`; giữ `head`, `tail`. `enqueue` gắn vào `tail`, `dequeue` lấy ở `head`.
   Nhớ trường hợp hàng đợi rỗng (`tail = null`). Kiểm tra: so với `ArrayDeque` trên 10 000 thao tác ngẫu nhiên.
2. **`UnionFind`**: `parent[i] = i`, `size[i] = 1`. `find` có nén đường, `union` gắn cây nhỏ vào cây lớn.
3. **`CityMap`**: mảng `roadMask[]`, hàm `connected(x, y, d)` kiểm tra **cả hai phía** đều mở lối.
4. **WFC không quay lui:** `wave[]` toàn 1, áp ràng buộc biên, vòng lặp chọn ô → collapse → lan truyền. Khi mâu thuẫn
   thì trả về `null` (generator sẽ thử seed khác). In bản đồ ra console bằng ký tự `│ ─ ┼ ┌ ...` để nhìn.
   Kiểm tra: `assertMapConsistent` (khớp mép, không lối ra biên, không đường cụt).
5. **Thêm quay lui** bằng `ArrayStack<Decision>`. Kiểm tra với bộ tile toàn góc cua: phải có quay lui mà bản đồ vẫn hợp lệ.
6. **`keepLargestComponent`**, rồi **`bfsPath`**. Kiểm tra: `RoadGraph.isConnected(map)` đúng sau khi lọc.
7. **Đặt trạm, vạch tuyến, lịch chạy.** In ra số trạm, số tuyến, vài chuyến mẫu để kiểm tra giờ tăng dần.
8. **A\*** với `MinHeap`. Kiểm tra: bằng Dijkstra ($h = 0$) về chi phí, ít nút hơn.
9. **`ScenarioIO`**: đọc trước STOP/TRIP/FOOT, đọc sau REQ/EVENT.
10. **`Checker`**: làm theo bảng ở mục 9. Kiểm tra bằng dữ liệu cố tình sai.

## 11. Câu hỏi thầy có thể hỏi

**Vì sao WFC chọn ô entropy thấp nhất?**
Ô ít khả năng là ô "bị ràng buộc nhiều nhất". Quyết định nó trước thì ít khả năng gặp mâu thuẫn về sau
(giống heuristic MRV, *minimum remaining values*, trong bài toán thoả mãn ràng buộc / CSP).

**WFC có đảm bảo luôn ra kết quả không?**
Không, có thể gặp mâu thuẫn. Có hai lớp bảo vệ: quay lui (stack), và nếu vượt `maxBacktracks` thì generator thử seed khác.
Với bộ tile hiện tại, 100% thành công ngay lần đầu trong mọi lần đo.

**Vì sao cần Union-Find, BFS chẳng phải cũng kiểm tra liên thông được sao?**
Được. Union-Find tiện khi cần **tất cả** thành phần cùng lúc để chọn cái lớn nhất (một lượt duyệt cạnh). BFS cũng làm được
(BFS từ mỗi ô chưa thăm). `RoadGraph.isConnected` dùng BFS để **kiểm tra lại** kết quả của Union-Find, tức là hai cách độc lập
xác nhận nhau.

**Heuristic A\* của bạn có admissible không? Chứng minh.**
Xem mục 6: mỗi bước tốn ít nhất 1.0 và cần ít nhất Manhattan bước, nên $h \le$ chi phí thật.

**Vì sao Checker không dùng lại code của solver?**
Nếu dùng chung code thì một bug ở code chung sẽ làm cả solver lẫn checker cùng sai, và checker sẽ "đồng ý" với kết quả sai.
Checker độc lập chỉ có ý nghĩa khi nó tự tính lại.

**Dữ liệu sinh ngẫu nhiên thì làm sao tái lập kết quả khi demo?**
Mọi bước dùng chung một `Random(seed)`. Cùng seed cho ra cùng file kịch bản byte-by-byte (có test). Ngoài ra có thể
lưu thành phố ra file rồi nạp lại.
