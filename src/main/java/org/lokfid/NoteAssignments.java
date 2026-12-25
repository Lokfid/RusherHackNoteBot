package org.lokfid;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.lokfid.type.Note;

final class NoteAssignments {
    private NoteAssignments() {
    }

    // Consume the available blocks in instrument order, reserving exact matches first.
    static <T> Map<Note, T> assign(Collection<Note> requirements, Map<Integer, Deque<T>> available) {
        Map<Note, T> assigned = new LinkedHashMap<>();
        List<Note> missing = new ArrayList<>();
        for (Note note : requirements) {
            Deque<T> blocks = available.get(note.instrument);
            if (blocks == null || blocks.isEmpty()) {
                missing.add(note);
            } else {
                assigned.put(note, blocks.removeFirst());
            }
        }

        Deque<T> spare = new ArrayDeque<>();
        for (Deque<T> blocks : available.values()) {
            while (!blocks.isEmpty()) {
                spare.addLast(blocks.removeFirst());
            }
        }
        Set<Integer> covered = new HashSet<>();
        assigned.keySet().forEach(note -> covered.add(note.pitch));
        for (Note note : missing) {
            if (spare.isEmpty()) {
                break;
            }
            if (covered.add(note.pitch)) {
                assigned.put(note, spare.removeFirst());
            }
        }
        if (assigned.isEmpty()) {
            return assigned;
        }

        // Only compare against actual tuning targets, never another approximation.
        List<Note> targets = List.copyOf(assigned.keySet());
        for (Note note : missing) {
            if (assigned.containsKey(note)) {
                continue;
            }
            Note closest = Collections.min(targets,
                    Comparator.comparingInt((Note target) -> Math.abs(target.pitch - note.pitch))
                            .thenComparingInt(target -> target.instrument == note.instrument ? 0 : 1));
            assigned.put(note, assigned.get(closest));
        }
        return assigned;
    }
}
