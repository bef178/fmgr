package pd.droidapp.zpak.zip.spec;

import static pd.droidapp.fmgr.fileheader.BytesReadUtil.bytesStartsWith;

/**
 * 仅出现在分卷压缩的第一卷的开头，其后即为第一个 LFH
 * 普通的单文件 ZIP 没有这个标记
 */
public final class SpanningMarker {

    public static final int[] SIGNATURE = new int[] {'P', 'K', 0x07, 0x08};

    public static final int[] TEMPORARY_SIGNATURE = new int[] {'P', 'K', 0x30, 0x30};

    public static boolean validate(byte[] a, int i) {
        return a != null && i >= 0 && i + 4 <= a.length
                && (bytesStartsWith(a, i, SIGNATURE) || bytesStartsWith(a, i, TEMPORARY_SIGNATURE));
    }

    /**
     * byte [0,4)
     */
    public final byte[] data;

    public SpanningMarker(byte[] data) {
        this.data = data;
    }
}
