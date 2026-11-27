package pd.droidapp.fmgr.widget;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.util.Consumer;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import pd.droidapp.fmgr.R;

public class PathView extends LinearLayout {

    private static final int SEGMENT_MARGIN_DP = 1;
    private static final float DEFAULT_TEXT_SIZE_SP = 14;
    private static final int[] TEXT_SIZE_ATTRS = {android.R.attr.textSize};
    private static final int[] TEXT_COLOR_ATTRS = {android.R.attr.textColor};

    private final float textSize;
    private final ColorStateList textColors;
    private final int separatorColor;
    private final int segmentMargin;

    private Consumer<String> onPathSegmentClicked;

    public PathView(Context context) {
        this(context, null);
    }

    public PathView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);

        DisplayMetrics metrics = getResources().getDisplayMetrics();
        segmentMargin = Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, SEGMENT_MARGIN_DP, metrics));
        float defaultTextSize = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, DEFAULT_TEXT_SIZE_SP, metrics);

        float resolvedTextSize;
        TypedArray sizeAttrs = context.obtainStyledAttributes(attrs, TEXT_SIZE_ATTRS);
        try {
            resolvedTextSize = sizeAttrs.getDimension(0, defaultTextSize);
        } finally {
            sizeAttrs.recycle();
        }

        ColorStateList colors;
        TypedArray colorAttrs = context.obtainStyledAttributes(attrs, TEXT_COLOR_ATTRS);
        try {
            colors = colorAttrs.getColorStateList(0);
        } finally {
            colorAttrs.recycle();
        }
        if (colors == null) {
            colors = resolveThemedColorStateList(context, android.R.attr.textColorPrimary);
        }

        textSize = resolvedTextSize;
        textColors = colors == null ? ColorStateList.valueOf(Color.BLACK) : colors;
        separatorColor = context.getColor(R.color.grey_500);
    }

    private static ColorStateList resolveThemedColorStateList(Context context, int attrRes) {
        TypedValue typedValue = new TypedValue();
        if (!context.getTheme().resolveAttribute(attrRes, typedValue, true)) {
            return null;
        }
        if (typedValue.resourceId != 0) {
            return AppCompatResources.getColorStateList(context, typedValue.resourceId);
        }
        return ColorStateList.valueOf(typedValue.data);
    }

    public void whenPathSegmentClicked(Consumer<String> onPathSegmentClicked) {
        this.onPathSegmentClicked = onPathSegmentClicked;
    }

    public void setPath(@NonNull String path) {
        setPath(path, null);
    }

    public void setPath(@NonNull String path, @Nullable String rootPart) {
        List<String> segments = getSegments(path, rootPart);
        removeAllViews();
        StringBuilder pathBuilder = new StringBuilder();
        boolean isFirst = true;
        for (String segment : segments) {
            if (pathBuilder.length() > 0 && pathBuilder.charAt(pathBuilder.length() - 1) != '/') {
                addView(createSeparatorView());
                pathBuilder.append("/");
            }
            TextView segmentView = isFirst && segment.equals(rootPart)
                    ? createRootSegmentView(segment)
                    : createSegmentView(segment);
            if (isFirst) {
                ((LayoutParams) segmentView.getLayoutParams()).setMarginStart(0);
            }
            pathBuilder.append(segment);
            if (onPathSegmentClicked != null) {
                String segmentPath = pathBuilder.toString();
                segmentView.setOnClickListener(v -> onPathSegmentClicked.accept(segmentPath));
            }
            addView(segmentView);
            isFirst = false;
        }
    }

    private List<String> getSegments(@NonNull String path, String rootPart) {
        if (rootPart != null && !rootPart.equals("/")) {
            if (path.equals(rootPart)) {
                return Collections.singletonList(rootPart);
            } else if (path.startsWith(rootPart + "/")) {
                List<String> segments = Arrays.asList(path.substring(rootPart.length()).split("/", -1));
                segments.set(0, rootPart);
                return segments;
            }
        }
        if (path.equals("/")) {
            return Collections.singletonList("/");
        }
        List<String> segments = Arrays.asList(path.split("/", -1));
        if (segments.get(0).isEmpty()) {
            segments.set(0, "/");
        }
        return segments;
    }

    private TextView createRootSegmentView(String text) {
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        int paddingX = Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 2, metrics));
        int paddingY = Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 1, metrics));
        TextView textView = createSegmentView(text);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize * 0.9f);
        textView.setPadding(paddingX, paddingY, paddingX, paddingY);
        textView.setBackgroundColor(Color.argb(0x11, 0, 0, 0));
        textView.setTypeface(Typeface.MONOSPACE);
        return textView;
    }

    private TextView createSegmentView(String text) {
        TextView textView = createTextView(text);
        textView.setTextColor(textColors);
        LayoutParams layoutParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        layoutParams.setMarginStart(segmentMargin);
        layoutParams.setMarginEnd(segmentMargin);
        textView.setLayoutParams(layoutParams);
        return textView;
    }

    private TextView createTextView(String text) {
        TextView textView = new TextView(getContext());
        textView.setText(text);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize);
        textView.setSingleLine(true);
        return textView;
    }

    private TextView createSeparatorView() {
        TextView textView = createTextView("/");
        textView.setTextColor(separatorColor);
        return textView;
    }
}
