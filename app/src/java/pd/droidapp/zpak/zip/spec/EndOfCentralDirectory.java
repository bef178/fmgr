package pd.droidapp.zpak.zip.spec;

import static pd.droidapp.fmgr.fileheader.BytesReadUtil.bytesStartsWith;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt16LittleEndian;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt32LittleEndian;

public final class EndOfCentralDirectory {

    // required
    public static final int[] SIGNATURE = new int[] {'P', 'K', 0x05, 0x06};

    public static boolean validate(byte[] a, int i) {
        return a != null && i >= 0 && i + 22 <= a.length
                && bytesStartsWith(a, i, SIGNATURE)
                && i + 22 + readUnsignedInt16LittleEndian(a, i + 20) == a.length;
    }

    /**
     * 将 zip 视为单一的 byte[] 时，此为 EOCD 的起始偏移
     */
    public final long offset;

    public final byte[] data;

    public EndOfCentralDirectory(long offset, byte[] data) {
        this.offset = offset;
        this.data = data;
    }

    /**
     * byte 4,+2
     * 分卷的卷号，以 0 起始。若不分卷，为 0
     */
    public int diskNumber() {
        return readUnsignedInt16LittleEndian(data, 4);
    }

    /**
     * byte 6,+2
     * CD 所在的卷的卷号
     */
    public int centralDirectoryDiskNumber() {
        return readUnsignedInt16LittleEndian(data, 6);
    }

    /**
     * byte 8,+2
     * 本卷上的 CDR 数量。CD 可以跨卷但 CDR 不可以跨卷
     */
    public int numCentralDirectoryRecordsOnDisk() {
        return readUnsignedInt16LittleEndian(data, 8);
    }

    /**
     * byte 10,+2
     * CDR 总数量
     */
    public int numCentralDirectoryRecords() {
        return readUnsignedInt16LittleEndian(data, 10);
    }

    /**
     * byte 12,+4
     * CD 的字节数。加密时为加密后的字节数
     */
    public long centralDirectoryLength() {
        return readUnsignedInt32LittleEndian(data, 12);
    }

    /**
     * byte 16,+4
     * CD 相对于其所在的卷的起始偏移。若 zip64，为 0xFFFFFFFF。
     */
    public long centralDirectoryDiskOffset() {
        return readUnsignedInt32LittleEndian(data, 16);
    }

    /**
     * byte 20,+2
     */
    public int commentLength() {
        return readUnsignedInt16LittleEndian(data, 20);
    }

    public boolean isZip64() {
        return diskNumber() == 0xFFFF
                || centralDirectoryDiskNumber() == 0xFFFF
                || numCentralDirectoryRecordsOnDisk() == 0xFFFF
                || numCentralDirectoryRecords() == 0xFFFF
                || centralDirectoryLength() == 0xFFFFFFFFL
                || centralDirectoryDiskOffset() == 0xFFFFFFFFL;
    }
}
