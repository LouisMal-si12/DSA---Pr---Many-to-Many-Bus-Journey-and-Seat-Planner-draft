# Role 3 — Ghế theo đoạn và điều phối nhiều khách

> Bạn phụ trách hai câu hỏi: **"đoạn này còn ghế không, giữ ghế thế nào cho an toàn?"** và
> **"khi các khách tranh nhau ghế, ai đi chuyến nào?"**. Đây là phần trả lời trực tiếp "design decision to defend" của đề,
> và là phần có nhiều cấu trúc dữ liệu nhất để trình bày.
> Đọc [00-tong-quan.md](00-tong-quan.md) và mục 4, 7, 9 của [role 2](role2-tim-hanh-trinh.md) trước.

| File | Nội dung |
|---|---|
| `seats/SeatLedger.java` | Interface sổ ghế |
| `seats/ArraySeatLedger.java` | Cài đặt bằng mảng, $O(L)$ mỗi thao tác |
| `seats/SegmentTreeSeatLedger.java` + `ds/SegmentTree.java` | Cài đặt bằng cây phân đoạn có lazy propagation, $O(\log L)$ |
| `seats/ReservationManager.java` | Giữ ghế "tất cả hoặc không" + rollback bằng stack |
| `coord/Planner.java` | Lớp cha: `bookGreedy`, xác định mã lý do |
| `coord/FifoPlanner.java` | Baseline theo thứ tự đặt chỗ (queue) |
| `coord/HardestFirstPlanner.java` | Heuristic "khó trước" (min-heap) |
| `coord/BranchAndBoundPlanner.java` | Tìm kiếm có cắt nhánh; `prune = false` thành brute force |
| `coord/PlanResult.java` | Chỉ số: phục vụ, chờ TB, đi TB, thời gian tính |

