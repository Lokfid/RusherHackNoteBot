package org.lokfid;

import java.io.File;
import java.nio.file.Path;
import java.util.*;
import java.util.Map.Entry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.lokfid.type.Note;
import org.lokfid.type.Song;
import org.lokfid.util.NoteBotFileManager;
import org.lokfid.util.NoteBotUtils;
import org.rusherhack.client.api.events.client.EventUpdate;
import org.rusherhack.client.api.feature.command.ModuleCommand;
import org.rusherhack.client.api.feature.module.ModuleCategory;
import org.rusherhack.client.api.feature.module.ToggleableModule;
import org.rusherhack.client.api.utils.ChatUtils;
import org.rusherhack.core.command.annotations.CommandExecutor;
import org.rusherhack.core.command.argument.parser.impl.FileArg;
import org.rusherhack.core.event.stage.Stage;
import org.rusherhack.core.event.subscribe.Subscribe;

/**
 * NoteBot RusherHack module
 *
 * @author Lokfid
 */
@SuppressWarnings({"unused", "SpellCheckingInspection"})
public class NoteBotModule extends ToggleableModule {
    private static boolean playing = false;

    private enum LoopMode { OFF, SONG, QUEUE }
    private static LoopMode loopMode = LoopMode.OFF;
    private static String currentFile;
    private static Map<Note, BlockPos> noteBlocks = Map.of();

    private static Song song;
    private static final List<String> queue = new ArrayList<>();

    private static final Map<BlockPos, Integer> blockPitches = new HashMap<>();
    private static int timer = -10;
    private static int tuneDelay = 0;
    private static BlockPos tuningBlock;
    private static int tuneAttempts;

    public NoteBotModule() {
        super("NoteBot", "NoteBot Module (just turn it on)", ModuleCategory.CLIENT);
        this.setHidden(true);
    }

    @Subscribe(stage = Stage.ON)
    public void onUpdate(EventUpdate event) {
        if (!playing) {
            return;
        }
        if (mc.player == null || mc.level == null || mc.gameMode == null || !mc.gameMode.getPlayerMode().isSurvival()) {
            ChatUtils.print(Component.literal("NoteBot stopped. Playback requires Survival mode.")
                            .withStyle(ChatFormatting.RED));
            stop();
            return;
        }
        if (song == null && !loadSong()) {
            return;
        }

        if (!tuneBlocks()) {
            return;
        }

        // Loop
        if (timer - 10 > song.length) {
            if (loopMode == LoopMode.QUEUE) {
                queue.add(currentFile);
            }
            if (loopMode == LoopMode.SONG) {
                timer = -10;
                ChatUtils.print(Component.literal("Looping").withStyle(ChatFormatting.GOLD));
            } else if (!queue.isEmpty()) {
                song = null;
                return;
            } else {
                ChatUtils.print(Component.literal("The queue is empty, stopping...").withStyle(ChatFormatting.GOLD));
                stop();
                return;
            }
        }

        if (timer == -10) {
            ChatUtils.print(Component.literal("Now Playing: ")
                            .withStyle(ChatFormatting.GOLD)
                            .append(Component.literal(song.filename).withStyle(ChatFormatting.GREEN)));
        }

        timer++;

        Collection<Note> notes = song.notes.get(timer);
        if (notes.isEmpty()) {
            return;
        }
        Set<BlockPos> played = new HashSet<>();
        for (Note note : notes) {
            BlockPos pos = noteBlocks.get(note);
            if (played.add(pos)) {
                playBlock(pos);
            }
        }
    }

    @Override
    public void onEnable() {
        NoteBotFileManager.init();
    }

    @Override
    public void onDisable() {
        stop();
    }

    private static boolean tuneBlocks() {
        for (Entry<BlockPos, Integer> entry : blockPitches.entrySet()) {
            BlockPos pos = entry.getKey();
            int note = getNote(pos);
            if (note == -1 || !mc.player.isWithinBlockInteractionRange(pos, 0)) {
                ChatUtils.print(Component.literal("Note block unavailable or out of reach at " + pos.toShortString())
                                .withStyle(ChatFormatting.RED));
                stop();
                return false;
            }

            if (note == entry.getValue()) {
                continue;
            }
            if (tuneDelay < 5) {
                tuneDelay++;
                return false;
            }

            if (!pos.equals(tuningBlock)) {
                tuningBlock = pos;
                tuneAttempts = 0;
            }
            if (++tuneAttempts > 10) {
                ChatUtils.print(Component
                                .literal("Could not tune the block at " + tuningBlock.toShortString()
                                        + ". Check block interaction permissions.")
                                .withStyle(ChatFormatting.RED));
                stop();
                return false;
            }
            int tuneCount = Math.floorMod(entry.getValue() - note, 25);
            for (int i = 0; i < tuneCount; i++) {
                if (mc.gameMode != null) {
                    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.upFromBottomCenterOf(pos, 1), Direction.UP, pos, true));
                }
            }

