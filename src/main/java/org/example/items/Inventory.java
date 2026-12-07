package org.example.items;

import java.util.Arrays;
import java.util.Comparator;

public final class Inventory {
    public record Stack(String id, int quantity) {
        public Stack {
            if (id == null || id.isBlank() || quantity < 1 || quantity > 999) throw new IllegalArgumentException("Invalid stack");
        }
    }

    private final Stack[] slots;
    private long revision;

    public Inventory(int capacity) {
        if (capacity < 1 || capacity > 48) throw new IllegalArgumentException("Invalid capacity");
        slots = new Stack[capacity];
    }

    public int capacity() { return slots.length; }
    public Stack get(int index) { return slots[index]; }
    public long revision() { return revision; }

    public int occupied() {
        int count = 0;
        for (Stack stack : slots) if (stack != null) count++;
        return count;
    }

    public int count(String id) {
        int count = 0;
        for (Stack stack : slots) if (stack != null && stack.id().equals(id)) count += stack.quantity();
        return count;
    }

    public int insert(ItemDefinition item, int quantity) {
        if (item == null || quantity <= 0) return 0;
        int remaining = quantity;
        for (int i = 0; i < slots.length && remaining > 0; i++) {
            Stack stack = slots[i];
            if (stack == null || !stack.id().equals(item.id())) continue;
            int added = Math.min(remaining, item.maxStack() - stack.quantity());
            if (added > 0) slots[i] = new Stack(item.id(), stack.quantity() + added);
            remaining -= added;
        }
        for (int i = 0; i < slots.length && remaining > 0; i++) {
            if (slots[i] != null) continue;
            int added = Math.min(remaining, item.maxStack());
            slots[i] = new Stack(item.id(), added);
            remaining -= added;
        }
        if (remaining < quantity) revision++;
        return quantity - remaining;
    }

    public boolean remove(int index, int quantity) {
        Stack stack = slots[index];
        if (stack == null || quantity < 1 || quantity > stack.quantity()) return false;
        put(index, quantity == stack.quantity() ? null : new Stack(stack.id(), stack.quantity() - quantity));
        return true;
    }

    public boolean remove(String id, int quantity) {
        if (quantity < 1 || count(id) < quantity) return false;
        for (int i = 0; i < slots.length && quantity > 0; i++) {
            Stack stack = slots[i];
            if (stack == null || !stack.id().equals(id)) continue;
            int removed = Math.min(quantity, stack.quantity());
            remove(i, removed);
            quantity -= removed;
        }
        return true;
    }

    public boolean transfer(int from, int to, int amount, ItemRegistry registry) {
        Stack source = slots[from];
        Stack target = slots[to];
        if (from == to || source == null || amount < 1 || amount > source.quantity()) return false;
        if (target == null || target.id().equals(source.id())) {
            int existing = target == null ? 0 : target.quantity();
            if (amount + existing > registry.get(source.id()).maxStack()) return false;
            remove(from, amount);
            put(to, new Stack(source.id(), existing + amount));
        } else {
            if (amount != source.quantity()) return false;
            put(from, target);
            put(to, source);
        }
        return true;
    }

    public boolean split(int index, ItemRegistry registry) {
        Stack stack = slots[index];
        if (stack == null || stack.quantity() < 2) return false;
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == null) return transfer(index, i, stack.quantity() / 2, registry);
        }
        return false;
    }

    public void sort(ItemRegistry registry) {
        Comparator<Stack> comparator = Comparator.comparing((Stack stack) -> registry.get(stack.id()).category())
                .thenComparing(stack -> registry.get(stack.id()).name());
        Arrays.sort(slots, Comparator.nullsLast(comparator));
        revision++;
    }

    void put(int index, Stack stack) {
        slots[index] = stack;
        revision++;
    }

    public Inventory copy() {
        Inventory copy = new Inventory(slots.length);
        System.arraycopy(slots, 0, copy.slots, 0, slots.length);
        copy.revision = revision;
        return copy;
    }
}
