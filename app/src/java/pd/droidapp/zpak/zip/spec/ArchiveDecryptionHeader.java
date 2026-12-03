package pd.droidapp.zpak.zip.spec;

import java.util.Arrays;

import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt16LittleEndian;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt32LittleEndian;

public final class ArchiveDecryptionHeader {

    public static boolean validate(byte[] a, int i) {
        if (a == null || i < 0 || a.length - i < 6) {
            return false;
        }
        int ivLength = readUnsignedInt16LittleEndian(a, i);
        if (i + 6 + ivLength > a.length) {
            return false;
        }
        long dataLength = readUnsignedInt32LittleEndian(a, i + 2 + ivLength);
        if (dataLength < 2 || dataLength > a.length - i - 6 - ivLength) {
            return false;
        }
        return readUnsignedInt16LittleEndian(a, i + 6 + ivLength) == 3;
    }

    public static long totalLength(byte[] a, int i) {
        int ivLength = readUnsignedInt16LittleEndian(a, i);
        long decryptionDataLength = readUnsignedInt32LittleEndian(a, i + 2 + ivLength);
        return 2 + ivLength + 4 + decryptionDataLength;
    }

    public final long offset;

    public final byte[] data;

    public ArchiveDecryptionHeader(long offset, byte[] data) {
        this.offset = offset;
        this.data = data;
    }

    public long totalLength() {
        return totalLength(data, 0);
    }

    /**
     * byte 0,+2
     */
    public int ivLength() {
        return readUnsignedInt16LittleEndian(data, 0);
    }

    /**
     * byte 2,+n
     */
    public byte[] ivData() {
        int start = 2;
        return Arrays.copyOfRange(data, start, start + ivLength());
    }

    /**
     * byte 2+ivLength,+4
     */
    public long decryptionDataLength() {
        return readUnsignedInt32LittleEndian(data, 2 + ivLength());
    }

    /**
     * byte 2+ivLength+4,+n
     */
    public byte[] decryptionData() {
        int start = 6 + ivLength();
        return Arrays.copyOfRange(data, start, data.length);
    }
}
