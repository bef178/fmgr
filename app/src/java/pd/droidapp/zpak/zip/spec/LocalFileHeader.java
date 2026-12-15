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

    private Zip64Extra zip64Extra() {
        Extra extra = findExtraById(0x0001);
        if (extra == null) {
            return null;
        }
        return new Zip64Extra(extra, this);
    }

    public long zip64UncompressedSize() {
        Zip64Extra extra = zip64Extra();
        return extra != null ? extra.uncompressedSize : -1;
    }

    public long zip64CompressedSize() {
        Zip64Extra extra = zip64Extra();
        return extra != null ? extra.compressedSize : -1;
    }

    private Extra findExtraById(int id) {
        int i = 30 + fileNameLength();
        int j = i + extraFieldLength();
        while (i + 4 <= j) {
            int type = readUnsignedInt16LittleEndian(data, i);
            int length = readUnsignedInt16LittleEndian(data, i + 2);
            if (i + 4 + length > j) {
                break;
            }
            if (type == id) {
                return new Extra(i, type, length);
            }
            i += 4 + length;
        }
        return null;
    }

    private static class Extra {

        /**
         * 相对于 LFH 的偏移
         */
        final long headerStart;

        /**
         * byte ?,+2
         */
        final int headerId;

        /**
         * byte ?+2,+2
         */
        final int dataSize;

        /**
         * byte ?+4,+n
         * place-holder
         * final byte[] data = null;
         */

        public Extra(long headerStart, int headerId, int dataSize) {
            this.headerStart = headerStart;
            this.headerId = headerId;
            this.dataSize = dataSize;
        }
    }

    public static final class Zip64Extra {

        public final long uncompressedSize;
        public final long compressedSize;

        Zip64Extra(Extra extra, LocalFileHeader lfh) {
            int i = (int) extra.headerStart + 4;
            int dataEnd = i + extra.dataSize;

            long uncompressed = -1;
            if (lfh.uncompressedSize() == 0xFFFFFFFFL && i + 8 <= dataEnd) {
                uncompressed = readUnsignedInt63LittleEndian(lfh.data, i);
                i += 8;
            }
            long compressed = -1;
            if (lfh.compressedSize() == 0xFFFFFFFFL && i + 8 <= dataEnd) {
                compressed = readUnsignedInt63LittleEndian(lfh.data, i);
            }

            uncompressedSize = uncompressed;
            compressedSize = compressed;
        }
    }
}
