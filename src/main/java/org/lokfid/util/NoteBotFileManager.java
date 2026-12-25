package org.lokfid.util;

import static org.rusherhack.client.api.Globals.mc;

import java.nio.file.Path;

public final class NoteBotFileManager {
    public static final Path SONG_DIRECTORY = mc.gameDirectory.toPath().resolve("rusherhack/notebot/songs");

    private NoteBotFileManager() {
    }

    public static void init() {
        SONG_DIRECTORY.toFile().mkdirs();
    }
}
