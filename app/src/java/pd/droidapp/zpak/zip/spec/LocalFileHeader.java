package pd.droidapp.zpak.zip.spec;

import java.util.Arrays;

import static pd.droidapp.fmgr.fileheader.BytesReadUtil.bytesStartsWith;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt16LittleEndian;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt32LittleEndian;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt63LittleEndian;

public final class LocalFileHeader {

    // required
    public static final int[] SIGNATURE = new int[] {'P', 'K', 0x03, 0x04};

    public static boolean validate(byte[] a, int i) {
        if (a == null || i < 0 || i + 30 > a.length
                || !bytesStartsWith(a, i, SIGNATURE)) {
            return false;
        }
        return i + totalLength(a, i) <= a.length;
    }

    public static int totalLength(byte[] a, int i) {
        return 30 + readUnsignedInt16LittleEndian(a, i + 26)
                + readUnsignedInt16LittleEndian(a, i + 28);
    }

    public final long offset;

    public final byte[] data;

    public LocalFileHeader(long offset, byte[] data) {
        this.offset = offset;
        this.data = data;
    }

    public int totalLength() {
        return totalLength(data, 0);
    }

    /**
     * byte 4,+2
     */
    public int minVersionToExtract() {
        return readUnsignedInt16LittleEndian(data, 4);
    }

    /**
     * byte 6,+2
     */
    public int generalPurposeBitFlag() {
        return readUnsignedInt16LittleEndian(data, 6);
    }

    /**
     * byte 8,+2
     */
    public int compressionMethod() {
        return readUnsignedInt16LittleEndian(data, 8);
    }

    /**
     * byte 10,+2
     */
    public int lastModFileTime() {
        return readUnsignedInt16LittleEndian(data, 10);
    }

    /**
     * byte 12,+2
     */
    public int lastModFileDate() {
        return readUnsignedInt16LittleEndian(data, 12);
    }

    /**
     * byte 14,+4
     */
    public long crc32() {
        return readUnsignedInt32LittleEndian(data, 14);
    }

    /**
     * byte 18,+4，zip64 时为 0xFFFFFFFF
     */
    public long compressedSize() {
        return readUnsignedInt32LittleEndian(data, 18);
    }

    /**
     * byte 22,+4，zip64 时为 0xFFFFFFFF
     */
    public long uncompressedSize() {
        return readUnsignedInt32LittleEndian(data, 22);
    }

    /**
     * byte 26,+2
     */
    public int fileNameLength() {
        return readUnsignedInt16LittleEndian(data, 26);
    }

    /**
     * byte 28,+2
     */
    public int extraFieldLength() {
        return readUnsignedInt16LittleEndian(data, 28);
    }

    /**
     * byte 30,+n
     */
    public byte[] fileName() {
        int start = 30;
        return Arrays.copyOfRange(data, start, start + fileNameLength());
    }

    /**
     * file name 之后
     */
    public byte[] extraField() {
        int start = 30 + fileNameLength();
        return Arrays.copyOfRange(data, start, start + extraFieldLength());
    }

    public long uncompressedSize64() {
        return zip64ExtendedInformation()[0];
    }

    public long compressedSize64() {
        return zip64ExtendedInformation()[1];
    }

    public long actualCompressedSize() {
        long n = compressedSize();
        return n == 0xFFFFFFFFL ? compressedSize64() : n;
    }

    public long actualUncompressedSize() {
        long n = uncompressedSize();
        return n == 0xFFFFFFFFL ? uncompressedSize64() : n;
    }

    /**
     * return [uncompressed size, compressed size]
     * -1 for non-exists
     */
    private long[] zip64ExtendedInformation() {
        long[] values = {-1, -1};
        ExtraEntry extraEntry = findExtraEntryById(0x0001);
        if (extraEntry != null) {
            int fieldStart = extraEntry.start;
            if (uncompressedSize() == 0xFFFFFFFFL && fieldStart + 8 <= extraEntry.end) {
                values[0] = readUnsignedInt63LittleEndian(data, fieldStart);
                fieldStart += 8;
            }
            if (compressedSize() == 0xFFFFFFFFL && fieldStart + 8 <= extraEntry.end) {
                values[1] = readUnsignedInt63LittleEndian(data, fieldStart);
            }
        }
        return values;
    }

    private ExtraEntry findExtraEntryById(int id) {
        int start = 30 + fileNameLength();
        int end = start + extraFieldLength();
        while (start + 4 <= end) {
            int headerId = readUnsignedInt16LittleEndian(data, start);
            int length = readUnsignedInt16LittleEndian(data, start + 2);
            if (start + 4 + length > end) {
                break;
            }
            if (headerId == id) {
                return new ExtraEntry(id, start + 4, start + 4 + length);
            }
            start += 4 + length;
        }
        return null;
    }

    private static class ExtraEntry {
        int id;
        int start;
        int end;

        public ExtraEntry(int id, int start, int end) {
            this.id = id;
            this.start = start;
            this.end = end;
        }
    }
}
