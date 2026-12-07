package com.busplanner.ds;

/**
 * Disjoint Set Union (Union-Find) với path compression + union by size.
 * Gần như O(1) mỗi thao tác. Dùng để kiểm tra bản đồ WFC có liên thông không.
 */
public class UnionFind {
    private final int[] parent;
    private final int[] size;

    public UnionFind(int n) {
        parent = new int[n];
        size = new int[n];
        for (int i = 0; i < n; i++) { parent[i] = i; size[i] = 1; }
    }

    public int find(int x) {
        while (parent[x] != x) {
            parent[x] = parent[parent[x]]; // path compression (nén nửa đường)
            x = parent[x];
        }
        return x;
    }

    /** @return true nếu a và b trước đó thuộc hai tập khác nhau. */
    public boolean union(int a, int b) {
        int ra = find(a), rb = find(b);
        if (ra == rb) return false;
        if (size[ra] < size[rb]) { int t = ra; ra = rb; rb = t; }
        parent[rb] = ra;               // gắn cây nhỏ vào cây lớn
        size[ra] += size[rb];
        return true;
    }

    public int componentSize(int x) { return size[find(x)]; }
}
