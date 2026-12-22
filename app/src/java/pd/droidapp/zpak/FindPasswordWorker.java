package pd.droidapp.zpak;

import android.os.SystemClock;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import pd.droidapp.fmgr.repository.ProcessingWorker;
import pd.droidapp.zpak.zip.ZipArchive;
import pd.droidapp.zpak.zip.ZipEntry;

public class FindPasswordWorker extends ProcessingWorker {

    public enum Outcome {
        COMPLETED,
        NOT_FOUND,
        UNSUPPORTED,
        CANCELLED,
        ERROR,
    }

    public enum EntryStatus {
        RUNNING,
        COMPLETED,
        FAILED,
        ABORTED,
    }

    public interface OnProgressListener {
        void accept(int entryIndex, int sourceIndex, BigInteger position,
                BigInteger completedTotal);
    }

    public interface OnEntryListener {
        void accept(int entryIndex, EntryStatus status, String password);
    }

    private static final BigInteger ZERO = BigInteger.ZERO;
    private static final BigInteger ONE = BigInteger.ONE;
    private static final int MAX_THREADS = 4;
    private static final long PROGRESS_SAVE_INTERVAL_MS = 1000;
    private static final long CHECK_INTERVAL_MS = 200;

    private final ZipArchive archive;
    private final DecryptionStore decryptionStore;
    private final List<PasswordSource> passwordSources;
    private final Map<Integer, String> knownPasswords;
    private final List<String> foundPasswords = new ArrayList<>();
    private final Map<Integer, String> entryPasswords = new LinkedHashMap<>();

    private final Object notifyLock = new Object();
    private OnProgressListener onProgress;
    private OnEntryListener onEntry;
    private Run currentRun;
    private long lastProgressSavedAt;
    private volatile Outcome outcome;

    public FindPasswordWorker(ZipArchive archive, DecryptionStore decryptionStore,
            List<PasswordSource> passwordSources, Map<Integer, String> knownPasswords) {
        this.archive = archive;
        this.decryptionStore = decryptionStore;
        this.passwordSources = passwordSources;
        this.knownPasswords = knownPasswords;
    }

    public void whenUpdated(OnProgressListener onProgress) {
        this.onProgress = onProgress;
    }

    public void whenEntryUpdated(OnEntryListener onEntry) {
        this.onEntry = onEntry;
    }

    public boolean start() {
        return start(this::search);
    }

    public Outcome getOutcome() {
        return outcome;
    }

    private void search() {
        try {
            outcome = run();
        } catch (Throwable ignored) {
            synchronized (notifyLock) {
                currentRun = null;
            }
            outcome = isCancelled() ? Outcome.CANCELLED : Outcome.ERROR;
        }
    }

    private Outcome run() {
        String sha = archive.getSha256sum();
        if (isCancelled()) {
            return Outcome.CANCELLED;
        }
        if (sha == null) {
            return Outcome.ERROR;
        }
        List<ZipEntry> entries = archive.getEntries();
        for (int index = 0; index < entries.size(); index++) {
            ZipEntry entry = entries.get(index);
            if (!isTarget(entry)) {
                continue;
            }
            if (isCancelled()) {
                return Outcome.CANCELLED;
            }
            publishEntry(index, EntryStatus.RUNNING, null);
            String knownPassword = knownPasswords.get(index);
            if (knownPassword != null) {
                entryPasswords.put(index, knownPassword);
                publishEntry(index, EntryStatus.COMPLETED, knownPassword);
                continue;
            }
            try {
                Outcome stop = processEntry(index, entry, sha);
                if (stop != null) {
                    return stop;
                }
            } catch (Throwable ignored) {
                if (isCancelled()) {
                    publishEntry(index, EntryStatus.ABORTED, null);
                    return Outcome.CANCELLED;
                }
                publishEntry(index, EntryStatus.FAILED, null);
                return Outcome.ERROR;
            }
        }
        consolidatePasswords(sha);
        return Outcome.COMPLETED;
    }

    private void consolidatePasswords(String sha) {
        if (entryPasswords.isEmpty()) {
            return;
        }
        String password = null;
        for (String value : entryPasswords.values()) {
            if (password == null) {
                password = value;
            } else if (!password.equals(value)) {
                return;
            }
        }
        decryptionStore.removePasswords(sha, archive.getSize());
        decryptionStore.putPassword(password, archive.getBaseName(), archive.getSize(), sha, -1);
    }

