package local.shadowrelease.client.systemui;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class ActionSelection<T> {
    private T selected;

    public T get() { return selected; }

    public boolean select(T value) {
        if (Objects.equals(selected, value)) return false;
        selected = value;
        return true;
    }

    public boolean activate(Predicate<T> allowed, Consumer<T> action) {
        T value = selected;
        if (value == null || !allowed.test(value)) return false;
        action.accept(value);
        return true;
    }
}
