package pd.droidapp.fmgr.view;

import androidx.annotation.DrawableRes;

import java.util.Objects;

public class ButtonState {

    public final int id;
    public final int drawableId;
    public final boolean visible;
    public final boolean enabled;
    public final boolean selected;

    public ButtonState(@DrawableRes int drawableId) {
        this(drawableId, true, true);
    }

    public ButtonState(@DrawableRes int drawableId, boolean visible) {
        this(drawableId, visible, true);
    }

    public ButtonState(@DrawableRes int drawableId, boolean visible, boolean enabled) {
        this(drawableId, drawableId, visible, enabled);
    }

    public ButtonState(@DrawableRes int drawableId, boolean visible, boolean enabled, boolean selected) {
        this(drawableId, drawableId, visible, enabled, selected);
    }

    public ButtonState(int id, @DrawableRes int drawableId, boolean visible, boolean enabled) {
        this(id, drawableId, visible, enabled, false);
    }

    public ButtonState(int id, @DrawableRes int drawableId, boolean visible, boolean enabled, boolean selected) {
        this.id = id;
        this.drawableId = drawableId;
        this.visible = visible;
        this.enabled = enabled;
        this.selected = selected;
    }

    @Override
    public boolean equals(Object o) {
        if (o == this) {
            return true;
        }
        if (!(o instanceof ButtonState)) {
            return false;
        }
        ButtonState another = (ButtonState) o;
        return id == another.id
                && drawableId == another.drawableId
                && visible == another.visible
                && enabled == another.enabled
                && selected == another.selected;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, drawableId, visible, enabled, selected);
    }
}
