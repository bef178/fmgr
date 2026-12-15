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

import java.util.ArrayList;
import java.util.Collections;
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
import pd.droidapp.zpak.zip.ZipParser;
import pd.util.PathOps;

import static pd.droidapp.fmgr.util.FileIconUtil.getDrawableId;
import static pd.droidapp.fmgr.util.Util.getSizeString;
import static pd.droidapp.fmgr.util.Util.getThemedColor;
import static pd.droidapp.fmgr.util.Util.getZipEncryptionString;

public class ZipFragment extends Fragment {

    private static final String MIME_ZIP = "application/zip";

    // views
    private StatusBar statusBar;
    private SwipeRefreshLayout swipeRefreshView;
    private RecyclerView itemsView;
    private FileItemAdapter itemAdapter;
    private ActionBar actionBar;
    private int generation;

    public static boolean mimeSupports(String mime) {
        return MIME_ZIP.equals(mime);
    }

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
            }
        });
        actionBar.render(new ActionBar.State(
                new ButtonState[] {
                        new ButtonState(R.drawable.ic_info_24),
                },
                new ButtonState(R.drawable.ia_unzip_24)));
        swipeRefreshView.setOnRefreshListener(() -> loadArchive(path));
        swipeRefreshView.setColorSchemeColors(
                getThemedColor(requireContext(), com.google.android.material.R.attr.colorPrimary));
        initItemsView();

        loadArchive(path);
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
        int generation = ++this.generation;
        swipeRefreshView.setRefreshing(true);
        statusBar.render(new StatusBar.State(StatusBar.IconStatus.RUNNING, ""));
        WorkerPool.post(() -> {
            ZipArchive loaded = new ZipParser(path).parse();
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
                showEntries(loaded);
            });
        });
    }

    private void showEntries(ZipArchive archive) {
        List<ZipEntry> entries = archive.getEntries();
        List<FileItemBar.State> states = new ArrayList<>(entries.size());
        for (ZipEntry item : entries) {
            boolean isDirectory = item.isDirectory();
            String summary;
            if (isDirectory) {
                summary = getString(R.string.mime_directory);
            } else if (item.isEncrypted()) {
                summary = getString(R.string.zip_file_summary,
                        getSizeString(item.getUncompressedSize()),
                        getZipEncryptionString(requireContext(), Collections.singleton(item.getEncryptionType())));
            } else {
                summary = getSizeString(item.getUncompressedSize());
            }
            states.add(new FileItemBar.State(
                    item.getPath(),
                    item.getPath(),
                    summary,
                    getDrawableId(requireContext(), item.getPath(), isDirectory, null),
                    false));
        }
        itemAdapter.render(states, true);
        statusBar.render(new StatusBar.State(StatusBar.IconStatus.IDLE, getString(R.string.x_items, entries.size())));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        generation++;
        itemsView = null;
        swipeRefreshView = null;
        itemAdapter = null;
        actionBar = null;
        statusBar = null;
    }
}
