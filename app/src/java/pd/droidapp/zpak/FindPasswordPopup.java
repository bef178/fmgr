package pd.droidapp.zpak;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.SimpleItemAnimator;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import pd.droidapp.fmgr.R;
import pd.droidapp.fmgr.popup.ProcessingPopup;
import pd.droidapp.fmgr.repository.WorkerPool;
import pd.droidapp.fmgr.view.ButtonState;
import pd.droidapp.fmgr.view.FileItemAdapter;
import pd.droidapp.fmgr.view.FileItemBar;
import pd.droidapp.fmgr.view.PopupBottomBar;
import pd.droidapp.fmgr.view.PopupTitleBar;
import pd.droidapp.fmgr.view.StatusBar;
import pd.droidapp.zpak.util.IntRangeParser;
import pd.droidapp.zpak.zip.ZipArchive;
import pd.droidapp.zpak.zip.ZipEntry;

import static pd.droidapp.fmgr.util.FileIconUtil.getDrawableId;
import static pd.droidapp.fmgr.util.Util.scrollToEndAndBack;
import static pd.droidapp.fmgr.util.Util.scrollToIndex;
import static pd.droidapp.fmgr.view.FileItemBar.ProcessingStatus;

public class FindPasswordPopup extends ProcessingPopup {

    private static final int MAX_PASSWORD_LENGTH = 16;
    private static final String DEFAULT_PASSWORD_LENGTH = "1-4";
    private static final String DEFAULT_CUSTOM_CHARSET = "-._";
    private static final BigInteger ZERO = BigInteger.ZERO;

    private final ZipArchive zipArchive;
    private final DecryptionStore decryptionStore;
    private final IntRangeParser passwordLengthParser = new IntRangeParser();
    private DictionarySource dictionarySource;
    private final Map<Integer, RowState> rowStates = new HashMap<>();

    // views
    private final StatusBar statusBar;
    private final View archiveView;
    private final HorizontalScrollView archiveFileScrollView;
    private final TextView archiveFileTextView;
    private final View optionsView;
    private final TextView optionsSummaryView;
    private final View smartGuessView;
    private final CheckBox dictionaryCheckBox;
    private final View bruteForceView;
    private final CheckBox uppersCheckBox;
    private final CheckBox lowersCheckBox;
    private final CheckBox digitsCheckBox;
    private final CheckBox punctuationsCheckBox;
    private final CheckBox customCheckBox;
    private final EditText customEditView;
    private final EditText lengthEditView;
    private final RecyclerView itemsView;
    private final FileItemAdapter itemAdapter;

    private FindPasswordWorker worker;
    private List<PasswordSource> passwordSources;
    private boolean hasStoredPasswords;
    private boolean followProgress = true;
    private boolean touching;

    public FindPasswordPopup(View containerView, ZipArchive zipArchive) {
        super(containerView);

        this.zipArchive = zipArchive;

        decryptionStore = new DecryptionStore(context);

        statusBar = new StatusBar(contentView.findViewById(R.id.status_bar),
                R.drawable.ia_find_password_24);
        archiveView = contentView.findViewById(R.id.find_password_archive_frame);
        archiveFileScrollView = contentView.findViewById(R.id.archive_file_scroll);
        archiveFileTextView = contentView.findViewById(R.id.archive_file);
        optionsView = contentView.findViewById(R.id.find_password_options_frame);
        optionsSummaryView = contentView.findViewById(R.id.find_password_options_summary);
        smartGuessView = contentView.findViewById(R.id.find_password_smart_guess);
        dictionaryCheckBox = contentView.findViewById(R.id.find_password_dictionary);
        bruteForceView = contentView.findViewById(R.id.find_password_brute_force);
        uppersCheckBox = contentView.findViewById(R.id.find_password_brute_uppercase);
        lowersCheckBox = contentView.findViewById(R.id.find_password_brute_lowercase);
        digitsCheckBox = contentView.findViewById(R.id.find_password_brute_digits);
        punctuationsCheckBox = contentView.findViewById(R.id.find_password_brute_punctuations);
        customCheckBox = contentView.findViewById(R.id.find_password_brute_custom_checkbox);
        customEditView = contentView.findViewById(R.id.find_password_brute_custom_edit);
        lengthEditView = contentView.findViewById(R.id.find_password_brute_length_edit);
        itemsView = contentView.findViewById(R.id.popup_items_list);
        itemAdapter = new FileItemAdapter();

        bottomBar.whenButtonClicked(id -> {
            if (id == R.id.action_find_password) {
                start();
            } else if (id == R.id.action_abort) {
                abort();
            } else if (id == R.id.action_delete) {
                clearPasswords();
            } else if (id == R.id.action_close) {
                selfDialog.dismiss();
            }
        });
        initOptions();
        initItemsView();
    }

