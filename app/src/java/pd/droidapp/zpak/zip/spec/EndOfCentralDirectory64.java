package pd.droidapp.zpak.zip.spec;

import java.util.Arrays;

import static pd.droidapp.fmgr.fileheader.BytesReadUtil.bytesStartsWith;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt16LittleEndian;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt32LittleEndian;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt63LittleEndian;

public final class EndOfCentralDirectory64 {

    // required
    public static final int[] SIGNATURE = new int[] {'P', 'K', 0x06, 0x06};

    public static boolean validate(byte[] a, int i) {
        if (a == null || i < 0 || a.length - i < 56
                || !bytesStartsWith(a, i, EndOfCentralDirectory64.SIGNATURE)) {
            return false;
        }
        long recordLength = readUnsignedInt63LittleEndian(a, i + 4);
        return recordLength >= 44 && i + 12 + recordLength == a.length;
    }

    public final long offset;
    public final byte[] data;

    public EndOfCentralDirectory64(long offset, byte[] data) {
        this.offset = offset;
        this.data = data;
    }

    /**
     * byte 4,+8
     * EOCD64 余下部分的长度(不含签名与此字段)，实际为 EOCD64 长度减 12
     */
    public long recordLength() {
        return readUnsignedInt63LittleEndian(data, 4);
    }

    /**
     * byte 12,+2
     * 创建该条目的版本号
     */
    public int versionCreated() {
        return readUnsignedInt16LittleEndian(data, 12);
    }

    /**
     * byte 14,+2
     * 解压所需的最低版本号
     */
    public int minVersionToExtract() {
        return readUnsignedInt16LittleEndian(data, 14);
    }

    /**
     * byte 16,+4
     */
    public long diskNumber() {
        return readUnsignedInt32LittleEndian(data, 16);
    }

    /**
     * byte 20,+4
     */
    public long centralDirectoryDiskNumber() {
        return readUnsignedInt32LittleEndian(data, 20);
    }

    /**
     * byte 24,+8
     */
    public long numCentralDirectoryRecordsOnDisk() {
        return readUnsignedInt63LittleEndian(data, 24);
    }

    /**
     * byte 32,+8
     */
    public long numCentralDirectoryRecords() {
        return readUnsignedInt63LittleEndian(data, 32);
    }

    /**
     * byte 40,+8
     */
    public long centralDirectoryLength() {
        return readUnsignedInt63LittleEndian(data, 40);
    }

    /**
     * byte 48,+8
     */
    public long centralDirectoryDiskOffset() {
        return readUnsignedInt63LittleEndian(data, 48);
    }

    /**
     * byte 56,+n
     */
    public byte[] extensibleData() {
        return Arrays.copyOfRange(data, 56, data.length);
    }
}
