package pd.droidapp.zpak;

import android.view.LayoutInflater;
import android.view.View;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.SimpleItemAnimator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import pd.droidapp.fmgr.R;
import pd.droidapp.fmgr.popup.PopupOnDismissedListener;
import pd.droidapp.fmgr.popup.ProcessingPopup;
import pd.droidapp.fmgr.repository.ProcessingWorker.StopReason;
import pd.droidapp.fmgr.repository.WorkerPool;
import pd.droidapp.fmgr.util.FileProperties;
import pd.droidapp.fmgr.view.ButtonState;
import pd.droidapp.fmgr.view.FileItemAdapter;
import pd.droidapp.fmgr.view.FileItemBar;
import pd.droidapp.fmgr.view.PopupBottomBar;
import pd.droidapp.fmgr.view.PopupTitleBar;
import pd.droidapp.fmgr.view.StatusBar;
import pd.droidapp.zpak.zip.ZipArchive;
import pd.droidapp.zpak.zip.ZipEntry;
import pd.droidapp.zpak.zip.ZipParser;

import static pd.droidapp.fmgr.util.FileIconUtil.getDrawableId;
import static pd.droidapp.fmgr.util.Util.getSizeString;
import static pd.droidapp.fmgr.util.Util.getZipEncryptionString;
import static pd.droidapp.fmgr.view.FileItemBar.ProcessingStatus;

public class UnzipPopup extends ProcessingPopup {

    private final String path;

    // views
    private final StatusBar statusBar;
    private final RecyclerView itemsView;
    private final FileItemAdapter itemAdapter;

    private PopupOnDismissedListener onPopupDismissed;

    private ZipArchive archive;
    private boolean unsupportedEncryption;
    private final Map<Integer, ProcessingStatus> badgeStates = new HashMap<>();
    private final Map<Integer, String> entryPasswords = new LinkedHashMap<>();

    private UnzipWorker worker;
    private int scanIndex;
    private int completed;
    private int failed;
    private int skipped;
    private boolean processing;
    private boolean abandoned;

    public UnzipPopup(View containerView, String path) {
        super(containerView);
        this.path = path;

        statusBar = new StatusBar(contentView.findViewById(R.id.status_bar), R.drawable.ia_unzip_24);
        itemsView = contentView.findViewById(R.id.popup_items_list);
        itemAdapter = new FileItemAdapter();

        bottomBar.whenButtonClicked(id -> {
            if (id == R.id.action_unzip) {
                if (!abandoned && archive != null && worker == null && !processing && !unsupportedEncryption) {
                    startScan();
                }
            } else if (id == R.id.action_abort) {
                if (!abandoned) {
                    abandoned = true;
                    processing = false;
                    if (worker != null) {
                        worker.cancel();
                    }
                    if (archive != null) {
                        int numEntries = archive.getEntries().size();
                        for (int i = 0; i < numEntries; i++) {
                            if (badgeStates.get(i) == ProcessingStatus.RUNNING) {
                                setBadge(i, ProcessingStatus.ABORTED);
                            }
                        }
                    }
                    statusBar.render(new StatusBar.State(StatusBar.IconStatus.STOPPED, progressSummary()));
                    renderBottomBar();
                }
            } else if (id == R.id.action_close) {
                selfDialog.dismiss();
            }
        });

        initItemsView();
    }

    @Override
    protected void inflateContentView() {
        super.inflateContentView();
        LayoutInflater.from(context).inflate(R.layout.unzip_popup_content, contentView, true);
    }

    private void initItemsView() {
        itemsView.setLayoutManager(new LinearLayoutManager(context));
        itemsView.setAdapter(itemAdapter);
        RecyclerView.ItemAnimator itemAnimator = itemsView.getItemAnimator();
        if (itemAnimator instanceof SimpleItemAnimator) {
            ((SimpleItemAnimator) itemAnimator).setSupportsChangeAnimations(false);
        }
    }

    public void whenPopupDismissed(PopupOnDismissedListener onPopupDismissed) {
        this.onPopupDismissed = onPopupDismissed;
    }

    @Override
    protected void onDismissing(Runnable continueDismiss) {
        boolean waitForWorker = worker != null && worker.isWorking();
        abandoned = true;
        processing = false;
        if (worker != null) {
            worker.cancel();
        }
        if (!waitForWorker || !worker.whenStopped(reason -> continueDismiss.run())) {
            continueDismiss.run();
        }
    }

