package pd.droidapp.zpak;

import android.content.Context;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.SimpleItemAnimator;

import java.util.Collections;

import pd.droidapp.fmgr.R;
import pd.droidapp.fmgr.popup.ProcessingPopup;
import pd.droidapp.fmgr.view.ButtonState;
import pd.droidapp.fmgr.view.FileItemAdapter;
import pd.droidapp.fmgr.view.FileItemBar;
import pd.droidapp.fmgr.view.PopupBottomBar;
import pd.droidapp.fmgr.view.PopupTitleBar;


public class UnzipPasswordPopup extends ProcessingPopup {

    private final EditText passwordEditView;
    private final RecyclerView itemsView;
    private final FileItemAdapter itemAdapter;

    private OnFinishedListener onFinished;
    private boolean resolved;
    private boolean skipped;
    private String password;

    public UnzipPasswordPopup(View containerView, String hint, FileItemBar.State itemState) {
        super(containerView);
        passwordEditView = contentView.findViewById(R.id.unzip_password_edit);
        passwordEditView.setHint(hint);
        itemsView = contentView.findViewById(R.id.unzip_password_items);
        itemAdapter = new FileItemAdapter();
        initItemsView(itemState);

        bottomBar.whenButtonClicked(id -> {
            if (id == R.id.action_close) {
                confirm();
            }
        });

        passwordEditView.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                confirm();
                return true;
            }
            return false;
        });
    }

    public void whenFinished(OnFinishedListener onFinished) {
        this.onFinished = onFinished;
    }

    @Override
    protected void inflateContentView() {
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) contentView.getLayoutParams();
        params.width = context.getResources().getDimensionPixelSize(R.dimen.processing_popup_width);
        params.height = LinearLayout.LayoutParams.WRAP_CONTENT;
        contentView.setLayoutParams(params);
        LayoutInflater.from(context).inflate(R.layout.unzip_password_popup_content, contentView, true);
    }

    private void initItemsView(FileItemBar.State itemState) {
        itemsView.setLayoutManager(new LinearLayoutManager(context));
        itemsView.setAdapter(itemAdapter);
        RecyclerView.ItemAnimator itemAnimator = itemsView.getItemAnimator();
        if (itemAnimator instanceof SimpleItemAnimator) {
            ((SimpleItemAnimator) itemAnimator).setSupportsChangeAnimations(false);
        }
        itemAdapter.render(Collections.singletonList(itemState));
    }

    @Override
    protected void setupDialogWindow(@NonNull Window window) {
        window.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        window.getAttributes().y = context.getResources().getDimensionPixelSize(R.dimen.edit_popup_top_margin);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
    }

    @Override
    protected void onDismissing(Runnable continueDismiss) {
        continueDismiss.run();
    }

    @Override
    protected void onDismissed() {
        if (!resolved) {
            skipped = true;
        }
        if (onFinished != null) {
            onFinished.accept(skipped ? null : password, skipped);
        }
    }

    @Override
    protected void onShow() {
        titleBar.render(new PopupTitleBar.State(context.getString(R.string.password)));
        bottomBar.render(new PopupBottomBar.State(
                new ButtonState(R.id.action_close, R.drawable.ic_checkmark_24, true, true)));
        passwordEditView.requestFocus();
    }

    private void confirm() {
        if (resolved) {
            return;
        }
        resolved = true;
        skipped = false;
        password = passwordEditView.getText().toString();
        selfDialog.dismiss();
        hideKeyboard();
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(passwordEditView.getWindowToken(), 0);
        }
    }

    public interface OnFinishedListener {
        void accept(String password, boolean skipped);
    }
}