    @Override
    protected void inflateContentView() {
        super.inflateContentView();
        LayoutInflater.from(context).inflate(R.layout.find_password_popup_content, contentView, true);
    }

    private void initOptions() {
        dictionaryCheckBox.setChecked(true);
        customCheckBox.setChecked(true);
        customEditView.setText(DEFAULT_CUSTOM_CHARSET);
        lowersCheckBox.setChecked(true);
        uppersCheckBox.setChecked(true);
        digitsCheckBox.setChecked(true);
        punctuationsCheckBox.setChecked(false);
        lengthEditView.setText(DEFAULT_PASSWORD_LENGTH);
        View.OnClickListener paramsChanged = v -> updateIdleStatus();
        dictionaryCheckBox.setOnClickListener(paramsChanged);
        customCheckBox.setOnClickListener(paramsChanged);
        lowersCheckBox.setOnClickListener(paramsChanged);
        uppersCheckBox.setOnClickListener(paramsChanged);
        digitsCheckBox.setOnClickListener(paramsChanged);
        punctuationsCheckBox.setOnClickListener(paramsChanged);
        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updateIdleStatus();
            }
        };
        lengthEditView.addTextChangedListener(watcher);
        customEditView.addTextChangedListener(watcher);
    }

    private void initItemsView() {
        itemsView.setLayoutManager(new LinearLayoutManager(context));
        itemsView.setAdapter(itemAdapter);
        RecyclerView.ItemAnimator itemAnimator = itemsView.getItemAnimator();
        if (itemAnimator instanceof SimpleItemAnimator) {
            ((SimpleItemAnimator) itemAnimator).setSupportsChangeAnimations(false);
        }
        itemsView.addOnItemTouchListener(new RecyclerView.OnItemTouchListener() {
            @Override
            public boolean onInterceptTouchEvent(@NonNull RecyclerView recyclerView, @NonNull MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        touching = true;
                        followProgress = false;
                        itemsView.stopScroll();
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        touching = false;
                        break;
                    default:
                        break;
                }
                return false;
            }

            @Override
            public void onTouchEvent(@NonNull RecyclerView recyclerView, @NonNull MotionEvent event) {
            }

            @Override
            public void onRequestDisallowInterceptTouchEvent(boolean disallowIntercept) {
            }
        });
    }

    @Override
    protected void onDismissing(Runnable continueDismiss) {
        if (worker != null) {
            worker.cancel();
            boolean waitForWorker = worker.isWorking() && worker.whenStopped(reason -> continueDismiss.run());
            worker = null;
            if (waitForWorker) {
                return;
            }
        }
        continueDismiss.run();
    }

    @Override
    protected void onDismissed() {
    }

    @Override
    protected void onShow() {
        showLoading();
        WorkerPool.post(() -> {
            DictionarySource wordlist = loadWordlist();
            Map<Integer, String> cached;
            try {
                String sha256 = zipArchive.getSha256sum();
                cached = decryptionStore.getPasswords(sha256, zipArchive.getSize());
            } catch (Throwable ignored) {
                cached = new HashMap<>();
            }

            Map<Integer, String> passwords = new HashMap<>();
            String wildcard = cached.getOrDefault(-1, null);
            List<ZipEntry> entries = zipArchive.getEntries();
            for (int i = 0; i < entries.size(); i++) {
                ZipEntry entry = entries.get(i);
                if (!entry.isDirectory() && entry.isEncrypted()) {
                    if (zipArchive.canOpenEntry(entry)) {
                        String password = cached.getOrDefault(i, wildcard);
                        if (password != null) {
                            passwords.put(i, password);
                        }
                    }
                }
            }

            containerView.post(() -> {
                if (!selfDialog.isShowing()) {
                    return;
                }
                dictionarySource = wordlist;
                hasStoredPasswords = !passwords.isEmpty();
                for (Map.Entry<Integer, String> entry : passwords.entrySet()) {
                    rowStates.put(entry.getKey(), new RowState(ProcessingStatus.COMPLETED, entry.getValue()));
                }
                showContent();
                archiveFileTextView.setText(zipArchive.getBaseName());
                scrollToEndAndBack(archiveFileScrollView);
                updateIdleStatus();
                renderBottomBar();
            });
        });
    }

    private void showLoading() {
        titleBar.render(new PopupTitleBar.State(context.getString(R.string.find_password)).copyWithButtonEnabled(false));
        statusBar.render(new StatusBar.State(StatusBar.IconStatus.RUNNING, context.getString(R.string.loading)));
        archiveView.setVisibility(View.GONE);
        optionsView.setVisibility(View.GONE);
        itemsView.setVisibility(View.GONE);
    }

    private void showContent() {
        titleBar.render(new PopupTitleBar.State(context.getString(R.string.find_password)));
        archiveView.setVisibility(View.VISIBLE);
        optionsView.setVisibility(View.VISIBLE);
        itemsView.setVisibility(View.VISIBLE);
    }

    private DictionarySource loadWordlist() {
        List<String> passwords = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                context.getResources().openRawResource(R.raw.wordlist),
                StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                passwords.add(line);
            }
        } catch (IOException ignored) {
        }
        return new DictionarySource(passwords);
    }

    private boolean isTarget(ZipEntry entry) {
        return !entry.isDirectory() && entry.isEncrypted();
    }

    private boolean hasTarget() {
        for (ZipEntry entry : zipArchive.getEntries()) {
            if (isTarget(entry)) {
                return true;
            }
        }
        return false;
    }

    private void clearPasswords() {
        if (worker != null || !hasStoredPasswords) {
            return;
        }
        String sha256 = zipArchive.getSha256sum();
        if (sha256 == null) {
            return;
        }
        decryptionStore.removePasswords(sha256, zipArchive.getSize());
        hasStoredPasswords = false;
        rowStates.clear();
        expandOptions();
        updateIdleStatus();
        renderBottomBar();
    }

    private EnumSet<PresetCharset> selectedPresets() {
        EnumSet<PresetCharset> presets = EnumSet.noneOf(PresetCharset.class);
        if (lowersCheckBox.isChecked()) {
            presets.add(PresetCharset.LOWERS);
        }
        if (uppersCheckBox.isChecked()) {
            presets.add(PresetCharset.UPPERS);
        }
        if (digitsCheckBox.isChecked()) {
            presets.add(PresetCharset.DIGITS);
        }
        if (punctuationsCheckBox.isChecked()) {
            presets.add(PresetCharset.PUNCTS);
        }
        return presets;
    }

    private boolean updatePasswordSources() {
        CharsetSpec charsetSpec = CharsetSpec.parse(selectedPresets(),
                customCheckBox.isChecked() ? customEditView.getText().toString() : "");
        int[] lengths = getPasswordLengths();
        boolean useDictionary = dictionaryCheckBox.isChecked();
        boolean bruteValid = charsetSpec.size() > 0 && lengths != null;
        if (!useDictionary && !bruteValid) {
            passwordSources = null;
            return false;
        }
        List<PasswordSource> sources = new ArrayList<>();
        if (useDictionary) {
            sources.add(dictionarySource);
        }
        if (bruteValid) {
            for (int length : lengths) {
                sources.add(new CharsetSource(charsetSpec.codePoints(), length));
            }
        }
        passwordSources = sources;
        return true;
    }

    private int[] getPasswordLengths() {
        if (!passwordLengthParser.parse(lengthEditView.getText().toString())) {
            return null;
        }
        if (passwordLengthParser.getMin() < 1
                || passwordLengthParser.getMax() > MAX_PASSWORD_LENGTH) {
            return null;
        }
        return passwordLengthParser.values();
    }

    private void updateIdleStatus() {
        if (worker != null) {
            return;
        }
        updatePasswordSources();
        renderRows();
        statusBar.render(new StatusBar.State(StatusBar.IconStatus.IDLE,
                context.getString(R.string.x_selected, 1)));
    }

    private String formatPosition(BigInteger position, BigInteger total) {
        return context.getString(R.string.x_of_y_text, position.toString(), total.toString());
    }

    private BigInteger overallTotal() {
        BigInteger total = ZERO;
        if (passwordSources != null) {
            for (PasswordSource source : passwordSources) {
                total = total.add(source.total());
            }
        }
        return total;
    }

    private void collapseOptions() {
        boolean hasDictionary = false;
        boolean hasBruteForce = false;
        if (passwordSources != null) {
            for (PasswordSource source : passwordSources) {
                if (source instanceof CharsetSource) {
                    hasBruteForce = true;
                } else {
                    hasDictionary = true;
                }
            }
        }
        StringBuilder summary = new StringBuilder();
        if (hasDictionary) {
            summary.append(context.getString(R.string.dictionary));
        }
        if (hasBruteForce) {
            String bruteSummary = buildBruteSummary();
            if (!bruteSummary.isEmpty()) {
                if (summary.length() > 0) {
                    summary.append('\n');
                }
                summary.append(bruteSummary);
            }
        }
        optionsSummaryView.setText(summary);
        optionsSummaryView.setVisibility(View.VISIBLE);
        smartGuessView.setVisibility(View.GONE);
        bruteForceView.setVisibility(View.GONE);
        optionsView.setVisibility(View.VISIBLE);
    }

    private void expandOptions() {
        smartGuessView.setVisibility(View.VISIBLE);
        bruteForceView.setVisibility(View.VISIBLE);
        optionsSummaryView.setVisibility(View.GONE);
        optionsView.setVisibility(View.VISIBLE);
    }

    private String buildBruteSummary() {
        List<Integer> lengths = new ArrayList<>();
        if (passwordSources != null) {
            for (PasswordSource source : passwordSources) {
                if (source instanceof CharsetSource) {
                    lengths.add(((CharsetSource) source).length());
                }
            }
        }
        if (lengths.isEmpty()) {
            return "";
        }
        String charset = CharsetSpec.parse(selectedPresets(),
                        customCheckBox.isChecked() ? customEditView.getText().toString() : "")
                .toEasyString();
        if (charset.isEmpty()) {
            return "";
        }
        List<int[]> ranges = new ArrayList<>();
        int start = lengths.get(0);
        int end = start;
        for (int i = 1; i < lengths.size(); i++) {
            int length = lengths.get(i);
            if (length == end + 1) {
                end = length;
            } else {
                ranges.add(new int[] {start, end});
                start = length;
                end = length;
            }
        }
        ranges.add(new int[] {start, end});
        StringBuilder summary = new StringBuilder();
        for (int i = 0; i < ranges.size(); i++) {
            if (i > 0) {
                summary.append('\n');
            }
            summary.append(charset).append(lengthQuantifier(ranges.get(i)));
        }
        return summary.toString();
    }

    private static String lengthQuantifier(int[] range) {
        if (range[0] == range[1]) {
            return "{" + range[0] + "}";
        }
        return "{" + range[0] + "," + range[1] + "}";
    }

    private ProcessingStatus statusOf(int index) {
        RowState row = rowStates.get(index);
        return row != null ? row.status : ProcessingStatus.QUEUED;
    }

    private void renderRows() {
        List<ZipEntry> entries = zipArchive.getEntries();
        List<FileItemBar.State> items = new ArrayList<>(entries.size());
        for (int i = 0; i < entries.size(); i++) {
            items.add(buildState(i));
        }
        itemAdapter.render(items);
    }

    private FileItemBar.State buildState(int index) {
        return buildState(index, null, ZERO);
    }

    private FileItemBar.State buildState(int index, PasswordSource source, BigInteger position) {
        ZipEntry entry = zipArchive.getEntries().get(index);
        RowState row = rowStates.get(index);
        ProcessingStatus status = row != null ? row.status : ProcessingStatus.QUEUED;
        String summary;
        if (status == ProcessingStatus.RUNNING) {
            summary = source != null ? formatPosition(position, source.total()) : null;
        } else if (status == ProcessingStatus.COMPLETED) {
            summary = row.password;
        } else {
            summary = null;
        }
        return new FileItemBar.State(
                entry.getPath(),
                entry.getPath(),
                summary,
                getDrawableId(context, entry.getPath(), entry.isDirectory(), null),
                false,
                status);
    }

    private void scrollToCurrentIfFollowing(int current) {
        if (current < 0) {
            return;
        }
        LinearLayoutManager layoutManager = (LinearLayoutManager) itemsView.getLayoutManager();
        if (layoutManager == null) {
            return;
        }
        int theLastEntireVisible = layoutManager.findLastCompletelyVisibleItemPosition();
        if (theLastEntireVisible == RecyclerView.NO_POSITION) {
            return;
        }
        if (!touching
                && itemsView.getScrollState() == RecyclerView.SCROLL_STATE_IDLE
                && current >= theLastEntireVisible
                && current <= layoutManager.findLastVisibleItemPosition()) {
            followProgress = true;
        }
        if (followProgress) {
            scrollToIndex(itemsView, current);
        }
    }

    private void renderStatus(StatusBar.IconStatus iconStatus) {
        String content;
        if (iconStatus == StatusBar.IconStatus.STOPPED
                || iconStatus == StatusBar.IconStatus.COMPLETED) {
            content = progressSummary();
        } else {
            content = context.getString(R.string.hashing);
        }
        statusBar.render(new StatusBar.State(iconStatus, content));
    }

    private void renderRunningStatus(BigInteger completed, BigInteger position) {
        statusBar.render(new StatusBar.State(StatusBar.IconStatus.RUNNING,
                formatPosition(completed.add(position), overallTotal())));
    }

    private String progressSummary() {
        int total = 0;
        int found = 0;
        int failed = 0;
        int aborted = 0;
        List<ZipEntry> entries = zipArchive.getEntries();
        for (int index = 0; index < entries.size(); index++) {
            if (!isTarget(entries.get(index))) {
                continue;
            }
            total++;
            switch (statusOf(index)) {
                case COMPLETED:
                    found++;
                    break;
                case FAILED:
                    failed++;
                    break;
                case ABORTED:
                    aborted++;
                    break;
                default:
                    break;
            }
        }
        return context.getString(R.string.find_password_progress_summary,
                found + failed + aborted, total, found, failed, aborted);
    }

    private boolean allPasswordsFound() {
        if (!hasTarget()) {
            return false;
        }
        List<ZipEntry> entries = zipArchive.getEntries();
        for (int index = 0; index < entries.size(); index++) {
            if (isTarget(entries.get(index))
                    && statusOf(index) != ProcessingStatus.COMPLETED) {
                return false;
            }
        }
        return true;
    }

    private boolean hasFoundPassword() {
        for (RowState row : rowStates.values()) {
            if (row.password != null) {
                return true;
            }
        }
        return false;
    }

    private void renderBottomBar() {
        boolean found = hasFoundPassword() || (hasStoredPasswords && worker == null);
        boolean allFound = allPasswordsFound();
        boolean running = worker != null;
        boolean cancelled = running && worker.isCancelled();
        boolean deleteVisible = found && !running;
        boolean startVisible = !running && !allFound;
        boolean closeVisible = allFound && !running;
        bottomBar.render(new PopupBottomBar.State(
                new ButtonState(R.id.action_delete, R.drawable.ia_delete_24, deleteVisible,
                        deleteVisible),
                new ButtonState(R.id.action_find_password, R.drawable.ia_find_password_24,
                        startVisible, !allFound),
                new ButtonState(R.id.action_abort, R.drawable.ic_blockmark_24, running,
                        running && !cancelled),
                new ButtonState(R.id.action_close, R.drawable.ic_checkmark_24,
                        closeVisible, found)));
    }

    private void setControlsEnabled(boolean enabled) {
        dictionaryCheckBox.setEnabled(enabled);
        customCheckBox.setEnabled(enabled);
        lowersCheckBox.setEnabled(enabled);
        uppersCheckBox.setEnabled(enabled);
        digitsCheckBox.setEnabled(enabled);
        punctuationsCheckBox.setEnabled(enabled);
        lengthEditView.setEnabled(enabled);
        customEditView.setEnabled(enabled);
    }

    private void start() {
        if (worker != null) {
            return;
        }
        if (!updatePasswordSources()) {
            return;
        }
        if (!hasTarget()) {
            toast(R.string.no_encrypted_entries);
            return;
        }
        collapseOptions();
        Map<Integer, String> knownPasswords = new HashMap<>();
        for (Map.Entry<Integer, RowState> entry : rowStates.entrySet()) {
            RowState row = entry.getValue();
            if (row.status == ProcessingStatus.COMPLETED && row.password != null) {
                knownPasswords.put(entry.getKey(), row.password);
            }
        }
        rowStates.clear();
        List<ZipEntry> entries = zipArchive.getEntries();
        for (int i = 0; i < entries.size(); i++) {
            if (!isTarget(entries.get(i))) {
                rowStates.put(i, new RowState(ProcessingStatus.COMPLETED, null));
            }
        }
        setControlsEnabled(false);
        renderRows();
        renderStatus(StatusBar.IconStatus.RUNNING);
        FindPasswordWorker search = new FindPasswordWorker(zipArchive, decryptionStore,
                passwordSources, knownPasswords);
        worker = search;
        search.whenUpdated((entryIndex, sourceIndex, position, completedTotal) ->
                containerView.post(() -> {
                    if (worker != search || search.isCancelled()
                            || statusOf(entryIndex) != ProcessingStatus.RUNNING) {
                        return;
                    }
                    PasswordSource source = passwordSources != null
                            && sourceIndex < passwordSources.size()
                            ? passwordSources.get(sourceIndex) : null;
                    itemAdapter.update(entryIndex, buildState(entryIndex, source, position));
                    renderRunningStatus(completedTotal, position);
                }));
        search.whenEntryUpdated((entryIndex, status, password) ->
                containerView.post(() -> handleEntryUpdated(search, entryIndex, status, password)));
        search.whenStopped(reason -> containerView.post(() -> {
            if (worker != search) {
                return;
            }
            handleSearchStopped(search);
        }));
        search.start();
        renderBottomBar();
    }

    private void handleEntryUpdated(FindPasswordWorker search, int entryIndex,
            FindPasswordWorker.EntryStatus status, String password) {
        if (worker != search) {
            return;
        }
        switch (status) {
            case RUNNING:
                rowStates.put(entryIndex, new RowState(ProcessingStatus.RUNNING, null));
                PasswordSource source = passwordSources != null && !passwordSources.isEmpty()
                        ? passwordSources.get(0) : null;
                itemAdapter.update(entryIndex, buildState(entryIndex, source, ZERO));
                scrollToCurrentIfFollowing(entryIndex);
                renderRunningStatus(ZERO, ZERO);
                break;
            case COMPLETED:
                markRow(entryIndex, ProcessingStatus.COMPLETED, password);
                if (password != null) {
                    hasStoredPasswords = true;
                }
                renderBottomBar();
                break;
            case FAILED:
                markRow(entryIndex, ProcessingStatus.FAILED, null);
                break;
            case ABORTED:
                markRow(entryIndex, ProcessingStatus.ABORTED, null);
                break;
            default:
                break;
        }
    }

    private void markRow(int index, ProcessingStatus status, String password) {
        rowStates.put(index, new RowState(status, password));
        itemAdapter.update(index, buildState(index));
    }

    private void handleSearchStopped(FindPasswordWorker search) {
        FindPasswordWorker.Outcome outcome = search.getOutcome();
        if (outcome == null) {
            outcome = FindPasswordWorker.Outcome.ERROR;
        }
        switch (outcome) {
            case COMPLETED:
                finishCompleted();
                break;
            case NOT_FOUND:
                finishFailure(R.string.password_not_found);
                break;
            case UNSUPPORTED:
                finishFailure(R.string.error_password_unsupported);
                break;
            case CANCELLED:
                finishFailure(R.string.password_search_cancelled);
                break;
            case ERROR:
            default:
                finishFailure(R.string.error_failed_to_load_archive);
                break;
        }
    }

    private void abort() {
        if (worker == null || worker.isCancelled()) {
            return;
        }
        worker.cancel();
        renderBottomBar();
    }

    private void finishCompleted() {
        worker = null;
        renderRows();
        renderStatus(StatusBar.IconStatus.COMPLETED);
        setControlsEnabled(true);
        renderBottomBar();
    }

    private void finishFailure(int messageRes) {
        worker = null;
        renderRows();
        renderStatus(StatusBar.IconStatus.STOPPED);
        expandOptions();
        setControlsEnabled(true);
        renderBottomBar();
        if (messageRes != R.string.password_not_found) {
            toast(messageRes);
        }
    }

    private void toast(int resId) {
        Toast.makeText(context, resId, Toast.LENGTH_SHORT).show();
    }

    private static final class RowState {

        final ProcessingStatus status;
        final String password;

        RowState(ProcessingStatus status, String password) {
            this.status = status;
            this.password = password;
        }
    }
}