            tuneDelay = 0;

            return false;
        }
        return true;
    }

    public static int getNote(BlockPos pos) {
        if (!isNoteBlock(pos)) {
            return -1;
        }

        if (mc.level != null) {
            return mc.level.getBlockState(pos).getValue(NoteBlock.NOTE);
        }
        return 0;
    }

    public static void playBlock(BlockPos pos) {
        if (mc.gameMode == null || mc.player == null || !isNoteBlock(pos)) {
            return;
        }
        if (mc.gameMode.startDestroyBlock(pos, Direction.UP)) {
            // Chat skips vanilla's attack release. End each tap so the same block can play again.
            mc.gameMode.stopDestroyBlock();
            mc.player.swing(InteractionHand.MAIN_HAND);
        }
    }

    public static NoteBlockInstrument getInstrument(BlockPos pos) {
        return mc.level.getBlockState(pos).getValue(NoteBlock.INSTRUMENT);
    }

    public static boolean isNoteBlock(BlockPos pos) {
        if (mc.level != null) {
            return mc.level.getBlockState(pos).getBlock() instanceof NoteBlock
                    && mc.level.getBlockState(pos.above()).isAir();
        }
        return false;
    }

    public static void stop() {
        playing = false;
        song = null;
        currentFile = null;
        noteBlocks = Map.of();
        blockPitches.clear();
        timer = -10;
        tuningBlock = null;
        tuneDelay = 0;
    }

    private static boolean loadSong() {
        stop();
        if (queue.isEmpty()) {
            ChatUtils.print(
                    Component.literal("Queue empty. Use *notebot queue add <filename>.").withStyle(ChatFormatting.RED));
            return false;
        }
        if (mc.player == null || mc.level == null || mc.gameMode == null || !mc.gameMode.getPlayerMode().isSurvival()) {
            ChatUtils.print(Component.literal("Start NoteBot in Survival mode.").withStyle(ChatFormatting.RED));
            return false;
        }

        String filename = queue.getFirst();
        Song next = NoteBotUtils.parse(NoteBotFileManager.SONG_DIRECTORY.resolve(filename));
        if (next == null || next.notes.isEmpty()) {
            ChatUtils.print(Component.literal("No playable notes in " + filename).withStyle(ChatFormatting.RED));
            return false;
        }

        BlockPos eye = BlockPos.containing(mc.player.getEyePosition());
        Map<Integer, Deque<BlockPos>> available = new TreeMap<>();
        for (BlockPos pos : BlockPos.withinManhattan(eye, 5, 5, 5)) {
            if (isNoteBlock(pos) && mc.player.isWithinBlockInteractionRange(pos, 0)) {
                int instrument = getInstrument(pos).ordinal();
                available.computeIfAbsent(instrument, key -> new ArrayDeque<>()).add(pos.immutable());
            }
        }

        boolean needsSubstitutes = reportMissingBlocks(next, available);
        noteBlocks = NoteAssignments.assign(next.requirements, available);
        if (noteBlocks.isEmpty()) {
            ChatUtils.print(Component.literal("No playable note blocks in reach. Leave air above them.")
                            .withStyle(ChatFormatting.RED));
            return false;
        }

        noteBlocks.forEach((note, pos) -> blockPitches.putIfAbsent(pos, note.pitch));
        if (needsSubstitutes) {
            ChatUtils.print(Component.literal("NoteBot will substitute nearby note blocks for the missing ones.")
                            .withStyle(ChatFormatting.GOLD));
        }

        currentFile = queue.removeFirst();
        song = next;
        playing = true;
        ChatUtils.print(Component.literal("Tuning " + blockPitches.size() + " note blocks for " + filename)
                        .withStyle(ChatFormatting.GOLD));
        return true;
    }

    private static boolean reportMissingBlocks(Song next, Map<Integer, Deque<BlockPos>> available) {
        NoteBlockInstrument[] instruments = NoteBlockInstrument.values();
        Map<NoteBlockInstrument, Integer> required = new EnumMap<>(NoteBlockInstrument.class);
        for (Note note : next.requirements) {
            required.merge(instruments[note.instrument], 1, Integer::sum);
        }

        boolean missing = false;
        for (Entry<NoteBlockInstrument, Integer> entry : required.entrySet()) {
            NoteBlockInstrument instrument = entry.getKey();
            Deque<BlockPos> blocks = available.get(instrument.ordinal());
            int count = entry.getValue() - (blocks == null ? 0 : blocks.size());
            if (count > 0) {
                missing = true;
                String unit = count == 1 ? "note block" : "note blocks";
                String message = "Missing " + count + " " + instrument.name() + " " + unit;
                ChatUtils.print(Component.literal(message).withStyle(ChatFormatting.GOLD));
            }
        }
        return missing;
    }

    public static final class SongArg extends FileArg {
        public SongArg() {
            super(NoteBotFileManager.SONG_DIRECTORY.toFile(), SongArg::isSong);
        }

        private static boolean isSong(File file) {
            String name = file.getName();
            return file.isFile() && (name.endsWith(".nbs") || name.endsWith(".mid") || name.endsWith(".midi"));
        }
    }

    @Override
    public ModuleCommand createCommand() {
        return new ModuleCommand(this) {
            @CommandExecutor(subCommand = "queue list")
            private static Component listQueue() {
                MutableComponent list = Component.literal("Queue:").withStyle(ChatFormatting.GOLD);
                for (int i = 0; i < queue.size(); i++) {
                    list.append("\n - ")
                            .append(Component.literal(i + ": ").withStyle(ChatFormatting.YELLOW))
                            .append(Component.literal(queue.get(i)).withStyle(ChatFormatting.GREEN));
                }
                return list;
            }

            @CommandExecutor(subCommand = "queue add")
            @CommandExecutor.Argument("song file")
            private static Component addToQueue(@CommandExecutor.Parser(SongArg.class) File songFile) {
                Path path = songFile.toPath().normalize();
                if (path.isAbsolute() || path.startsWith("..")
                        || !SongArg.isSong(NoteBotFileManager.SONG_DIRECTORY.resolve(path).toFile())) {
                    return Component.literal("Song not found. Choose a .nbs, .mid or .midi file.")
                            .withStyle(ChatFormatting.GOLD);
                }

                String name = path.toString();
                queue.add(name);
                return Component.literal("Added ")
                        .withStyle(ChatFormatting.GOLD)
                        .append(Component.literal(name).withStyle(ChatFormatting.GREEN))
                        .append(" to the queue");
            }

            @CommandExecutor(subCommand = "queue del")
            @CommandExecutor.Argument("index")
            private static Component removeFromQueue(int index) {
                if (index < 0 || index >= queue.size()) {
                    return Component.literal("Index out of bounds.").withStyle(ChatFormatting.RED);
                }
                String name = queue.remove(index);
                return Component.literal("Removed ")
                        .withStyle(ChatFormatting.GOLD)
                        .append(Component.literal(name).withStyle(ChatFormatting.GREEN))
                        .append(" at ")
                        .append(Component.literal(String.valueOf(index)).withStyle(ChatFormatting.YELLOW))
                        .append(" from the queue.");
            }

            @CommandExecutor(subCommand = "queue clear")
            private static Component clearQueue() {
                int count = queue.size();
                queue.clear();
                return Component.literal("Cleared ")
                        .withStyle(ChatFormatting.GOLD)
                        .append(Component.literal(String.valueOf(count)).withStyle(ChatFormatting.GREEN))
                        .append(" songs from the queue.");
            }

            @CommandExecutor(subCommand = "start")
            private void startPlayback() {
                if (!NoteBotModule.this.isHidden()) {
                    NoteBotModule.this.setHidden(true);
                }
                if (!NoteBotModule.this.isToggled()) {
                    NoteBotModule.this.toggle();
                }
                if (playing) {
                    ChatUtils.print(Component.literal("NoteBot is already running.").withStyle(ChatFormatting.GOLD));
                    return;
                }
                loadSong();
            }

            @CommandExecutor(subCommand = "stop")
            private Component stopPlayback() {
                stop();
                if (NoteBotModule.this.isToggled()) {
                    NoteBotModule.this.toggle();
                }
                return Component.literal("NoteBot stopped").withStyle(ChatFormatting.GOLD);
            }

            @CommandExecutor(subCommand = "loop song")
            private static Component toggleSongLoop() {
                return toggleLoop(LoopMode.SONG);
            }

            @CommandExecutor(subCommand = "loop queue")
            private static Component toggleQueueLoop() {
                return toggleLoop(LoopMode.QUEUE);
            }
        };
    }

    private static Component toggleLoop(LoopMode requested) {
        LoopMode previous = loopMode;
        loopMode = previous == requested ? LoopMode.OFF : requested;
        MutableComponent message = Component.empty().withStyle(ChatFormatting.GOLD);
        if (previous != LoopMode.OFF) {
            message.append(previous == LoopMode.SONG ? "Song loop " : "Queue loop ")
                    .append(Component.literal("disabled").withStyle(ChatFormatting.RED));
        }
        if (loopMode != LoopMode.OFF) {
            if (previous != LoopMode.OFF) {
                message.append(". ");
            }
            message.append(loopMode == LoopMode.SONG ? "Song loop " : "Queue loop ")
                    .append(Component.literal("enabled").withStyle(ChatFormatting.GREEN));
        }
        return message;
    }
}
