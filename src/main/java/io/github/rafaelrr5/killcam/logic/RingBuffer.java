package io.github.rafaelrr5.killcam.logic;

import java.util.ArrayList;
import java.util.List;

/** Fixed-size buffer that keeps the newest {@code capacity} items. */
public final class RingBuffer<T> {
	private final Object[] items;
	private int start;
	private int size;

	public RingBuffer(int capacity) {
		if (capacity < 1) throw new IllegalArgumentException("capacity must be >= 1");
		items = new Object[capacity];
	}

	public void add(T item) {
		if (size < items.length) {
			items[(start + size) % items.length] = item;
			size++;
		} else {
			items[start] = item;
			start = (start + 1) % items.length;
		}
	}

	public int size() {
		return size;
	}

	public void clear() {
		java.util.Arrays.fill(items, null);
		start = 0;
		size = 0;
	}

	/** Oldest first. */
	@SuppressWarnings("unchecked")
	public List<T> snapshot() {
		List<T> out = new ArrayList<>(size);
		for (int i = 0; i < size; i++) out.add((T) items[(start + i) % items.length]);
		return out;
	}
}