    @Override
    protected void onDismissed() {
        if (onPopupDismissed == null) {
            return;
        }
        String targetDirectory = worker != null ? worker.getTargetDirectory() : null;
        if (targetDirectory == null) {
            onPopupDismissed.accept(Collections.emptyList(), Collections.emptyList());
        } else {
            onPopupDismissed.accept(Collections.singletonList(new FileProperties(targetDirectory, true)),
                    Collections.emptyList());
        }
    }

    @Override
    protected void onShow() {
        titleBar.render(new PopupTitleBar.State(context.getString(R.string.unzip)));
        statusBar.render(new StatusBar.State(StatusBar.IconStatus.RUNNING, ""));
        startParse();
    }

    private void renderRows() {
        List<ZipEntry> entries = archive.getEntries();
        List<FileItemBar.State> states = new ArrayList<>(entries.size());
        for (int i = 0; i < entries.size(); i++) {
            states.add(buildState(i));
        }
        itemAdapter.render(states, true);
    }

    private FileItemBar.State buildState(int index) {
        ZipEntry entry = archive.getEntries().get(index);
        String name = entry.getPath();
        String summary;
        if (entry.isDirectory()) {
            summary = context.getString(R.string.mime_directory);
        } else if (entry.isEncrypted()) {
            summary = context.getString(R.string.zip_file_summary,
                    getSizeString(entry.getUncompressedSize()),
                    getZipEncryptionString(context, Collections.singleton(entry.getEncryptionType())));
        } else {
            summary = getSizeString(entry.getUncompressedSize());
        }
        return new FileItemBar.State(
                name,
                name,
                summary,
                getDrawableId(context, name, entry.isDirectory(), null),
                false,
                badgeStates.getOrDefault(index, ProcessingStatus.NONE));
    }

    private void renderBottomBar() {
        boolean isProcessing = !abandoned
                && (processing || (worker != null && worker.isWorking()));
        boolean ready = !abandoned && !isProcessing && worker == null && archive != null;
        boolean canStart = ready && !unsupportedEncryption;
        bottomBar.render(new PopupBottomBar.State(
                new ButtonState(R.id.action_unzip, R.drawable.ia_unzip_24, ready, canStart),
                new ButtonState(R.id.action_abort, R.drawable.ic_blockmark_24, isProcessing,
                        isProcessing && (worker == null || !worker.isCancelled())),
                new ButtonState(R.id.action_close, R.drawable.ic_checkmark_24,
                        !isProcessing && !canStart, true)));
    }

    private void startParse() {
        processing = true;
        renderBottomBar();

        WorkerPool.post(() -> {
            ZipArchive loaded = new ZipParser(path).parse();
            containerView.post(() -> {
                if (abandoned) {
                    return;
                }
                processing = false;
                if (loaded == null) {
                    statusBar.render(new StatusBar.State(StatusBar.IconStatus.STOPPED,
                            context.getString(R.string.error_failed_to_load_archive)));
                    renderBottomBar();
                    return;
                }
                archive = loaded;
                renderRows();
                unsupportedEncryption = hasUnsupportedEncryption();
                if (unsupportedEncryption) {
                    statusBar.render(new StatusBar.State(StatusBar.IconStatus.STOPPED,
                            context.getString(R.string.unzip_unsupported_encryption_type)));
                } else {
                    statusBar.render(new StatusBar.State(StatusBar.IconStatus.IDLE,
                            context.getString(R.string.x_items, archive.getEntries().size())));
                }
                renderBottomBar();
            });
        });
    }

    private boolean hasUnsupportedEncryption() {
        for (ZipEntry entry : archive.getEntries()) {
            if (!entry.isDirectory() && entry.isEncrypted()
                    && !archive.canOpenEntry(entry)) {
                return true;
            }
        }
        return false;
    }

    private void startScan() {
        processing = true;
        renderBottomBar();
        scanIndex = 0;
        scanNext();
    }

