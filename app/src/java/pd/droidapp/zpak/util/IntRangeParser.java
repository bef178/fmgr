package pd.droidapp.zpak.util;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * e.g. "1-3,6" => {(1,4),(6,7)} => [1,2,3,6]
 * 0 or positive only
 */
public final class IntRangeParser {

    private List<IntRange> intRanges = Collections.emptyList();

    public boolean parse(String text) {
        intRanges = Collections.emptyList();
        if (text == null) {
            return false;
        }
        text = text.trim();
        if (text.isEmpty()) {
            return false;
        }
        List<IntRange> parsed = new ArrayList<>();
        for (String part : text.split(",")) {
            String token = part.trim();
            if (token.isEmpty()) {
                continue;
            }
            int dash = token.indexOf('-');
            int start;
            int end;
            try {
                if (dash < 0) {
                    start = Integer.parseInt(token);
                    end = start;
                } else {
                    start = Integer.parseInt(token.substring(0, dash).trim());
                    end = Integer.parseInt(token.substring(dash + 1).trim());
                }
            } catch (NumberFormatException e) {
                return false;
            }
            if (start > end || end == Integer.MAX_VALUE) {
                return false;
            }
            parsed.add(new IntRange(start, end + 1));
        }
        if (parsed.isEmpty()) {
            return false;
        }

        List<IntRange> merged = sortAndMerge(parsed);
        intRanges = Collections.unmodifiableList(merged);
        return true;
    }

    @NonNull
    private static List<IntRange> sortAndMerge(List<IntRange> parsed) {
        parsed.sort(Comparator.comparingInt(IntRange::start).thenComparingInt(IntRange::end));
        List<IntRange> merged = new ArrayList<>();
        int start = parsed.get(0).start;
        int end = parsed.get(0).end;
        for (int i = 1; i < parsed.size(); i++) {
            IntRange next = parsed.get(i);
            if (next.start <= end) {
                if (next.end > end) {
                    end = next.end;
                }
            } else {
                merged.add(new IntRange(start, end));
                start = next.start;
                end = next.end;
            }
        }
        merged.add(new IntRange(start, end));
        return merged;
    }

    public int size() {
        int total = 0;
        for (IntRange intRange : intRanges) {
            total += intRange.end - intRange.start;
        }
        return total;
    }

    public List<IntRange> ranges() {
        return intRanges;
    }

    public int getMin() {
        return intRanges.get(0).start;
    }

    public int getMax() {
        return intRanges.get(intRanges.size() - 1).end - 1;
    }

    public boolean contains(int value) {
        for (IntRange intRange : intRanges) {
            if (value < intRange.start) {
                return false;
            }
            if (value < intRange.end) {
                return true;
            }
        }
        return false;
    }

    public int[] values() {
        int[] result = new int[size()];
        int i = 0;
        for (IntRange intRange : intRanges) {
            for (int value = intRange.start; value < intRange.end; value++) {
                result[i++] = value;
            }
        }
        return result;
    }

    public static final class IntRange {

        private final int start;
        private final int end;

        public IntRange(int start, int end) {
            this.start = start;
            this.end = end;
        }

        public int start() {
            return start;
        }

        public int end() {
            return end;
        }
    }
}
