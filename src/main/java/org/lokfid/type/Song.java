package org.lokfid.type;

import com.google.common.collect.ArrayListMultimap;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;

public class Song {
    public final String filename;
    public final String name;
    public final String author;
    public final String format;

    public final ArrayListMultimap<Integer, Note> notes;
    public final Set<Note> requirements = new HashSet<>();
    public final int length;

    public Song(String filename, String name, String author, String format, ArrayListMultimap<Integer, Note> notes) {
        this.filename = filename;
        this.name = name;
        this.author = author;
        this.format = format;
        this.notes = notes;

        requirements.addAll(notes.values());
        length = notes.keySet().stream().max(Comparator.naturalOrder()).orElse(0);
    }
}
