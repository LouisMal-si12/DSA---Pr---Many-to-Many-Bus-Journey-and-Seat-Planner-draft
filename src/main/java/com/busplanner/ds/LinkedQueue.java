package com.busplanner.ds;

import java.util.NoSuchElementException;

/**
 * Hàng đợi FIFO (queue) cài bằng danh sách liên kết đơn (singly linked list).
 * enqueue/dequeue đều O(1) vì giữ cả con trỏ head (đầu) và tail (cuối).
 * Dùng cho: BFS, lan truyền ràng buộc của WFC, baseline FIFO.
 */
public class LinkedQueue<T> {
    private static final class Node<T> {
        final T value;
        Node<T> next;
        Node(T value) { this.value = value; }
    }

    private Node<T> head;   // phần tử sẽ ra trước
    private Node<T> tail;   // phần tử vừa vào
    private int size;

    public void enqueue(T value) {
        Node<T> node = new Node<>(value);
        if (tail == null) {          // hàng đợi đang rỗng
            head = tail = node;
        } else {
            tail.next = node;        // nối vào cuối
            tail = node;
        }
        size++;
    }

    public T dequeue() {
        if (head == null) throw new NoSuchElementException("queue rỗng");
        T value = head.value;
        head = head.next;
        if (head == null) tail = null; // vừa lấy phần tử cuối cùng
        size--;
        return value;
    }

    public T peek() {
        if (head == null) throw new NoSuchElementException("queue rỗng");
        return head.value;
    }

    public boolean isEmpty() { return size == 0; }
    public int size() { return size; }
}
