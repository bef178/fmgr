package pd.droidapp.zpak.zip.spec;

/**
 * 只出现在分卷（multi-disk）归档的第一卷/第一盘开头，位于第一个本地文件头之前
 * 普通的单文件 ZIP 没有这个标记
 */
public final class SpanningMarker {

    public static final int[] SIGNATURE = new int[] {'P', 'K', 0x07, 0x08};

    public static final int[] TEMPORARY_SIGNATURE = new int[] {'P', 'K', '0', '0'};

    // byte [0,4)
    public final byte[] signature;

    public SpanningMarker(byte[] signature) {
        this.signature = signature;
    }
}
