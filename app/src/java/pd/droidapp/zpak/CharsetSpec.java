package pd.droidapp.zpak;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

final class CharsetSpec {

    static CharsetSpec parse(EnumSet<PresetCharset> presets, String custom) {
        TreeSet<Integer> all = new TreeSet<>();
        if (custom != null) {
            custom.codePoints().forEach(all::add);
        }
        for (PresetCharset preset : presets) {
            for (int codePoint : preset.codePoints) {
                all.add(codePoint);
            }
        }
        return new CharsetSpec(all);
    }

    static CharsetSpec parse(String charset) {
        TreeSet<Integer> all = new TreeSet<>();
        if (charset != null) {
            charset.codePoints().forEach(all::add);
        }
        return new CharsetSpec(all);
    }

    private final int[] codePoints;

    private CharsetSpec(TreeSet<Integer> codePoints) {
        int[] result = new int[codePoints.size()];
        int i = 0;
        for (int codePoint : codePoints) {
            result[i++] = codePoint;
        }
        this.codePoints = result;
    }

    int size() {
        return codePoints.length;
    }

    boolean contains(int codePoint) {
        return Arrays.binarySearch(codePoints, codePoint) >= 0;
    }

    int[] codePoints() {
        return codePoints;
    }

    String toCharset() {
        return new String(codePoints, 0, codePoints.length);
    }

    String toEasyString() {
        EnumSet<PresetCharset> presets = EnumSet.noneOf(PresetCharset.class);
        for (PresetCharset preset : PresetCharset.values()) {
            boolean hasAll = true;
            for (int codePoint : preset.codePoints) {
                if (!contains(codePoint)) {
                    hasAll = false;
                    break;
                }
            }
            if (hasAll) {
                presets.add(preset);
            }
        }

        List<Integer> extra = new LinkedList<>();
        for (int codePoint : codePoints) {
            boolean covered = false;
            for (PresetCharset preset : presets) {
                if (preset.contains(codePoint)) {
                    covered = true;
                    break;
                }
            }
            if (!covered) {
                extra.add(codePoint);
            }
        }

        StringBuilder sb = new StringBuilder();
        for (PresetCharset preset : presets) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append('@').append(preset.name().toLowerCase(Locale.ROOT));
        }
        if (!extra.isEmpty()) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            // build regex
            sb.append('[');
            for (int codePoint : extra) {
                switch (codePoint) {
                    case '\\':
                        sb.append("\\\\");
                        break;
                    case '[':
                        sb.append("\\[");
                        break;
                    case ']':
                        sb.append("\\]");
                        break;
                    case '^':
                        sb.append("\\^");
                        break;
                    case '-':
                        sb.append("\\-");
                        break;
                    default:
                        sb.appendCodePoint(codePoint);
                        break;
                }
            }
            sb.append(']');
        }
        return sb.toString();
    }
}
