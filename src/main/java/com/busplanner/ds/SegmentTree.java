package com.busplanner.ds;

/**
 * Cây phân đoạn (segment tree) với lazy propagation, hỗ trợ:
 *   - rangeAdd(l, r, v): cộng v vào mọi phần tử a[l..r]
 *   - rangeMax(l, r):    trả về max(a[l..r])
 * Cả hai O(log n). Dùng để đếm số ghế đã đặt trên từng đoạn của một chuyến xe.
 *
 * Mỗi nút tree[node] = max của đoạn nó quản lý (đã tính cả lazy của chính nút đó).
 * lazy[node] = giá trị cần cộng thêm cho các con nhưng chưa đẩy xuống.
 */
public class SegmentTree {
    private final int n;
    private final int[] tree;
    private final int[] lazy;

    public SegmentTree(int n) {
        this.n = n;
        this.tree = new int[4 * Math.max(1, n)];
        this.lazy = new int[4 * Math.max(1, n)];
    }

    public int length() { return n; }

    public void rangeAdd(int l, int r, int v) {
        if (l > r) return;
        add(1, 0, n - 1, l, r, v);
    }

    public int rangeMax(int l, int r) {
        if (l > r) return 0;
        return max(1, 0, n - 1, l, r);
    }

    /** Lấy giá trị của một phần tử (đoạn dài 1). */
    public int get(int i) { return rangeMax(i, i); }

    private void push(int node) {
        if (lazy[node] != 0) {
            for (int child = 2 * node; child <= 2 * node + 1; child++) {
                tree[child] += lazy[node];
                lazy[child] += lazy[node];
            }
            lazy[node] = 0;
        }
    }

    private void add(int node, int lo, int hi, int l, int r, int v) {
        if (r < lo || hi < l) return;                 // không giao nhau
        if (l <= lo && hi <= r) {                     // nằm trọn trong [l, r]
            tree[node] += v;
            lazy[node] += v;
            return;
        }
        push(node);
        int mid = (lo + hi) / 2;
        add(2 * node, lo, mid, l, r, v);
        add(2 * node + 1, mid + 1, hi, l, r, v);
        tree[node] = Math.max(tree[2 * node], tree[2 * node + 1]);
    }

    private int max(int node, int lo, int hi, int l, int r) {
        if (r < lo || hi < l) return Integer.MIN_VALUE;
        if (l <= lo && hi <= r) return tree[node];
        push(node);
        int mid = (lo + hi) / 2;
        return Math.max(max(2 * node, lo, mid, l, r), max(2 * node + 1, mid + 1, hi, l, r));
    }
}
