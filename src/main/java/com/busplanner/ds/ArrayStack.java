package com.busplanner.ds;

import java.util.Arrays;
import java.util.NoSuchElementException;

/**
 * Ngăn xếp LIFO (stack) cài bằng mảng động (dynamic array), tự nhân đôi khi đầy.
 * push/pop O(1) trung bình (amortized).
 * Dùng cho: rollback đặt chỗ, branch-and-bound, đảo chiều hành trình khi truy vết.
 */
public class ArrayStack<T> {
    private Object[] data = new Object[8];
    private int size;

    public void push(T value) {
        if (size == data.length) data = Arrays.copyOf(data, size * 2);
        data[size++] = value;
    }

    @SuppressWarnings("unchecked")
    public T pop() {
        if (size == 0) throw new NoSuchElementException("stack rỗng");
        T value = (T) data[--size];
        data[size] = null; // tránh giữ tham chiếu thừa (memory leak)
        return value;
    }

    @SuppressWarnings("unchecked")
    public T peek() {
        if (size == 0) throw new NoSuchElementException("stack rỗng");
        return (T) data[size - 1];
    }

    public boolean isEmpty() { return size == 0; }
    public int size() { return size; }
}
