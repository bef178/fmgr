package pd.droidapp.zpak;

import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import pd.droidapp.fmgr.R;
import pd.droidapp.fmgr.fileheader.FileMimeUtil;
import pd.util.FileOps;

public class ZpakActivity extends AppCompatActivity {

    public static final String EXTRA_PATH = "path";

    public static boolean supports(String mime) {
        return ZipFragment.mimeSupports(mime);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            return;
        }
        String path = getIntent().getStringExtra(EXTRA_PATH);
        if (path == null || !FileOps.singleton.stat(path).exists(true)) {
            Toast.makeText(this, R.string.error_file_not_exist, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        String mimeType = FileMimeUtil.mimeByContent(path);
        if (!ZipFragment.mimeSupports(mimeType)) {
            Toast.makeText(this, R.string.error_failed_to_load_archive, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        ZipFragment fragment = new ZipFragment();
        Bundle arguments = new Bundle();
        arguments.putString(EXTRA_PATH, path);
        fragment.setArguments(arguments);
        getSupportFragmentManager().beginTransaction()
                .replace(android.R.id.content, fragment)
                .commit();
    }
}
