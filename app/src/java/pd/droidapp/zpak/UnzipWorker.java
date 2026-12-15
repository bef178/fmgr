package pd.droidapp.zpak;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

import pd.droidapp.fmgr.repository.ProcessingWorker;
import pd.droidapp.zpak.zip.ZipArchive;
import pd.droidapp.zpak.zip.ZipEntry;
import pd.util.FileOps;
import pd.util.PathOps;

public class UnzipWorker extends ProcessingWorker {

    private OnUpdatedListener onUpdated;
    private volatile String targetDirectory;

    private int completed;
    private int failed;
    private int skipped;
    private List<EntryUpdate> updates = new LinkedList<>();
    private final Object lock = new Object();

    public void whenUpdated(OnUpdatedListener onUpdated) {
        this.onUpdated = onUpdated;
    }

    public String getTargetDirectory() {
        return targetDirectory;
    }

    public boolean start(ZipArchive archive, List<ZipEntry> entries, Map<Integer, String> passwords) {
        return start(() -> unzip(archive, entries, passwords));
    }

    private void unzip(ZipArchive archive, List<ZipEntry> entries, Map<Integer, String> passwords) {
        String directory = null;
        List<Integer> pendingDirectories = new LinkedList<>();

        for (int i = 0; i < entries.size(); i++) {
            if (isCancelled()) {
                break;
            }
            ZipEntry entry = entries.get(i);
            EntryResult result;
            try {
                if (entry.isDirectory()) {
                    String relativePath = normalizeEntryPath(entry.getPath());
                    if (relativePath == null) {
                        result = EntryResult.FAILED;
                    } else if (directory == null) {
                        pendingDirectories.add(i);
                        continue;
                    } else {
                        result = createDirectoryEntry(relativePath, directory);
                    }
                } else if (entry.isEncrypted() && !passwords.containsKey(i)) {
                    // null value = skipped; missing key for an encrypted entry is a failure
                    result = EntryResult.FAILED;
                } else if (entry.isEncrypted() && passwords.get(i) == null) {
                    result = EntryResult.SKIPPED;
                } else {
                    String relativePath = normalizeEntryPath(entry.getPath());
                    if (relativePath == null || relativePath.isEmpty()) {
                        result = EntryResult.FAILED;
                    } else {
                        if (directory == null) {
                            directory = createTargetDirectory(archive.path);
                            if (directory == null) {
                                accumulate(i, EntryResult.FAILED);
                                continue;
                            }
                        }
                        result = unzipFile(archive, entry, passwords.get(i), directory, relativePath);
                        if (result == EntryResult.COMPLETED && targetDirectory == null) {
                            targetDirectory = directory;
                            for (int pendingIndex : pendingDirectories) {
                                String pendingPath = normalizeEntryPath(entries.get(pendingIndex).getPath());
                                accumulate(pendingIndex, createDirectoryEntry(pendingPath, directory));
                            }
                            pendingDirectories.clear();
                        } else if (result != EntryResult.COMPLETED && targetDirectory == null
                                && cleanupTargetDirectory(directory)) {
                            directory = null;
                        }
                    }
                }
            } catch (RuntimeException ignored) {
                result = EntryResult.FAILED;
            }
            accumulate(i, result);
            if (result == EntryResult.ABORTED) {
                break;
            }
        }

        if (targetDirectory == null) {
            if (directory != null) {
                cleanupTargetDirectory(directory);
            }
            for (int pendingIndex : pendingDirectories) {
                accumulate(pendingIndex, EntryResult.SKIPPED);
            }
        }
    }

    private String createTargetDirectory(String archivePath) {
        String parent = PathOps.singleton.dirname(archivePath);
        String fileName = PathOps.singleton.basename(archivePath);
        String extension = PathOps.singleton.extname(archivePath);
        String name = extension.isEmpty() ? fileName : PathOps.singleton.basename(fileName, extension);
        if (name.isEmpty()) {
            name = fileName;
        }

        int counter = 0;
        String candidate = PathOps.singleton.join(parent, name);
        while (FileOps.singleton.stat(candidate).exists(false)) {
            counter++;
            candidate = PathOps.singleton.join(parent, name + " (" + counter + ")");
        }
        return FileOps.singleton.createDirectory(candidate, false, cancelRequested, null) ? candidate : null;
    }

    private EntryResult unzipFile(ZipArchive archive, ZipEntry entry, String password, String directory,
            String relativePath) {
        String dstPath = PathOps.singleton.join(directory, relativePath);
        if (!createDirectories(PathOps.singleton.dirname(dstPath))) {
            return EntryResult.FAILED;
        }
        return copyEntry(archive, entry, password, availablePath(dstPath));
    }

