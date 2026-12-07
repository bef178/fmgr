package pd.droidapp.zpak.zip.spec;

import static pd.droidapp.fmgr.fileheader.BytesReadUtil.bytesStartsWith;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt32LittleEndian;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt63LittleEndian;

/**
 * 20 bytes
 */
public final class EndOfCentralDirectory64Locator {

    // required
    private static final int[] SIGNATURE = new int[] {'P', 'K', 0x06, 0x07};

    public static boolean validate(byte[] tail, int i) {
        return tail != null && i >= 0 && i + 20 <= tail.length
                && bytesStartsWith(tail, i, SIGNATURE);
    }

    public final long offset;
    public final byte[] data;

    public EndOfCentralDirectory64Locator(long offset, byte[] data) {
        this.offset = offset;
        this.data = data;
    }

    /**
     * byte 4,+4
     * EOCD64 所在的卷的卷号
     */
    public long eocd64DiskNumber() {
        return readUnsignedInt32LittleEndian(data, 4);
    }

    /**
     * byte 8,+8
     * EOCD64 相对于其所在的卷的起始偏移
     */
    public long eocd64DiskOffset() {
        return readUnsignedInt63LittleEndian(data, 8);
    }

    /**
     * byte 16,+4
     * 总盘数
     */
    public long numDisks() {
        return readUnsignedInt32LittleEndian(data, 16);
    }
}