## Mục lục
1. [Ghế theo đoạn: vì sao không đếm theo cả chuyến](#1-ghế-theo-đoạn)
2. [Sổ ghế bằng mảng](#2-sổ-ghế-bằng-mảng)
3. [Cây phân đoạn với lazy propagation](#3-cây-phân-đoạn-với-lazy-propagation)
4. [Giữ ghế "tất cả hoặc không" và rollback](#4-giữ-ghế-tất-cả-hoặc-không-và-rollback)
5. [Bài toán điều phối](#5-bài-toán-điều-phối)
6. [FIFO — baseline của đề](#6-fifo--baseline)
7. [Hardest-first](#7-hardest-first)
8. [Branch and Bound](#8-branch-and-bound)
9. [Kết quả đo và cách diễn giải](#9-kết-quả-đo-và-cách-diễn-giải)
10. [Tự viết lại từ đầu](#10-tự-viết-lại-từ-đầu)
11. [Câu hỏi thầy có thể hỏi](#11-câu-hỏi-thầy-có-thể-hỏi)

---

## 1. Ghế theo đoạn

Chuyến T1 đi A → B → D → E, sức chứa 1. Nếu đếm theo **cả chuyến** thì R1 (A→D) chiếm ghế duy nhất và không ai đi T1
được nữa. Thực tế ghế đó **trống trên đoạn D→E** sau khi R1 xuống. Vì vậy phải đếm theo **đoạn**:

| Đoạn | 0 (A–B) | 1 (B–D) | 2 (D–E) |
|---|---|---|---|
| R1 lên A (chỉ số 0), xuống D (chỉ số 2) | **1** | **1** | 0 |

**Quy tắc:** lên ở chỉ số $b$, xuống ở chỉ số $a$ thì chiếm các đoạn $b, b+1, \dots, a-1$.

Hai thao tác cần có:
- **Kiểm tra còn ghế** cho chặng $[b, a)$: $\max_{s=b}^{a-1} \text{occ}[s] < \text{capacity}$. Đây là **truy vấn max trên đoạn**.
- **Giữ ghế:** $\text{occ}[s] \mathrel{+}= 1$ với mọi $s \in [b, a-1]$. Đây là **cập nhật cộng trên đoạn**.

Hai thao tác này chính là bài toán kinh điển "range add + range max".

Trong GUI, tab "Ghế theo đoạn" vẽ đúng bảng này cho mọi chuyến có khách (ảnh: kịch bản đề sau khi FIFO xếp R1, R2):

![Ghế theo đoạn](img/06_spec_seats.png)

## 2. Sổ ghế bằng mảng

`ArraySeatLedger`: mỗi chuyến một `int[]` dài bằng số đoạn, tạo lười (lazily) bằng `HashMap` khi chuyến được dùng lần đầu.
Hai thao tác đều duyệt từng phần tử, nên mất $O(L)$ với $L$ là độ dài chặng.

Một bug đã sửa (test ngẫu nhiên bắt được): ban đầu `maxOccupied` khởi tạo `m = 0`, nên kết quả bị kẹp dưới 0
trong khi cây phân đoạn trả max thật. Bản đúng khởi tạo `m = a[fromSeg]`. Bài học: hai cài đặt của cùng một interface
phải cho **cùng kết quả trên mọi đầu vào**, kể cả đầu vào "không bao giờ xảy ra".

## 3. Cây phân đoạn với lazy propagation

### 3.1 Cấu trúc
Cây nhị phân, mỗi nút quản lý một đoạn chỉ số $[lo, hi]$. Gốc (nút 1) quản lý $[0, n-1]$. Nút $i$ có con trái $2i$, con phải
$2i + 1$, quản lý hai nửa. Mảng dài $4n$ là đủ.

- `tree[i]` = max của đoạn nút $i$ quản lý (đã tính cả phần cộng đang hoãn của chính nút đó).
- `lazy[i]` = lượng **cần cộng thêm cho các con** nhưng chưa đẩy xuống.

**Ý tưởng lazy:** khi cộng $v$ cho cả đoạn $[l, r]$, nếu một nút nằm **trọn** trong $[l, r]$ thì chỉ cần
`tree[i] += v; lazy[i] += v` rồi **dừng**, không đi xuống các con. Khi nào cần đi qua nút đó (truy vấn hoặc cập nhật một
phần) thì mới `push` phần hoãn xuống hai con. Nhờ vậy mỗi thao tác chỉ chạm $O(\log n)$ nút.

### 3.2 Ví dụ tính tay: chuyến 4 đoạn
Cây với $n = 4$:

```
                 nút 1 [0,3]
              /               \
       nút 2 [0,1]          nút 3 [2,3]
        /      \              /      \
  nút 4 [0]  nút 5 [1]   nút 6 [2]  nút 7 [3]
```

**Thao tác 1: khách X lên ở trạm 0, xuống ở trạm 3, nên `rangeAdd(0, 2, +1)`.**

| Nút | Đoạn | So với [0,2] | Việc làm | tree | lazy |
|---|---|---|---|---|---|
| 1 | [0,3] | giao một phần | push (không có gì), đi xuống | | |
| 2 | [0,1] | **nằm trọn** | cộng tại chỗ, **dừng** | 1 | 1 |
| 3 | [2,3] | giao một phần | push, đi xuống | | |
| 6 | [2] | nằm trọn | cộng tại chỗ | 1 | 1 |
| 7 | [3] | không giao | bỏ qua | 0 | 0 |
| 3 | | | cập nhật $\max(1, 0)$ | 1 | 0 |
| 1 | | | cập nhật $\max(1, 1)$ | 1 | 0 |

Nút 4 và 5 **chưa được đụng tới**, vẫn bằng 0, nhưng `lazy[2] = 1` "nhớ" rằng chúng nợ +1.

**Thao tác 2: khách Y lên ở 1, xuống ở 4, nên `rangeAdd(1, 3, +1)`.**

| Nút | Việc làm | tree | lazy |
|---|---|---|---|
| 1 | giao một phần, đi xuống | | |
| 2 [0,1] | giao một phần → **push**: nút 4 và 5 nhận +1 (tree = 1, lazy = 1), lazy[2] = 0 | | 0 |
| 4 [0] | không giao | 1 | 1 |
| 5 [1] | nằm trọn: +1 | **2** | 2 |
| 2 | cập nhật $\max(1, 2)$ | 2 | 0 |
| 3 [2,3] | nằm trọn: +1 | 2 | 1 |
| 1 | cập nhật $\max(2, 2)$ | 2 | 0 |

Giá trị thật của 4 đoạn là $[1, 2, 2, 1]$ (đã kiểm chứng bằng chương trình).

**Truy vấn `rangeMax(0, 1)`:** nút 1 → nút 2 nằm trọn → trả về `tree[2] = 2`. Nếu sức chứa là 2 thì **khách thứ ba
không đi được** chặng nào chạm đoạn 0 hoặc 1.

**Truy vấn `rangeMax(3, 3)`:** nút 1 → nút 3 giao một phần → **push** (nút 6: 1 + 1 = 2, nút 7: 0 + 1 = 1) → nút 7 → **1**.

### 3.3 Mảng hay cây phân đoạn?
Lý thuyết nói cây nhanh hơn ($O(\log L)$ so với $O(L)$). Đo thật (1 triệu thao tác ngẫu nhiên):

| Số trạm mỗi chuyến $L$ | Mảng (ns/thao tác) | Cây (ns/thao tác) | Nhanh hơn |
|---|---|---|---|
| 8 | 52 | 95 | Mảng |
| 50 | 73 | 224 | Mảng |
| 200 | 115 | 404 | Mảng |
| 1 000 | 449 | 493 | Mảng (sát nút) |
| 5 000 | 1 955 | 737 | **Cây** |

**Diễn giải:** chuyến xe buýt thật có 10–40 trạm. Ở cỡ này, mảng chạy ít lệnh, truy cập liên tục, được CPU cache rất tốt;
còn cây có đệ quy và nhảy bộ nhớ. Cây chỉ thắng khi $L$ khoảng vài nghìn. **Kết luận trung thực:** với bài này, mảng là
lựa chọn đúng về hiệu năng. Cây phân đoạn được giữ lại sau interface `SeatLedger` để chứng minh bằng số đo, và để dùng
nếu mở rộng sang chuyến rất dài (ví dụ tàu đường dài có hàng nghìn điểm dừng theo thời gian). Đây là câu trả lời tốt
khi thầy hỏi "vì sao không chỉ dùng segment tree".

## 4. Giữ ghế "tất cả hoặc không" và rollback

Hành trình có chuyển tuyến chiếm ghế trên **nhiều chuyến**. Nếu giữ được chuyến 1 mà chuyến 2 hết ghế thì phải **trả lại**
ghế chuyến 1. Nếu không, ghế bị "rò" mà không ai dùng.

`ReservationManager.reserve(it)`:

```java
ArrayStack<Leg> done = new ArrayStack<>();
for (Leg leg : it.legs) {
    if (!leg.isRide()) continue;
    if (!ledger.canRide(leg.trip, leg.boardIdx, leg.alightIdx)) {
        while (!done.isEmpty()) {                          // rollback theo thứ tự ngược (LIFO)
            Leg undo = done.pop();
            ledger.add(undo.trip, undo.boardIdx, undo.alightIdx - 1, -1);
        }
        return false;                                      // sổ ghế y như trước khi gọi
    }
    ledger.add(leg.trip, leg.boardIdx, leg.alightIdx - 1, +1);
    done.push(leg);
}
return true;
```

Giống "undo" trong trình soạn thảo: mỗi việc đã làm được ghi vào stack, khi cần huỷ thì làm ngược lại từ việc mới nhất.

**Ví dụ (test `reservationRollback`):** T2 sức chứa 1 đã có người ngồi đoạn 1–2. Hành trình [T1 0→2, T2 2→3]:
giữ T1 thành công (push), T2 đoạn 2 đã đầy nên pop T1 và trả ghế. Sau đó kiểm tra T1 các đoạn đều về 0.

**Bất biến quan trọng** (test `assertLedgerMatches` chạy sau mọi planner và mọi sự kiện):
$$\text{ledger.occupied}(t, s) = \#\{\text{booking đang phục vụ có chặng trên } t \text{ phủ đoạn } s\}$$

## 5. Bài toán điều phối

Đầu vào: $n$ yêu cầu, mạng lưới, sổ ghế. Đầu ra: mỗi yêu cầu một hành trình đã giữ ghế, hoặc bị từ chối kèm lý do.

**Mục tiêu** (so sánh theo thứ tự từ điển, *lexicographic*):
1. Số khách được phục vụ: càng **nhiều** càng tốt.
2. Tổng thời gian hành trình $\sum (\text{giờ đến} - \text{giờ sẵn sàng})$: càng **ít** càng tốt.

Bài toán gán tổng quát là NP-khó, vì mỗi khách có nhiều lựa chọn và chúng chặn nhau qua ghế, giống bài toán
"unsplittable multi-commodity flow". Vì vậy có ba mức: nhanh và đơn giản (FIFO), heuristic (Hardest-first), và tìm kiếm có cắt
nhánh trên tập ứng viên (Branch&Bound).

**Mã lý do** (`Planner.explainFailure`) khi không đặt được:
1. Dữ liệu sai → `INVALID_REQUEST`; trạm đi đang đóng → `STOP_CLOSED`.
2. Chạy lại CSA **bỏ qua ghế**: có đường → `NO_SEAT` (thiếu ghế mới là nguyên nhân).
3. Không có đường mà trạm đích có lệnh đóng → `STOP_CLOSED`; còn lại → `NO_ROUTE`.

## 6. FIFO — baseline

```
queue ← các yêu cầu theo thứ tự gửi tới
while queue không rỗng:
    r = queue.dequeue()
    P = CSA(r, có xét ghế)               # hành trình sớm nhất còn ghế
    nếu P != null: reserve(P) → phục vụ; ngược lại → từ chối + lý do
```

Đơn giản, nhanh, công bằng theo nghĩa "ai đến trước được trước". Nhưng **không tối ưu**.

**Phản ví dụ** (`demo_conflict.txt`, R2 gửi trước R1):
1. R2 (B→E): CSA cho T1 B 08:10 → E 08:27 (sớm nhất). Giữ T1 đoạn 1, 2.
2. R1 (A→D): T1 đoạn 0 còn ghế nên lên được ở A, nhưng đoạn 1 (B–D) đã đầy nên phải xuống ở B, và từ B không có xe nào tới D.
   Bỏ qua ghế thì vẫn có đường, nên lý do là `NO_SEAT`.

Kết quả: **1/2**.

## 7. Hardest-first

**Nhận xét:** khách có **ít phương án** dễ "mắc kẹt" nếu người khác lấy mất ghế của họ. Khách nhiều phương án thì vẫn còn
đường khác. Vậy hãy xếp khách **khó** trước.

```
for r in requests:
    options[r] = số hành trình khác nhau (tối đa k = 3) khi xe trống    # AlternativeFinder của role 2
heap ← mọi yêu cầu, khoá (options, earliestDep, id)                     # MinHeap: ít phương án ra trước
while heap không rỗng: r = heap.poll(); đặt tham lam như FIFO
```

**Ví dụ** (cùng kịch bản): `options[R1]` = 1 (chỉ T1), `options[R2]` = 2 (T1 hoặc T2).
Heap cho R1 ra trước, R1 giữ T1 A→D. Sau đó R2: T1 đoạn B–D đầy, CSA cho T2 B 08:12 → E 08:32. Kết quả: **2/2**.

Đổi lại, R2 tới muộn hơn 5 phút so với khi đi T1. Đây là đánh đổi *thời gian của một người* lấy *số người được phục vụ*.

Chi phí: thêm $k$ lần CSA cho mỗi khách (đếm phương án) và $O(n \log n)$ cho heap.

## 8. Branch and Bound

### 8.1 Không gian tìm kiếm
Mỗi khách $i$ có danh sách **ứng viên** $C_i$ = $k$ hành trình thay thế (xe trống) ∪ hành trình mà Hardest-first đã chọn,
cộng thêm lựa chọn "**không phục vụ**". Cây tìm kiếm: tầng $i$ quyết định cho khách thứ $i$.
Nút con hợp lệ khi `reserve` thành công (còn ghế). **Quay lui** bằng `release`.

```
dfs(i, served, travel):
    if i == n: cập nhật lời giải tốt nhất nếu (served, -travel) lớn hơn; return
    if cắt nhánh được: return
    for P in C[i] (sắp theo giờ đến):
        if reserve(P):
            dfs(i+1, served+1, travel + thời_gian(P))
            release(P)
    dfs(i+1, served, travel)                       # khách i không được phục vụ
```

### 8.2 Ba kỹ thuật làm cây nhỏ lại
1. **Lời giải ban đầu (incumbent) = kết quả Hardest-first.** Có ngay một cận tốt từ đầu, và đảm bảo kết quả
   **không bao giờ tệ hơn Hardest-first** (có test).
2. **Thứ tự duyệt:** khách ít ứng viên đặt ở gốc cây. Cây hẹp ở trên thì cắt nhánh sớm hơn.
3. **Cận (bound):** giả sử mọi khách còn lại đều được phục vụ bằng hành trình nhanh nhất của họ:
   $$\text{maxServed} = \text{served} + (n - i), \qquad \text{minTravel} = \text{travel} + \sum_{j \ge i} \min_{P \in C_j} t(P)$$
   Cắt nhánh nếu $\text{maxServed} < \text{bestServed}$, hoặc
   $\text{maxServed} = \text{bestServed}$ và $\text{minTravel} \ge \text{bestTravel}$.
   Tổng $\sum_{j \ge i} \min t$ được tính sẵn thành mảng hậu tố `minTravelSuffix[i]`.

### 8.3 Chạy tay trên `demo_conflict.txt`
Ứng viên (thời gian tính từ 08:00):
- R1: { T1 A→D tới 08:25 → **1500 s** }
- R2: { T1 B→E tới 08:27 → **1620 s**, T2 B→E tới 08:32 → **1920 s** }

Thứ tự duyệt: R1 (1 ứng viên), R2 (2 ứng viên).
`minTravelSuffix`: $[1] = 1620$, $[0] = 1500 + 1620 = 3120$.
Incumbent (Hardest-first): phục vụ 2, tổng $1500 + 1920 = 3420$ s.

| Nút | Tầng, served, travel | Cắt nhánh? | Việc làm |
|---|---|---|---|
| 1 | $i = 0$, 0, 0 | maxServed $= 2 = 2$; $0 + 3120 = 3120 < 3420$ → **không cắt** | R1 thử T1: reserve OK |
| 2 | $i = 1$, 1, 1500 | maxServed $= 2$; $1500 + 1620 = 3120 < 3420$ → không cắt | R2 thử T1: **reserve thất bại** (B–D đầy). Thử T2: OK |
| 3 | $i = 2$, 2, 3420 | lá | $3420 < 3420$? Không → không cập nhật |
| 4 | $i = 2$, 1, 1500 | lá (R2 không phục vụ) | $1 < 2$ → không cập nhật |
| 5 | $i = 1$, 0, 0 (R1 không phục vụ) | maxServed $= 0 + 1 = 1 < 2$ → **cắt** | — |

**5 nút** (đo bằng chương trình: `nodes=5`). Brute force (`prune = false`) duyệt **8 nút**. Cả hai cho cùng kết quả:
phục vụ 2, tổng 3420 s. Trên instance lớn hơn khoảng cách này lớn hơn nhiều; có test bắt buộc B&B duyệt ≤ số nút brute force.

### 8.4 Giới hạn và an toàn
- **Tối ưu trong tập ứng viên**, không phải trên mọi hành trình có thể. Một khách có thể có hành trình thứ $k + 1$ tốt hơn
  cho cả nhóm mà không nằm trong $C_i$. Tăng $k$ thì tốt hơn nhưng chậm hơn theo cấp số mũ.
- `nodeLimit` (mặc định 3 triệu, benchmark dùng 400 000) chặn trường hợp xấu. Nếu chạm giới hạn, `hitLimit = true`
  và trả về lời giải tốt nhất đã thấy (ít nhất bằng Hardest-first).
- Kiểm chứng: test `branchAndBoundOptimal` so với brute force trên 25 instance 7 khách, sức chứa 1. Số khách và
  tổng thời gian **bằng nhau ở mọi instance**.

## 9. Kết quả đo và cách diễn giải

Trung bình 15 thành phố mỗi dòng. Mọi kết quả qua checker: **0 vi phạm**. Bảng đầy đủ: [benchmark.md](benchmark.md).

| Khung | Trạm / khách / ghế | FIFO | Hardest-first | Branch&Bound |
|---|---|---|---|---|
| cao điểm | 50 / 10 / 1 | 10.00 phục vụ, đi 18.6' | 10.00, 18.4' | 10.00, **18.2'** |
| cuối ngày | 50 / 10 / 1 | 7.93 | **8.20** | **8.20**, đi 16.5' |
| cuối ngày | 100 / 30 / 2 | 22.07 | 22.07 | **22.40** |
| cuối ngày | 200 / 60 / 3 | 38.07 | 38.53 | **38.60** |

Bốn điều rút ra:
1. **Giờ cao điểm xe dày (6 phút/chuyến)**: ai cũng có chuyến sau, nên ba planner phục vụ như nhau. Khác biệt chỉ ở thời gian đi.
2. **Cuối ngày ghế khan hiếm**: FIFO thua. Đây là lúc câu hỏi của đề có ý nghĩa.
3. **Hardest-first có thể làm tăng thời gian đi trung bình** (ví dụ 21.6' lên 22.6'), vì nó ưu tiên số người được phục vụ hơn tốc độ.
   Branch&Bound sửa được điều này nhờ tiêu chí thứ hai.
4. **Branch&Bound không bao giờ kém Hardest-first**, nhưng tốn thời gian gấp 2–13 lần: khoảng 0.2 s với 60 khách khi
   `nodeLimit` = 400 000 (benchmark). GUI dùng mặc định 3 triệu nút nên có thể mất khoảng 1 s (đo được 0.7–0.9 s với 200 trạm, 60 khách).

## 10. Tự viết lại từ đầu

1. **`SeatLedger` interface** + **`ArraySeatLedger`**. Kiểm tra bằng tay với ví dụ R1 A→D ở mục 1.
2. **`ReservationManager`** với `ArrayStack`. Kiểm tra: `reservationRollback`.
3. **`FifoPlanner`** với `LinkedQueue` + `bookGreedy` + `explainFailure`. Kiểm tra: kịch bản tranh chấp ra 1/2, lý do `NO_SEAT`.
4. **`HardestFirstPlanner`** với `MinHeap`. Kiểm tra: kịch bản tranh chấp ra 2/2.
5. **`SegmentTree`**: viết `add` và `max` đệ quy, `push`. Kiểm tra: so với mảng trên 2 000 thao tác ngẫu nhiên (`segmentTreeMatchesArray`),
   rồi tự chạy lại ví dụ mục 3.2 và in các giá trị.
6. **`SegmentTreeSeatLedger`**. Kiểm tra: `ledgersAgree` (5 000 thao tác ngẫu nhiên, hai sổ ghế phải giống hệt).
7. **`BranchAndBoundPlanner`**: viết **brute force trước** (`prune = false`), rồi thêm incumbent, thứ tự duyệt, cận.
   Sau mỗi tối ưu, so lại với brute force.
8. **`assertLedgerMatches`**: chạy sau mọi planner trên 40 instance ngẫu nhiên.

## 11. Câu hỏi thầy có thể hỏi

**Chọn hành trình sớm nhất cho mỗi người có tối đa số người được phục vụ không?**
Không. Phản ví dụ mục 6: FIFO 1/2, Hardest-first 2/2. Số đo khung cuối ngày cũng cho thấy FIFO thua.

**Vì sao đếm ghế theo đoạn mà không theo chuyến?**
Ghế được dùng lại khi khách xuống. Đếm theo chuyến sẽ từ chối sai những khách đi đoạn sau (mục 1).

**Segment tree có thật sự nhanh hơn mảng không?**
Không, ở cỡ chuyến xe buýt thật thì không (mục 3.3). Chỉ khi chuyến dài vài nghìn điểm. Nhóm đo thật thay vì giả định.

**Vì sao cần rollback? Không thể kiểm tra hết rồi mới giữ sao?**
Được, nhưng giữa lúc kiểm tra và lúc giữ, trạng thái có thể đổi (trong B&B ta giữ/trả liên tục). Rollback làm thao tác
**nguyên tử** (atomic): sổ ghế không bao giờ ở trạng thái "giữ dở dang". Đây cũng là kỹ thuật dùng trong cơ sở dữ liệu (transaction).

**Branch&Bound có tối ưu không?**
Tối ưu **trong tập ứng viên** (đã kiểm chứng bằng brute force), không phải tối ưu tuyệt đối. Nói rõ giới hạn này (mục 8.4).

**Hardest-first có công bằng không?**
Nó ưu tiên người khó đi, nên có người đến trước lại bị đẩy sang chuyến muộn hơn. Đó là đánh đổi chính sách.
Có thể thêm trọng số "ai đặt trước" vào tiêu chí thứ hai nếu muốn cân bằng.

**Độ phức tạp của Branch&Bound?**
Tệ nhất $O\big(\prod_i (|C_i| + 1)\big)$, tức là mũ theo số khách. Thực tế nhờ cận và incumbent tốt nên nhỏ hơn rất nhiều,
và luôn bị chặn bởi `nodeLimit`.
