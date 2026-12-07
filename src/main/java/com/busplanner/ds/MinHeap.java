package com.busplanner.ds;

import java.util.Arrays;
import java.util.Comparator;
import java.util.NoSuchElementException;

/**
 * Hàng đợi ưu tiên (priority queue) dạng binary min-heap lưu trong mảng.
 * Con của nút i là 2i+1 và 2i+2; cha của i là (i-1)/2.
 * add/poll O(log n), peek O(1).
 * Dùng cho: A*, hàng đợi sự kiện theo thời gian, heuristic "khó trước".
 */
public class MinHeap<T> {
    private Object[] heap = new Object[16];
    private int size;
    private final Comparator<? super T> cmp;

    public MinHeap(Comparator<? super T> cmp) { this.cmp = cmp; }

    public void add(T value) {
        if (size == heap.length) heap = Arrays.copyOf(heap, size * 2);
        heap[size] = value;
        siftUp(size++);
    }

    @SuppressWarnings("unchecked")
    public T poll() {
        if (size == 0) throw new NoSuchElementException("heap rỗng");
        T top = (T) heap[0];
        heap[0] = heap[--size];
        heap[size] = null;
        if (size > 0) siftDown(0);
        return top;
    }

    @SuppressWarnings("unchecked")
    public T peek() {
        if (size == 0) throw new NoSuchElementException("heap rỗng");
        return (T) heap[0];
    }

    public boolean isEmpty() { return size == 0; }
    public int size() { return size; }

    @SuppressWarnings("unchecked")
    private boolean less(int i, int j) { return cmp.compare((T) heap[i], (T) heap[j]) < 0; }

    private void swap(int i, int j) { Object t = heap[i]; heap[i] = heap[j]; heap[j] = t; }

    /** Đẩy phần tử ở vị trí i lên trên khi nó nhỏ hơn cha. */
    private void siftUp(int i) {
        while (i > 0) {
            int parent = (i - 1) / 2;
            if (!less(i, parent)) break;
            swap(i, parent);
            i = parent;
        }
    }

    /** Đẩy phần tử ở vị trí i xuống dưới khi nó lớn hơn con nhỏ nhất. */
    private void siftDown(int i) {
        while (true) {
            int l = 2 * i + 1, r = l + 1, smallest = i;
            if (l < size && less(l, smallest)) smallest = l;
            if (r < size && less(r, smallest)) smallest = r;
            if (smallest == i) return;
            swap(i, smallest);
            i = smallest;
        }
    }
}