    private void scanNext() {
        if (abandoned) {
            return;
        }
        List<ZipEntry> entries = archive.getEntries();
        while (scanIndex < entries.size()) {
            ZipEntry entry = entries.get(scanIndex);
            if (!entry.isEncrypted() || entry.isDirectory()) {
                scanIndex++;
                continue;
            }
            if (!archive.canOpenEntry(entry)) {
                setBadge(scanIndex, ProcessingStatus.FAILED);
                scanIndex++;
                continue;
            }
            break;
        }
        if (scanIndex >= entries.size()) {
            startUnzip();
            return;
        }

        int index = scanIndex;
        setBadge(index, ProcessingStatus.RUNNING);
        renderScanStatus(index);
        Set<String> knownPasswords = new LinkedHashSet<>();
        for (String password : entryPasswords.values()) {
            if (password != null) {
                knownPasswords.add(password);
            }
        }
        List<String> passwords = new ArrayList<>(knownPasswords);
        WorkerPool.post(() -> {
            ZipEntry entry = entries.get(index);
            String matched = null;
            for (String password : passwords) {
                if (archive.verifyEntry(entry, password)) {
                    matched = password;
                    break;
                }
            }
            String matchedPassword = matched;
            containerView.post(() -> {
                if (abandoned) {
                    return;
                }
                if (matchedPassword != null) {
                    entryPasswords.put(index, matchedPassword);
                    setBadge(index, ProcessingStatus.NONE);
                    scanIndex = index + 1;
                    scanNext();
                } else {
                    showPasswordPopup(index, null);
                }
            });
        });
    }

    private void renderScanStatus(int index) {
        statusBar.render(new StatusBar.State(StatusBar.IconStatus.RUNNING,
                context.getString(R.string.unzip_verifying, index + 1, archive.getEntries().size())));
    }

    private void showPasswordPopup(int index, String hint) {
        if (abandoned) {
            return;
        }
        UnzipPasswordPopup popup = new UnzipPasswordPopup(containerView, hint, buildState(index));
        popup.whenFinished((password, popupSkipped) -> {
            if (abandoned) {
                return;
            }
            if (popupSkipped) {
                // null marks a skipped entry
                entryPasswords.put(index, null);
                setBadge(index, ProcessingStatus.SKIPPED);
                scanIndex = index + 1;
                scanNext();
                return;
            }

            setBadge(index, ProcessingStatus.RUNNING);
            renderScanStatus(index);
            WorkerPool.post(() -> {
                boolean matched = archive.verifyEntry(archive.getEntries().get(index), password);
                containerView.post(() -> {
                    if (abandoned) {
                        return;
                    }
                    if (matched) {
                        entryPasswords.put(index, password);
                        setBadge(index, ProcessingStatus.NONE);
                        scanIndex = index + 1;
                        scanNext();
                    } else {
                        showPasswordPopup(index, context.getString(R.string.password_incorrect));
                    }
                });
            });
        });
        popup.show();
    }

    private void startUnzip() {
        processing = true;
        worker = new UnzipWorker();
        worker.whenStarted(() -> containerView.post(() -> {
            if (abandoned) {
                return;
            }
            statusBar.render(new StatusBar.State(StatusBar.IconStatus.RUNNING, progressSummary()));
        }));
        worker.whenUpdated((updates, nowCompleted, nowFailed, nowSkipped) -> containerView.post(() -> {
            if (abandoned) {
                return;
            }
            completed = nowCompleted;
            failed = nowFailed;
            skipped = nowSkipped;
            for (UnzipWorker.EntryUpdate update : updates) {
                setBadge(update.index, toProcessingStatus(update.result));
            }
            statusBar.render(new StatusBar.State(StatusBar.IconStatus.RUNNING, progressSummary()));
        }));
        worker.whenStopped(reason -> containerView.post(() -> {
            if (abandoned) {
                return;
            }
            processing = false;
            statusBar.render(new StatusBar.State(
                    reason == StopReason.COMPLETED
                            ? StatusBar.IconStatus.COMPLETED : StatusBar.IconStatus.STOPPED,
                    progressSummary()));
            renderBottomBar();
        }));
        worker.start(archive, archive.getEntries(), entryPasswords);
        renderBottomBar();
    }

    private ProcessingStatus toProcessingStatus(UnzipWorker.EntryResult result) {
        switch (result) {
            case COMPLETED:
                return ProcessingStatus.COMPLETED;
            case FAILED:
                return ProcessingStatus.FAILED;
            case SKIPPED:
                return ProcessingStatus.SKIPPED;
            case ABORTED:
            default:
                return ProcessingStatus.ABORTED;
        }
    }

    private String progressSummary() {
        int total = archive != null ? archive.getEntries().size() : 0;
        return context.getString(R.string.unzip_progress_summary,
                completed + failed + skipped, total, completed, skipped, failed);
    }

    private void setBadge(int index, ProcessingStatus status) {
        badgeStates.put(index, status);
        itemAdapter.update(index, buildState(index));
    }
}