    private EntryResult createDirectoryEntry(String relativePath, String directory) {
        if (relativePath.isEmpty() || createDirectories(PathOps.singleton.join(directory, relativePath))) {
            return EntryResult.COMPLETED;
        }
        return EntryResult.FAILED;
    }

    private boolean cleanupTargetDirectory(String directory) {
        return FileOps.singleton.removeDirectory(directory, true, false, null, null);
    }

    /**
     * Drops absolute roots, empty segments and `.` segments; `null` if the path contains `..`
     */
    private static String normalizeEntryPath(String entryPath) {
        StringBuilder normalized = new StringBuilder();
        for (String segment : entryPath.split("/")) {
            if (segment.isEmpty() || segment.equals(".")) {
                continue;
            }
            if (segment.equals("..")) {
                return null;
            }
            if (normalized.length() > 0) {
                normalized.append('/');
            }
            normalized.append(segment);
        }
        return normalized.toString();
    }

    private boolean createDirectories(String path) {
        if (FileOps.singleton.stat(path).isDirectory(true)) {
            return true;
        }
        return FileOps.singleton.createDirectory(path, true, cancelRequested, null);
    }

    private String availablePath(String path) {
        if (!FileOps.singleton.stat(path).exists(false)) {
            return path;
        }

        String extension = PathOps.singleton.extname(path);
        String name = PathOps.singleton.basename(path, extension);
        String directory = PathOps.singleton.dirname(path);
        int counter = 1;
        String candidate;
        do {
            candidate = PathOps.singleton.join(directory, name + " (" + counter + ")" + extension);
            counter++;
        } while (FileOps.singleton.stat(candidate).exists(false));
        return candidate;
    }

    private EntryResult copyEntry(ZipArchive archive, ZipEntry entry, String password, String dstPath) {
        if (entry.isEncrypted() && password == null) {
            return EntryResult.FAILED;
        }
        boolean succeeded = false;
        boolean cancelled = false;
        long[] written = {0};
        try (FileOutputStream output = new FileOutputStream(dstPath)) {
            OutputStream checked = new OutputStream() {
                @Override
                public void write(int b) throws IOException {
                    if (isCancelled()) {
                        throw new IOException("E: cancelled");
                    }
                    output.write(b);
                    written[0]++;
                }

                @Override
                public void write(byte[] b, int off, int len) throws IOException {
                    if (isCancelled()) {
                        throw new IOException("E: cancelled");
                    }
                    output.write(b, off, len);
                    written[0] += len;
                }
            };
            boolean decoded = false;
            try (InputStream input = archive.openEntry(entry, password)) {
                copyStream(input, checked);
                decoded = true;
            }
            long expected = entry.getUncompressedSize();
            succeeded = decoded && (expected < 0 || written[0] == expected);
        } catch (IOException | RuntimeException ignored) {
            cancelled = isCancelled();
            succeeded = false;
        }
        if (!succeeded) {
            FileOps.singleton.removeFile(dstPath, null);
        }
        if (cancelled) {
            return EntryResult.ABORTED;
        }
        return succeeded ? EntryResult.COMPLETED : EntryResult.FAILED;
    }

    private void copyStream(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        int nRead;
        while ((nRead = input.read(buffer)) >= 0) {
            output.write(buffer, 0, nRead);
        }
    }

    private void accumulate(int index, EntryResult result) {
        synchronized (lock) {
            updates.add(new EntryUpdate(index, result));
            switch (result) {
                case COMPLETED:
                    completed++;
                    break;
                case FAILED:
                    failed++;
                    break;
                case SKIPPED:
                    skipped++;
                    break;
                default:
                    break;
            }
        }
    }

    @Override
    protected void reportUpdated() {
        List<EntryUpdate> nowUpdates;
        int nowCompleted;
        int nowFailed;
        int nowSkipped;
        synchronized (lock) {
            nowUpdates = updates;
            updates = new LinkedList<>();
            nowCompleted = completed;
            nowFailed = failed;
            nowSkipped = skipped;
        }
        if (onUpdated != null) {
            try {
                onUpdated.accept(nowUpdates, nowCompleted, nowFailed, nowSkipped);
            } catch (Throwable ignored) {
            }
        }
    }

    public interface OnUpdatedListener {
        void accept(List<EntryUpdate> updates, int completed, int failed, int skipped);
    }

    public static final class EntryUpdate {

        public final int index;
        public final EntryResult result;

        EntryUpdate(int index, EntryResult result) {
            this.index = index;
            this.result = result;
        }
    }

    public enum EntryResult {
        COMPLETED,
        FAILED,
        SKIPPED,
        ABORTED,
    }
}
