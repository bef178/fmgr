package pd.droidapp.zpak;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.SimpleItemAnimator;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.util.Collections;
import java.util.LinkedList;
import java.util.List;

import pd.droidapp.fmgr.R;
import pd.droidapp.fmgr.popup.InfoPopup;
import pd.droidapp.fmgr.repository.WorkerPool;
import pd.droidapp.fmgr.view.ActionBar;
import pd.droidapp.fmgr.view.ButtonState;
import pd.droidapp.fmgr.view.FileItemAdapter;
import pd.droidapp.fmgr.view.FileItemBar;
import pd.droidapp.fmgr.view.StatusBar;
import pd.droidapp.zpak.zip.ZipArchive;
import pd.droidapp.zpak.zip.ZipEntry;
import pd.util.PathOps;

import static pd.droidapp.fmgr.util.FileIconUtil.getDrawableId;
import static pd.droidapp.fmgr.util.Util.getEncryptionString;
import static pd.droidapp.fmgr.util.Util.getSizeString;
import static pd.droidapp.fmgr.util.Util.getThemedColor;

public class ZipFragment extends Fragment {

    private static final String MIME_ZIP = "application/zip";

    public static boolean mimeSupports(String mime) {
        return MIME_ZIP.equals(mime);
    }

    // views
    private ActionBar actionBar;
    private StatusBar statusBar;
    private SwipeRefreshLayout swipeRefreshView;
    private RecyclerView itemsView;
    private FileItemAdapter itemAdapter;

    private ZipArchive zipArchive;
    private int generation;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.zip_fragment, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        String path = getArguments() != null
                ? getArguments().getString(ZpakActivity.EXTRA_PATH)
                : null;
        if (path == null) {
            requireActivity().finish();
            return;
        }

        ImageButton backButton = view.findViewById(R.id.action_back);
        TextView titleView = view.findViewById(R.id.zip_title);
        actionBar = new ActionBar(view.findViewById(R.id.action_bar));
        statusBar = new StatusBar(view.findViewById(R.id.status_bar), R.drawable.ic_checkmark_24);
        swipeRefreshView = view.findViewById(R.id.zip_swipe_refresh);
        itemsView = view.findViewById(R.id.zip_items);
        itemAdapter = new FileItemAdapter();

        backButton.setOnClickListener(v -> requireActivity().finish());
        titleView.setText(PathOps.singleton.basename(path));
        actionBar.whenButtonClicked(id -> {
            if (id == R.drawable.ic_info_24) {
                new InfoPopup(view, path).show();
            } else if (id == R.drawable.ia_unzip_24) {
                new UnzipPopup(view, path).show();
            } else if (id == R.id.action_find_password && zipArchive != null) {
                new FindPasswordPopup(view, zipArchive).show();
            }
        });
        renderActionBar();
        swipeRefreshView.setOnRefreshListener(() -> loadArchive(path));
        swipeRefreshView.setColorSchemeColors(
                getThemedColor(requireContext(), com.google.android.material.R.attr.colorPrimary));
        initItemsView();

        loadArchive(path);
    }

    private void renderActionBar() {
        actionBar.render(new ActionBar.State(
                new ButtonState[] {
                        new ButtonState(R.drawable.ic_info_24),
                },
                new ButtonState(R.drawable.ia_unzip_24),
                new ButtonState(R.id.action_find_password, R.drawable.ia_find_password_24,
                        zipArchive != null && zipArchive.isEncrypted(), true)));
    }

    private void initItemsView() {
        itemsView.setLayoutManager(new LinearLayoutManager(requireContext()));
        itemsView.setAdapter(itemAdapter);
        RecyclerView.ItemAnimator itemAnimator = itemsView.getItemAnimator();
        if (itemAnimator instanceof SimpleItemAnimator) {
            ((SimpleItemAnimator) itemAnimator).setSupportsChangeAnimations(false);
        }
    }

    private void loadArchive(String path) {
        View view = getView();
        if (view == null) {
            return;
        }
        zipArchive = null;
        renderActionBar();
        int generation = ++this.generation;
        swipeRefreshView.setRefreshing(true);
        statusBar.render(new StatusBar.State(StatusBar.IconStatus.RUNNING, ""));
        WorkerPool.post(() -> {
            ZipArchive loaded = ZipArchive.parse(path);
            view.post(() -> {
                if (!isAdded() || getView() != view || generation != this.generation) {
                    return;
                }
                swipeRefreshView.setRefreshing(false);
                if (loaded == null) {
                    Toast.makeText(requireContext(), R.string.error_failed_to_load_archive, Toast.LENGTH_SHORT).show();
                    requireActivity().finish();
                    return;
                }
                zipArchive = loaded;
                renderActionBar();
                showEntries();
            });
        });
    }

    private void showEntries() {
        List<FileItemBar.State> states = new LinkedList<>();
        for (ZipEntry entry : zipArchive.getEntries()) {
            boolean isDirectory = entry.isDirectory();
            String summary;
            if (isDirectory) {
                summary = getString(R.string.mime_directory);
            } else if (entry.isEncrypted()) {
                summary = getString(R.string.zip_file_summary,
                        getSizeString(entry.getUncompressedSize()),
                        getEncryptionString(requireContext(), Collections.singleton(entry.getEncryptionType())));
            } else {
                summary = getSizeString(entry.getUncompressedSize());
            }
            states.add(new FileItemBar.State(
                    entry.getPath(),
                    entry.getPath(),
                    summary,
                    getDrawableId(requireContext(), entry.getPath(), isDirectory, null),
                    false));
        }
        statusBar.render(new StatusBar.State(StatusBar.IconStatus.IDLE, getString(R.string.x_items, states.size())));
        itemAdapter.render(states, true);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        generation++;
        zipArchive = null;
        actionBar = null;
        statusBar = null;
        swipeRefreshView = null;
        itemsView = null;
        itemAdapter = null;
    }
}