    private Outcome processEntry(int index, ZipEntry entry, String sha) {
        if (!archive.canOpenEntry(entry)) {
            if (isCancelled()) {
                publishEntry(index, EntryStatus.ABORTED, null);
                return Outcome.CANCELLED;
            }
            publishEntry(index, EntryStatus.FAILED, null);
            return Outcome.UNSUPPORTED;
        }
        if (tryFoundPasswords(index, entry, sha)) {
            return null;
        }
        if (isCancelled()) {
            publishEntry(index, EntryStatus.ABORTED, null);
            return Outcome.CANCELLED;
        }
        return searchSources(index, entry, sha);
    }

    private boolean tryFoundPasswords(int index, ZipEntry entry, String sha) {
        for (String password : foundPasswords) {
            if (isCancelled()) {
                return false;
            }
            if (archive.verifyEntryPassword(entry, password)) {
                if (isCancelled()) {
                    return false;
                }
                decryptionStore.putPassword(password, archive.getBaseName(), archive.getSize(),
                        sha, index);
                decryptionStore.removeProgress(sha, archive.getSize(), index);
                entryPasswords.put(index, password);
                publishEntry(index, EntryStatus.COMPLETED, password);
                return true;
            }
        }
        return false;
    }

    private Outcome searchSources(int index, ZipEntry entry, String sha) {
        BigInteger completed = ZERO;
        for (int sub = 0; sub < passwordSources.size(); sub++) {
            if (isCancelled()) {
                publishEntry(index, EntryStatus.ABORTED, null);
                return Outcome.CANCELLED;
            }
            PasswordSource source = passwordSources.get(sub);
            CharsetSource charsetSource = source instanceof CharsetSource
                    ? (CharsetSource) source : null;
            BigInteger start = ZERO;
            if (charsetSource != null) {
                start = decryptionStore.getProgressIndex(sha, archive.getSize(), index,
                        charsetSource.charset(), charsetSource.length());
                if (start == null || start.signum() < 0) {
                    start = ZERO;
                }
            }
            if (start.compareTo(source.total()) >= 0) {
                completed = completed.add(source.total());
                continue;
            }
            Run run = beginRun(index, sub, completed, start);
            reportUpdated();
            Predicate<String> skip = charsetSource == null
                    ? password -> false
                    : buildSkip(index, charsetSource.length(), sha);
            lastProgressSavedAt = SystemClock.elapsedRealtime();
            VerifyResult result = verify(entry, source, start, skip, run, charsetSource);
            if (isCancelled()) {
                publishEntry(index, EntryStatus.ABORTED, null);
                return Outcome.CANCELLED;
            }
            if (result.password != null) {
                decryptionStore.putPassword(result.password, archive.getBaseName(),
                        archive.getSize(), sha, index);
                decryptionStore.removeProgress(sha, archive.getSize(), index);
                if (!foundPasswords.contains(result.password)) {
                    foundPasswords.add(result.password);
                }
                entryPasswords.put(index, result.password);
                publishEntry(index, EntryStatus.COMPLETED, result.password);
                return null;
            }
            if (result.failed) {
                if (charsetSource != null) {
                    saveProgress(index, charsetSource, sha, result.nextPosition);
                }
                publishEntry(index, EntryStatus.ABORTED, null);
                return Outcome.CANCELLED;
            }
            if (charsetSource != null) {
                saveProgress(index, charsetSource, sha, result.nextPosition);
            }
            completed = completed.add(source.total());
        }
        publishEntry(index, EntryStatus.FAILED, null);
        return Outcome.NOT_FOUND;
    }

