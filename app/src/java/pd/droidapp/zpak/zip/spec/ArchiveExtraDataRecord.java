package pd.droidapp.zpak.zip.spec;

import java.util.Arrays;

import static pd.droidapp.fmgr.fileheader.BytesReadUtil.bytesStartsWith;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt32LittleEndian;

public final class ArchiveExtraDataRecord {

    // required
    public static final int[] SIGNATURE = new int[] {'P', 'K', 0x06, 0x08};

    public static boolean validate(byte[] a, int i) {
        if (a == null || i < 0 || a.length - i < 8
                || !bytesStartsWith(a, i, SIGNATURE)) {
            return false;
        }
        return i + totalLength(a, i) <= a.length;
    }

    public static long totalLength(byte[] a, int i) {
        return 4 + 4 + readUnsignedInt32LittleEndian(a, i + 4);
    }

    public final long offset;

    public final byte[] data;

    public ArchiveExtraDataRecord(long offset, byte[] data) {
        this.offset = offset;
        this.data = data;
    }

    public long totalLength() {
        return totalLength(data, 0);
    }

    /**
     * byte 4,+4
     */
    public long extraDataLength() {
        return readUnsignedInt32LittleEndian(data, 4);
    }

    /**
     * byte 8,+n
     */
    public byte[] extraData() {
        return Arrays.copyOfRange(data, 8, data.length);
    }
}
