package pd.droidapp.fmgr.view;

import android.view.View;
import android.widget.LinearLayout;
import androidx.annotation.Nullable;
import androidx.core.util.Consumer;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.IntConsumer;

import pd.droidapp.fmgr.R;
import pd.droidapp.fmgr.widget.PathView;

import static pd.droidapp.fmgr.util.Util.renderButtonStates;

public class PathBar {

    private IntConsumer onButtonClicked;

    private final LinearLayout selfView;
    private final PathView pathView;
    private final LinearLayout buttonsView;

    private State state;

    public PathBar(LinearLayout selfView) {
        this.selfView = selfView;
        pathView = selfView.findViewById(R.id.path_view);
        buttonsView = selfView.findViewById(R.id.path_buttons);

        selfView.setVisibility(View.GONE);
    }

    public void whenPathSegmentClicked(Consumer<String> onPathSegmentClicked) {
        pathView.whenPathSegmentClicked(onPathSegmentClicked);
    }

    public void whenButtonClicked(IntConsumer onButtonClicked) {
        this.onButtonClicked = onButtonClicked;
    }

    /**
     * null state for no change
     */
    public void render(State state) {
        if (state == null) {
            return;
        } else if (state.path == null) {
            this.state = state;
            selfView.setVisibility(View.GONE);
            return;
        }

        State oldState = this.state;
        this.state = state;

        if (oldState == null || !Objects.equals(oldState.path, state.path)
                || !Objects.equals(oldState.rootPart, state.rootPart)) {
            pathView.setPath(state.path, state.rootPart);
        }

        renderButtonStates(state.buttonStates, buttonsView, R.layout.status_button, id -> {
            if (onButtonClicked != null) {
                onButtonClicked.accept(id);
            }
        });

        selfView.setVisibility(View.VISIBLE);
    }

    public static class State {

        public final String path;
        public final String rootPart;
        public final List<ButtonState> buttonStates;

        public State(String path, ButtonState... buttonStates) {
            this(path, null, buttonStates);
        }

        public State(String path, @Nullable String rootPart, ButtonState... buttonStates) {
            this.path = path;
            this.rootPart = rootPart;
            this.buttonStates = Arrays.asList(buttonStates);
        }
    }
}