    private VerifyResult verify(ZipEntry entry, PasswordSource source, BigInteger start,
            Predicate<String> skip, Run run, CharsetSource charsetSource) {
        AtomicReference<String> match = new AtomicReference<>();
        AtomicBoolean stop = new AtomicBoolean(false);
        AtomicBoolean failed = new AtomicBoolean(false);
        BigInteger total = source.total();
        int threadCount = Math.max(1, Math.min(MAX_THREADS,
                Runtime.getRuntime().availableProcessors()));
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch done = new CountDownLatch(threadCount);
        try {
            for (int i = 0; i < threadCount; i++) {
                executor.submit(() -> {
                    try {
                        while (!isCancelled() && !stop.get()) {
                            BigInteger index = claim(run.cursor, total);
                            if (index == null) {
                                return;
                            }
                            String password = source.get(index);
                            if (!skip.test(password)
                                    && archive.verifyEntryPassword(entry, password)) {
                                if (match.compareAndSet(null, password)) {
                                    stop.set(true);
                                }
                                return;
                            }
                        }
                    } catch (Throwable ignored) {
                        failed.set(true);
                        stop.set(true);
                    } finally {
                        done.countDown();
                    }
                });
            }
            while (true) {
                try {
                    if (done.await(CHECK_INTERVAL_MS, TimeUnit.MILLISECONDS)) {
                        break;
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
                if (!isCancelled() && charsetSource != null) {
                    long now = SystemClock.elapsedRealtime();
                    if (now - lastProgressSavedAt >= PROGRESS_SAVE_INTERVAL_MS) {
                        lastProgressSavedAt = now;
                        saveProgress(run.entryIndex, charsetSource, archive.getSha256sum(),
                                run.cursor.get());
                    }
                }
            }
        } finally {
            executor.shutdownNow();
        }
        return new VerifyResult(match.get(), run.cursor.get(), failed.get());
    }

    private static BigInteger claim(AtomicReference<BigInteger> cursor, BigInteger end) {
        while (true) {
            BigInteger current = cursor.get();
            if (current.compareTo(end) >= 0) {
                return null;
            }
            BigInteger next = current.add(ONE);
            if (cursor.compareAndSet(current, next)) {
                return current;
            }
        }
    }

    private Run beginRun(int entryIndex, int sourceIndex, BigInteger completedTotal,
            BigInteger start) {
        synchronized (notifyLock) {
            currentRun = new Run(entryIndex, sourceIndex, completedTotal,
                    new AtomicReference<>(start));
            return currentRun;
        }
    }

    private void publishEntry(int index, EntryStatus status, String password) {
        OnEntryListener listener = onEntry;
        synchronized (notifyLock) {
            currentRun = null;
            if (listener != null) {
                try {
                    listener.accept(index, status, password);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    @Override
    protected void reportUpdated() {
        OnProgressListener listener = onProgress;
        if (listener == null) {
            return;
        }
        synchronized (notifyLock) {
            if (currentRun == null) {
                return;
            }
            try {
                listener.accept(currentRun.entryIndex, currentRun.sourceIndex,
                        currentRun.cursor.get(), currentRun.completedTotal);
            } catch (Throwable ignored) {
            }
        }
    }

    private Predicate<String> buildSkip(int entryIndex, int length, String sha) {
        List<CharsetSpec> exhausted = new ArrayList<>();
        for (DecryptionStore.Progress row : decryptionStore.getProgress(sha,
                archive.getSize(), entryIndex)) {
            if (row.passwordLength != length) {
                continue;
            }
            CharsetSpec coverage = CharsetSpec.parse(row.charset);
            if (coverage.size() == 0) {
                continue;
            }
            BigInteger space = BigInteger.valueOf(coverage.size()).pow(row.passwordLength);
            if (row.passwordIndex.compareTo(space) >= 0) {
                exhausted.add(coverage);
            }
        }
        return password -> {
            for (CharsetSpec coverage : exhausted) {
                boolean covered = true;
                for (int i = 0; i < password.length(); ) {
                    int codePoint = password.codePointAt(i);
                    if (!coverage.contains(codePoint)) {
                        covered = false;
                        break;
                    }
                    i += Character.charCount(codePoint);
                }
                if (covered) {
                    return true;
                }
            }
            return false;
        };
    }

    private void saveProgress(int entryIndex, CharsetSource charsetSource, String sha,
            BigInteger position) {
        decryptionStore.putProgress(archive.getBaseName(), archive.getSize(), sha, entryIndex,
                charsetSource.charset(), charsetSource.length(), position);
    }

    private boolean isTarget(ZipEntry entry) {
        return !entry.isDirectory() && entry.isEncrypted();
    }

    private static final class Run {

        final int entryIndex;
        final int sourceIndex;
        final BigInteger completedTotal;
        final AtomicReference<BigInteger> cursor;

        Run(int entryIndex, int sourceIndex, BigInteger completedTotal,
                AtomicReference<BigInteger> cursor) {
            this.entryIndex = entryIndex;
            this.sourceIndex = sourceIndex;
            this.completedTotal = completedTotal;
            this.cursor = cursor;
        }
    }

    private static final class VerifyResult {

        final String password;
        final BigInteger nextPosition;
        final boolean failed;

        VerifyResult(String password, BigInteger nextPosition, boolean failed) {
            this.password = password;
            this.nextPosition = nextPosition;
            this.failed = failed;
        }
    }
}
