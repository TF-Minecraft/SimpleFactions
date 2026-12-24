package net.tfminecraft.simplefactions.database;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Save files that are there but could not be read are held: nothing deletes them, and a new save
 * under the same name moves them aside first. The next start reads a held file again.
 */
public final class SaveFiles {
    private static final Set<Path> HELD = ConcurrentHashMap.newKeySet();

    private SaveFiles() {}

    /** The files in a folder. One that is there but cannot be listed is an error, never an empty folder. */
    public static File[] list(File folder) {
        if (Files.notExists(folder.toPath()) || folder.isFile()) return new File[0];
        File[] files = folder.listFiles();
        if (files == null) throw new IllegalStateException("Cannot read save folder: " + folder.getAbsolutePath());
        return files;
    }

    /** What the file holds, or null after holding a file that gives nothing usable. */
    public static <T> T read(File file, Callable<T> read) {
        try {
            T value = read.call();
            if (value != null) {
                HELD.remove(key(file));
                return value;
            }
            hold(file, "it is empty or incomplete", null);
        } catch (Exception error) {
            hold(file, "it cannot be read", error);
        }
        return null;
    }

    public static void hold(File file, String reason, Exception cause) {
        if (HELD.add(key(file))) {
            Logger.getLogger(Database.class.getName()).log(Level.SEVERE, "Cannot restore "
                    + file + ": " + reason + "; keeping its file for recovery. Repair it while the server is stopped", cause);
        }
    }

    public static boolean isHeld(File file) {
        return HELD.contains(key(file));
    }

    /** Frees a held file's name for a new save. The old content stays beside it. */
    public static void moveAside(File file) throws IOException {
        Path path = key(file);
        if (!HELD.contains(path)) return;
        if (!Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
            Path aside = path.resolveSibling(path.getFileName() + ".unreadable-" + System.currentTimeMillis());
            Files.move(path, aside);
            Logger.getLogger(Database.class.getName()).severe(
                    "A new save needs the name " + file + "; the file that could not be restored is now " + aside.getFileName());
        }
        HELD.remove(path);
    }

    /** Saves changed content only. A failed write keeps the previous file. */
    public static void write(File file, Object data) throws IOException {
        moveAside(file);
        Path path = file.toPath();
        byte[] next = JsonUtil.GSON.toJson(data).getBytes(StandardCharsets.UTF_8);
        try {
            if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && Arrays.equals(Files.readAllBytes(path), next)) return;
        } catch (IOException ignored) {
            // The file was restored at start, so what is in memory replaces it.
        }
        JsonUtil.writeJsonAtomic(file, data);
    }

    private static Path key(File file) {
        return file.toPath().toAbsolutePath().normalize();
    }
}
