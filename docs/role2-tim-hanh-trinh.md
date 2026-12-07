# Role 2 — Tìm hành trình (Connection Scan Algorithm)

> Bạn phụ trách câu hỏi trung tâm của cả hệ thống: **"từ trạm A, sẵn sàng lúc t, đi tới trạm B sớm nhất bằng cách nào?"**,
> có xét chuyển tuyến, đi bộ, trạm đóng, và **ghế còn trống**. Mọi planner (role 3) và replan (role 4) đều gọi hàm của bạn.
> Đọc [00-tong-quan.md](00-tong-quan.md) trước, nhất là **mục 4: quy tắc thời gian**.

| File | Nội dung |
|---|---|
| `routing/CsaRouter.java` | Connection Scan Algorithm: earliest arrival, chuyển tuyến, đi bộ, ghế, trạm đóng, loại chuyến |
| `routing/AlternativeFinder.java` | Sinh k hành trình khác nhau (BFS trên tập chuyến bị loại) |
| `model/Connection.java`, `model/Network.rebuildConnections()` | Đơn vị của CSA và cách sắp xếp |
| `src/test/.../ReferenceRouter.java` | Bộ định tuyến tham chiếu viết theo cách khác để kiểm chứng CSA |

## Mục lục
1. [Vì sao không dùng Dijkstra như bài tìm đường thường?](#1-vì-sao-không-dùng-dijkstra)
2. [CSA trong 5 dòng](#2-csa-trong-5-dòng)
3. [Trạng thái và mã giả đầy đủ](#3-trạng-thái-và-mã-giả-đầy-đủ)
4. [Chạy tay trên kịch bản của đề](#4-chạy-tay-trên-kịch-bản-của-đề)
5. [Truy vết hành trình: danh sách liên kết + stack](#5-truy-vết-hành-trình)
6. [Chuyển tuyến và đi bộ](#6-chuyển-tuyến-và-đi-bộ)
7. [CSA có xét ghế (seat-aware)](#7-csa-có-xét-ghế)
8. [Trạm đóng và loại chuyến](#8-trạm-đóng-và-loại-chuyến)
9. [k phương án thay thế](#9-k-phương-án-thay-thế)
10. [Vì sao CSA đúng? Kiểm chứng thế nào?](#10-vì-sao-csa-đúng)
11. [Độ phức tạp và số đo](#11-độ-phức-tạp-và-số-đo)
12. [Tự viết lại từ đầu](#12-tự-viết-lại-từ-đầu)
13. [Câu hỏi thầy có thể hỏi](#13-câu-hỏi-thầy-có-thể-hỏi)

---

## 1. Vì sao không dùng Dijkstra?

Trong bài tìm đường trên **bản đồ** (như dự án pathfinding gốc của nhóm), cạnh A→B luôn tồn tại với chi phí cố định.
Với **xe buýt**, cạnh A→B chỉ tồn tại **vào những giờ có xe chạy**. Đi A→B lúc 08:05 khác hẳn lúc 08:07 nếu xe rời A lúc 08:06.

Có hai cách mô hình hoá:
- **Đồ thị mở rộng theo thời gian** (time-expanded graph): mỗi cặp (trạm, giờ) là một đỉnh, rồi chạy Dijkstra.
  Đồ thị rất lớn và cần priority queue.
- **Connection Scan Algorithm** (Dibbelt và cộng sự, 2013): không dựng đồ thị. Xếp mọi "chuyến xe chạy qua một đoạn"
  theo giờ rời, rồi **quét một lần** từ sớm đến muộn.

Nhóm chọn CSA vì ba lý do: không cần heap; vòng lặp chỉ là duyệt mảng nên dễ hiểu, dễ debug; và thêm ràng buộc ghế
rất tự nhiên (mục 7).

## 2. CSA trong 5 dòng

```
sắp xếp mọi connection theo giờ rời
có_mặt[origin] = giờ_sẵn_sàng; mọi trạm khác = ∞
for c in connections (từ sớm đến muộn):
    if (đang ngồi trên chuyến của c) or (có_mặt[c.from] <= c.dep):   # dùng được c
        đánh dấu đang ngồi trên chuyến của c
        có_mặt[c.to] = min(có_mặt[c.to], c.arr)
```

**Vì sao quét một lần là đủ?** Muốn dùng connection $c$ thì phải có mặt ở `c.from` trước `c.dep`. Mọi cách có mặt ở đó đều
đến từ một connection $c'$ đến nơi **trước** `c.dep`, nên $c'$ rời bến còn sớm hơn và **đã được quét trước** $c$.
Khi quét tới $c$ thì `có_mặt[c.from]` đã là giá trị cuối cùng cần biết.

## 3. Trạng thái và mã giả đầy đủ

Trong `CsaRouter.route(origin, dest, startTime, ledger, excludedTrips)`:

| Mảng | Kích thước | Ý nghĩa |
|---|---|---|
| `ready[s]` | số trạm | Thời điểm sớm nhất có thể **lên xe** tại trạm $s$ (đã cộng thời gian chuyển tuyến) |
| `readyPred[s]` | số trạm | "Vết": chặng nào đưa ta tới trạng thái `ready[s]` |
| `boardConn[t]` | số chuyến | Connection mà tại đó ta lên chuyến $t$; `null` = không ở trên chuyến $t$ |
| `boardPred[t]` | số chuyến | Vết tại trạm lên chuyến $t$ |
| `bestArr`, `bestPred` | 1 | Giờ đến đích tốt nhất hiện có và vết của nó |

```
ready[origin] = startTime
for f in footpath từ origin: ready[f.to] = startTime + f.walk            # đi bộ ngay từ đầu

for c in connections:
    if c.dep < startTime: continue                                       # xe đã chạy
    if c.dep >= bestArr: break                                           # (A) dừng sớm
    if c.trip bị loại: continue
    seatOk = (ledger == null) or ledger.hasSeat(c.trip, c.seg)
    if đang trên c.trip and not seatOk: rời chuyến                       # (B) hết ghế đoạn này
    if không trên c.trip:
        if seatOk and ready[c.from] <= c.dep and c.from không đóng lúc c.dep:
            lên chuyến tại c                                              # boardConn[trip] = c
        else: continue
    # đang ngồi trên xe qua đoạn c, có thể xuống ở c.to lúc c.arr
    if c.to đóng lúc c.arr: continue                                     # ngồi tiếp, không xuống được
    if c.to == dest: bestArr = min(bestArr, c.arr)
    ready[c.to] = min(ready[c.to], c.arr + minTransfer)                   # (C) chuyển tuyến tại chỗ
    for f in footpath từ c.to:
        if f.to == dest: bestArr = min(bestArr, c.arr + f.walk)           # đi bộ tới đích
        else: ready[f.to] = min(ready[f.to], c.arr + minTransfer + f.walk) # (D) đi bộ chuyển tuyến
```

Bốn chỗ đánh dấu:
- **(A) Dừng sớm:** connection rời sau `bestArr` không thể giúp tới đích sớm hơn `bestArr`.
  Đây là lý do CSA chỉ phải xét 12–20% danh sách (mục 11).
- **(B) Hết ghế:** nếu đang ngồi trên xe mà đoạn kế tiếp hết ghế thì không thể ngồi tiếp, coi như đã xuống.
- **(C)** Lên xe khác **tại cùng trạm** cần thêm `minTransfer`.
- **(D)** Đi bộ sang trạm khác cần `minTransfer + walk`.

## 4. Chạy tay trên kịch bản của đề

Dữ liệu (`scenarios/demo_spec.txt`), $T_{tr} = 120$ s:

| Chuyến | Sức chứa | Lịch |
|---|---|---|
| T1 | 1 | A 08:05 → B 08:10 → D 08:25 → E 08:27 |
| T2 | 1 | B 08:12 → C 08:22 → E 08:32 |

**Bước 0 — danh sách connection đã sắp theo giờ rời:**

| # | Connection | Đoạn | Rời | Đến |
|---|---|---|---|---|
| c1 | T1 A→B | T1 đoạn 0 | 08:05 | 08:10 |
| c2 | T1 B→D | T1 đoạn 1 | 08:10 | 08:25 |
| c3 | T2 B→C | T2 đoạn 0 | 08:12 | 08:22 |
| c4 | T2 C→E | T2 đoạn 1 | 08:22 | 08:32 |
| c5 | T1 D→E | T1 đoạn 2 | 08:25 | 08:27 |

**Truy vấn: R2 từ B tới E, sẵn sàng 08:00, khi R1 đã giữ ghế T1 đoạn 0 và 1** (sổ ghế: T1 = [1, 1, 0], T2 = [0, 0]).

Khởi tạo: `ready[B] = 08:00`, các trạm khác $= \infty$, `bestArr` $= \infty$.

| Quét | Kiểm tra | Hành động | Trạng thái sau |
|---|---|---|---|
| c1 T1 A→B 08:05 | không ở trên T1; `ready[A]` $= \infty > 08{:}05$ | bỏ qua | — |
| c2 T1 B→D 08:10 | `hasSeat(T1, 1)`: $1 < 1$? **Sai** | hết ghế → bỏ qua | — |
| c3 T2 B→C 08:12 | còn ghế; `ready[B]` $= 08{:}00 \le 08{:}12$ | **lên T2 tại B** | `ready[C]` $= 08{:}22 + 2' = 08{:}24$ |
| c4 T2 C→E 08:22 | đang trên T2, còn ghế | xuống được ở E lúc 08:32 = đích | `bestArr` $= 08{:}32$ |
| c5 T1 D→E 08:25 | $08{:}25 < 08{:}32$ nên chưa dừng; không trên T1; `ready[D]` $= \infty$ | bỏ qua | — |

Hết danh sách. **Kết quả: [T2] B 08:12 → E 08:32.** Đúng như đề yêu cầu.

**Cùng truy vấn nhưng xe trống** (`ledger = null`):

| Quét | Hành động | Trạng thái sau |
|---|---|---|
| c1 | `ready[A]` $= \infty$, bỏ qua | — |
| c2 | `ready[B]` $= 08{:}00 \le 08{:}10$, **lên T1 tại B** | `ready[D]` $= 08{:}27$ |
| c3 | lên T2 tại B | `ready[C]` $= 08{:}24$ |
| c4 | trên T2, tới E 08:32 | `bestArr` $= 08{:}32$ |
| c5 | $08{:}25 < 08{:}32$; **đang trên T1** (từ c2) → tới E 08:27 | `bestArr` $= 08{:}27$ |

Kết quả: **[T1] B 08:10 → E 08:27**, nhanh hơn 5 phút. Đây chính là nguồn gốc của tranh chấp: nếu R2 được đặt trước,
R2 lấy đoạn B–D của T1 và R1 mất chuyến (xem role 3).

## 5. Truy vết hành trình

CSA chỉ cho **giờ** đến. Muốn biết **đi chuyến nào, chuyển ở đâu** thì phải lưu "vết" (predecessor).

Mỗi `Pred` gồm một `Leg` (chặng vừa đi) và con trỏ `prev` tới `Pred` trước đó. Các `Pred` tạo thành một
**danh sách liên kết đơn bất biến**, đi ngược từ đích về gốc:

```
bestPred ─► [RIDE T2 B→E] ─► [ORIGIN]                                   (R2 ở mục 4)
bestPred ─► [RIDE Y1 H→Q] ─► [RIDE X1 P→H] ─► [ORIGIN]                   (R1 kịch bản chuyển tuyến)
```

Vì sao dùng danh sách liên kết mà không dùng `List<Leg>` cho mỗi trạm? Nhiều trạm có thể có **chung phần đầu**
hành trình. Danh sách liên kết cho phép chúng **dùng chung** các nút phía trước, nên mỗi lần cập nhật chỉ tạo **một** nút mới,
$O(1)$, thay vì sao chép cả danh sách.

Dựng hành trình (`buildItinerary`): đi từ `bestPred` theo `prev`, đẩy từng chặng vào **stack**, rồi pop ra để có thứ tự xuôi.

Khi lên một chuyến, ta lưu `boardPred[trip] = readyPred[from]`, tức vết **tại thời điểm lên xe**. Vết này không bị thay đổi
về sau, vì `ready[from]` chỉ có thể giảm nhờ một connection rời bến sớm hơn, mà các connection đó đã được quét hết.

## 6. Chuyển tuyến và đi bộ

Bảng quy tắc đầy đủ ở [00-tong-quan.md §4](00-tong-quan.md#4-quy-tắc-thời-gian--phần-dễ-sai-nhất). Trong CSA:

| Tình huống | Code |
|---|---|
| Lên xe ngay tại origin | `ready[origin] = startTime` |
| Đi bộ từ origin | `ready[f.to] = startTime + f.seconds` |
| Xuống xe rồi lên xe khác cùng trạm | `ready[to] = arr + minTransfer` |
| Xuống xe, đi bộ, lên xe khác | `ready[f.to] = arr + minTransfer + f.seconds` |
| Xuống xe, đi bộ tới đích | `bestArr = arr + f.seconds` |
| Ngồi tiếp trên cùng chuyến | không qua `ready` mà qua `boardConn[trip] != null` |

**Ví dụ (test `csaWalkClosedExcluded`):** X tới H lúc 08:10, footpath H→W 120 s, `minTransfer` = 60 s, Z rời W lúc 08:14.

$$\text{ready}[W] = 08{:}10{:}00 + 60\,s + 120\,s = 08{:}13{:}00 \le 08{:}14 \Rightarrow \text{kịp Z}$$

**Ví dụ (test `csaRespectsMinTransfer`):** X1 tới H 08:10, Y1 rời H 08:11, Y2 rời H 08:12, $T_{tr}$ = 120 s.
$\text{ready}[H] = 08{:}12$. Y1 rời 08:11 < 08:12 nên **không kịp**; Y2 rời 08:12 ≤ 08:12 nên kịp. Kết quả đi Y2.

**Giới hạn:** chỉ đi bộ **một bước** (không nối footpath này với footpath khác). Generator tạo footpath giữa mọi cặp trạm
trong 400 m, nên thực tế không mất hành trình. Muốn hỗ trợ đi bộ nhiều bước thì cần "đóng bắc cầu" (transitive closure)
tập footpath trước khi chạy.

## 7. CSA có xét ghế

Truyền `ledger` khác `null` thì CSA chỉ dùng **đoạn còn ghế**: `ledger.hasSeat(trip, segIdx)` nghĩa là
$\text{occupied} < \text{capacity}$.

**Vì sao như vậy là đúng cho một khách?** Hành trình của một khách đi qua mỗi đoạn tối đa một lần (thời gian luôn tăng),
nên điều kiện "mọi đoạn trên hành trình còn ít nhất một ghế" là **đủ** để giữ được ghế cho khách đó.
CSA với ràng buộc này cho hành trình **sớm nhất trong số các hành trình còn ghế**.

**Lưu ý (B) ở mục 3:** khi đang ngồi trên xe mà đoạn tiếp theo hết ghế, ta **rời chuyến** (`boardConn[trip] = null`).
Khách đã được ghi nhận `ready` ở các trạm phía trước, nên vẫn có thể xuống ở đó rồi chuyển sang xe khác.

**Nhưng CSA có ghế không giải quyết được tranh chấp giữa nhiều khách**: nó tham lam cho **từng** khách. Điều phối nhiều
khách là việc của role 3.

## 8. Trạm đóng và loại chuyến

- `Stop.closedFrom`: không lên xe tại `from` nếu đóng lúc `c.dep`, không xuống ở `to` nếu đóng lúc `c.arr`,
  không đi bộ tới trạm đóng. Xe vẫn **chạy ngang qua** nên khách ngồi trên xe đi tiếp bình thường.
- Origin đang đóng **không** làm CSA trả về `null` ngay, vì khách vẫn có thể đi bộ ra trạm khác. Việc lên xe tại trạm đóng
  đã bị chặn trong vòng quét. (Còn `Planner.validate` từ chối yêu cầu **mới** xuất phát từ trạm đóng, đó là quy định
  ở tầng nghiệp vụ.)
- `excludedTrips`: tập id chuyến không được dùng. Dùng cho `AlternativeFinder`.

## 9. k phương án thay thế

Role 3 cần biết "khách này còn bao nhiêu cách đi khác" (Hardest-first) và cần danh sách ứng viên (Branch&Bound).

`AlternativeFinder.find(r, k, ledger)` duyệt **theo chiều rộng** (BFS) trên **tập chuyến bị loại**:

```
queue = [ {} ]                       # bắt đầu: không loại chuyến nào
while queue không rỗng và chưa đủ k và chưa quá maxRuns (30) lần CSA:
    E = queue.dequeue()
    nếu E đã thử: bỏ qua             # HashSet<Set<Integer>> chống lặp
    P = CSA(r, loại E)
    nếu P mới (so theo signature): thêm vào kết quả
    với mỗi chuyến t mà P dùng: queue.enqueue(E ∪ {t})
```

**Ví dụ** R2 (B→E) trong kịch bản đề, xe trống:
- $E = \{\}$: CSA cho T1 B→E 08:27. Đẩy $\{T1\}$.
- $E = \{T1\}$: CSA cho T2 B→E 08:32. Đẩy $\{T1, T2\}$.
- $E = \{T1, T2\}$: không có đường.

Kết quả: **2 phương án**. Còn R1 (A→D) chỉ có T1, loại T1 thì hết đường: **1 phương án**.

Vì sao BFS mà không DFS? BFS loại **ít chuyến trước**, nên các phương án tìm được "gần" phương án tốt nhất.
DFS có thể đi sâu vào những tập loại rất lớn và cho phương án tệ.

## 10. Vì sao CSA đúng?

**Lập luận** (mục 2): mọi cách tới `c.from` kịp lên $c$ đều đến từ connection có giờ rời sớm hơn $c$, đã được quét trước.
Khi giờ rời bằng nhau, thứ tự sắp xếp phụ `(arr, trip, segIdx)` đảm bảo các đoạn của **cùng một chuyến** được quét đúng
thứ tự. Đi bộ và chuyển tuyến luôn cộng thêm thời gian dương, nên không thể "đuổi kịp" connection có cùng giờ rời.

**Kiểm chứng bằng cài đặt tham chiếu** (`ReferenceRouter`): một thuật toán viết **hoàn toàn khác**. Không sắp xếp; xáo trộn
ngẫu nhiên thứ tự connection; lặp "thả lỏng" (relaxation) cho tới khi không còn gì thay đổi, giống Bellman-Ford.
Chậm, nhưng hiển nhiên đúng vì nó dừng ở điểm bất động. Test `csaMatchesReference`: **300 truy vấn ngẫu nhiên trên 3 thành
phố, giờ đến khớp 100%**. Mọi hành trình CSA trả về còn được checker xác nhận hợp lệ.

## 11. Độ phức tạp và số đo

- Sắp xếp connection: $O(C \log C)$, chỉ làm khi nạp mạng hoặc khi có sự kiện trễ chuyến (`rebuildConnections`).
- Mỗi truy vấn: $O(C + \sum \text{bậc footpath})$, bộ nhớ $O(S + T)$ với $S$ trạm, $T$ chuyến.

Đo trên 2 000 truy vấn ngẫu nhiên (07:00–08:00):

| Trạm | Connection | TB | p50 | p95 | Connection thực sự xét |
|---|---|---|---|---|---|
| 51 | 3 740 | 14 µs | 12.5 µs | 27 µs | 11.7% |
| 104 | 8 624 | 40 µs | 31 µs | 75 µs | 16.4% |
| 201 | 31 812 | 190 µs | 148 µs | 385 µs | 19.6% |

Tỉ lệ connection thực sự xét thấp nhờ hai việc: bỏ qua connection rời trước giờ xuất phát, và dừng sớm khi `c.dep >= bestArr`.

## 12. Tự viết lại từ đầu

1. **`Connection` + `Network.rebuildConnections()`**: sinh mọi `(trip, segIdx)`, sắp theo `(dep, arr, tripId, segIdx)`.
   Kiểm tra: in danh sách của `demo_spec.txt`, phải ra đúng 5 dòng như bảng mục 4.
2. **CSA chỉ giờ đến, không chuyển tuyến tối thiểu, không đi bộ, không ghế.** Một mảng `earliest[]` và một mảng
   `onTrip[]` kiểu boolean. Kiểm tra: R1 tới D 08:25, R2 tới E 08:27.
3. **Thêm `minTransfer`**: tách `ready[]` (lên được xe) khỏi giờ đến. Kiểm tra: `csaRespectsMinTransfer`.
4. **Thêm truy vết `Pred`** và `buildItinerary` với stack. In hành trình ra để nhìn.
5. **Thêm footpath** (origin, chuyển tuyến, tới đích). Kiểm tra: `csaWalkClosedExcluded`.
6. **Thêm dừng sớm** `if (c.dep() >= bestArr) break;`. Kiểm tra: kết quả không đổi, `lastScanned` giảm.
7. **Thêm `ledger`** (dùng `ArraySeatLedger` của role 3). Kiểm tra: R2 bị đẩy sang T2.
8. **Thêm trạm đóng + `excludedTrips`.**
9. **Viết `ReferenceRouter`** và test so sánh ngẫu nhiên. Đây là test đáng tin nhất của role này.
10. **`AlternativeFinder`** với `LinkedQueue`. Kiểm tra: R2 có 2 phương án, R1 có 1.

## 13. Câu hỏi thầy có thể hỏi

**CSA khác Dijkstra ở điểm nào? Cái nào nhanh hơn?**
Dijkstra cần priority queue và một đồ thị tường minh. CSA chỉ duyệt mảng đã sắp xếp một lần, không cần heap, truy cập bộ nhớ
tuần tự (thân thiện cache). Với bài toán earliest arrival trên lịch chạy, CSA thường nhanh hơn. Đổi lại, CSA cần
sắp xếp lại khi lịch thay đổi.

**Nếu hai connection có cùng giờ rời thì sao?**
Thứ tự phụ `(arr, trip, segIdx)`. Quan trọng nhất là các đoạn của cùng một chuyến phải đúng thứ tự, nếu không khách
"ngồi trên xe" sẽ bị gián đoạn. Chuyển tuyến luôn cần thời gian dương nên không bị ảnh hưởng.

**Hành trình CSA trả về có ít chuyển tuyến nhất không?**
Không nhất thiết. CSA tối ưu **giờ đến**. Muốn tối ưu đồng thời giờ đến và số lần chuyển (Pareto) thì cần biến thể
"profile CSA" hoặc RAPTOR. Nhóm sắp các phương án thay thế theo giờ đến rồi số lần chuyển.

**CSA có xét ghế thì có tối ưu cho cả nhóm khách không?**
Không. Nó tối ưu cho **một** khách với sổ ghế hiện tại. Phần điều phối nhiều khách nằm ở role 3.

**Vì sao không dùng A\* cho xe buýt như cho đi bộ?**
A\* cần một heuristic chặn dưới cho "thời gian còn lại". Với xe buýt, thời gian phụ thuộc vào **lịch** (có khi phải chờ),
nên khoảng cách / tốc độ tối đa chỉ là cận dưới rất lỏng, A\* hầu như không tiết kiệm được gì. CSA tận dụng cấu trúc thời gian tốt hơn.

**Làm sao bạn biết CSA đúng?**
So với `ReferenceRouter` (thuật toán khác hẳn) trên 300 truy vấn ngẫu nhiên, khớp 100%. Mọi kết quả qua checker.
Có test cố định cho từng quy tắc thời gian.
