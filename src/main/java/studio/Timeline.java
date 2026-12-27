package studio;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Multitrack clip list with split, trim, move, duplicate, delete, undo and redo. */
public final class Timeline {
    public record Clip(int id, int track, String source, long start, long in, long length) {
        public long end() { return start + length; }
    }

    private List<Clip> clips = List.of();
    private final ArrayDeque<List<Clip>> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private int nextId = 1;

    public List<Clip> clips() { return clips; }

    public Clip get(int id) {
        return clips.stream().filter(c -> c.id() == id).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("No clip " + id));
    }

    public int add(int track, String source, long start, long in, long length) {
        Clip c = new Clip(nextId, track, source, start, in, length);
        commit(null, c);
        return nextId++;
    }

    public void move(int id, int track, long start) {
        Clip c = get(id);
        commit(c, new Clip(id, track, c.source(), start, c.in(), c.length()));
    }

    public void trim(int id, long fromStart, long fromEnd) {
        if (fromStart < 0 || fromEnd < 0) throw new IllegalArgumentException("Trim must be positive");
        Clip c = get(id);
        commit(c, new Clip(id, c.track(), c.source(), c.start() + fromStart,
            c.in() + fromStart, c.length() - fromStart - fromEnd));
    }

    public int split(int id, long at) {
        Clip c = get(id);
        long left = at - c.start();
        if (left <= 0 || left >= c.length()) throw new IllegalArgumentException("Split outside clip");
        Clip a = new Clip(id, c.track(), c.source(), c.start(), c.in(), left);
        Clip b = new Clip(nextId, c.track(), c.source(), at, c.in() + left, c.length() - left);
        commit(c, a, b);
        return nextId++;
    }

    public int duplicate(int id) {
        Clip c = get(id);
        return add(c.track(), c.source(), c.end(), c.in(), c.length());
    }

    public void delete(int id) { commit(get(id)); }

    public void clearHistory() { undo.clear(); redo.clear(); }

    public boolean undo() { return swap(undo, redo); }
    public boolean redo() { return swap(redo, undo); }

    private boolean swap(ArrayDeque<List<Clip>> from, ArrayDeque<List<Clip>> to) {
        if (from.isEmpty()) return false;
        to.push(clips);
        clips = from.pop();
        return true;
    }

    /** Validates the whole edit before changing anything, so a failed edit leaves no trace. */
    private void commit(Clip old, Clip... added) {
        List<Clip> next = new ArrayList<>(clips);
        if (old != null) next.remove(old);
        for (Clip c : added) {
            if (c.start() < 0 || c.in() < 0 || c.length() <= 0 || c.track() < 0)
                throw new IllegalArgumentException("Invalid clip");
            for (Clip o : next)
                if (o.track() == c.track() && c.start() < o.end() && o.start() < c.end())
                    throw new IllegalArgumentException("Clips overlap");
            next.add(c);
        }
        undo.push(clips);
        redo.clear();
        clips = List.copyOf(next);
    }
}
