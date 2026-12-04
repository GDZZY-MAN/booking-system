package cn.shopbooking.study;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class TimeWindows {
    private TimeWindows() {}
    public record Window(OffsetDateTime startsAt, OffsetDateTime endsAt) {}
    public static List<Window> subtract(List<Window> source, List<Window> busy) {
        var result = new ArrayList<>(source);
        for (var cut : busy) {
            var next = new ArrayList<Window>();
            for (var item : result) {
                if (!cut.startsAt().isBefore(item.endsAt()) || !cut.endsAt().isAfter(item.startsAt())) {
                    next.add(item);
                    continue;
                }
                if (cut.startsAt().isAfter(item.startsAt())) {
                    next.add(new Window(item.startsAt(), cut.startsAt()));
                }
                if (cut.endsAt().isBefore(item.endsAt())) {
                    next.add(new Window(cut.endsAt(), item.endsAt()));
                }
            }
            result = next;
            if (result.isEmpty()) break;
        }
        result.sort(Comparator.comparing(Window::startsAt));
        return result;
    }
    public static List<Window> intersect(List<Window> first, List<Window> second) {
        var result = new ArrayList<Window>();
        for (var a : first) {
            for (var b : second) {
                var start = a.startsAt().isAfter(b.startsAt()) ? a.startsAt() : b.startsAt();
                var end = a.endsAt().isBefore(b.endsAt()) ? a.endsAt() : b.endsAt();
                if (start.isBefore(end)) result.add(new Window(start, end));
            }
        }
        return result;
    }
    public static boolean contains(List<Window> windows, OffsetDateTime start, OffsetDateTime end) {
        return windows.stream().anyMatch(w -> !start.isBefore(w.startsAt()) && !end.isAfter(w.endsAt()));
    }
}
