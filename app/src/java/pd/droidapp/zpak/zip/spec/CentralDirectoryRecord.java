package pd.droidapp.zpak.zip.spec;

import java.util.Arrays;

import static pd.droidapp.fmgr.fileheader.BytesReadUtil.bytesStartsWith;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt16LittleEndian;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt32LittleEndian;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt63LittleEndian;

public final class CentralDirectoryRecord {

    // required
    public static final int[] SIGNATURE = new int[] {'P', 'K', 0x01, 0x02};

    public static boolean validate(byte[] a, int i) {
        if (a == null || i < 0 || i + 46 > a.length
                || !bytesStartsWith(a, i, SIGNATURE)) {
            return false;
        }
        return i + totalLength(a, i) <= a.length;
    }

    public static long totalLength(byte[] a, int i) {
        return 46 + readUnsignedInt16LittleEndian(a, i + 28)
                + readUnsignedInt16LittleEndian(a, i + 30)
                + readUnsignedInt16LittleEndian(a, i + 32);
    }

    public final long offset;

    public final byte[] data;

    public CentralDirectoryRecord(long offset, byte[] data) {
        this.offset = offset;
        this.data = data;
    }

    public long totalLength() {
        return totalLength(data, 0);
    }

    /**
     * byte 4,+2
     */
    public int versionCreated() {
        return readUnsignedInt16LittleEndian(data, 4);
    }

    /**
     * byte 6,+2
     */
    public int minVersionToExtract() {
        return readUnsignedInt16LittleEndian(data, 6);
    }

    /**
     * byte 8,+2
     */
    public int generalPurposeBitFlag() {
        return readUnsignedInt16LittleEndian(data, 8);
    }

    /**
     * byte 10,+2
     */
    public int compressionMethod() {
        return readUnsignedInt16LittleEndian(data, 10);
    }

    /**
     * byte 12,+2
     */
    public int lastModFileTime() {
        return readUnsignedInt16LittleEndian(data, 12);
    }

    /**
     * byte 14,+2
     */
    public int lastModFileDate() {
        return readUnsignedInt16LittleEndian(data, 14);
    }

    /**
     * byte 16,+4
     */
    public long crc32() {
        return readUnsignedInt32LittleEndian(data, 16);
    }

    /**
     * byte 20,+4，zip64 时为 0xFFFFFFFF
     */
    public long compressedSize() {
        return readUnsignedInt32LittleEndian(data, 20);
    }

    /**
     * byte 24,+4，zip64 时为 0xFFFFFFFF
     */
    public long uncompressedSize() {
        return readUnsignedInt32LittleEndian(data, 24);
    }

    /**
     * byte 28,+2
     */
    public int fileNameLength() {
        return readUnsignedInt16LittleEndian(data, 28);
    }

    /**
     * byte 30,+2
     */
    public int extraFieldLength() {
        return readUnsignedInt16LittleEndian(data, 30);
    }

    /**
     * byte 32,+2
     */
    public int fileCommentLength() {
        return readUnsignedInt16LittleEndian(data, 32);
    }

    /**
     * byte 34,+2，zip64 时为 0xFFFF
     */
    public int localFileHeaderDiskNumber() {
        return readUnsignedInt16LittleEndian(data, 34);
    }

    /**
     * byte 36,+2
     */
    public int internalFileAttributes() {
        return readUnsignedInt16LittleEndian(data, 36);
    }

    /**
     * byte 38,+4
     */
    public long externalFileAttributes() {
        return readUnsignedInt32LittleEndian(data, 38);
    }

    /**
     * byte 42,+4，zip64 时为 0xFFFFFFFF
     */
    public long localFileHeaderDiskOffset() {
        return readUnsignedInt32LittleEndian(data, 42);
    }

    /**
     * byte 46,+n
     */
    public byte[] fileName() {
        int start = 46;
        return Arrays.copyOfRange(data, start, start + fileNameLength());
    }

    /**
     * file name 之后
     */
    public byte[] extraField() {
        int start = 46 + fileNameLength();
        return Arrays.copyOfRange(data, start, start + extraFieldLength());
    }

    /**
     * extra field 之后
     */
    public byte[] fileComment() {
        int start = 46 + fileNameLength() + extraFieldLength();
        return Arrays.copyOfRange(data, start, start + fileCommentLength());
    }

    public long uncompressedSize64() {
        return zip64ExtendedInformation()[0];
    }

    public long compressedSize64() {
        return zip64ExtendedInformation()[1];
    }

    public long localFileHeaderDiskOffset64() {
        return zip64ExtendedInformation()[2];
    }

    public int localFileHeaderDiskNumber64() {
        return (int) zip64ExtendedInformation()[3];
    }

    public long actualUncompressedSize() {
        long n = uncompressedSize();
        if (n == 0xFFFFFFFFL) {
            return uncompressedSize64();
        }
        return n;
    }

    public long actualCompressedSize() {
        long n = compressedSize();
        if (n == 0xFFFFFFFFL) {
            return compressedSize64();
        }
        return n;
    }

    public long actualLocalFileHeaderDiskOffset() {
        long n = localFileHeaderDiskOffset();
        if (n == 0xFFFFFFFFL) {
            return localFileHeaderDiskOffset64();
        }
        return n;
    }

    public long actualLocalFileHeaderDiskNumber() {
        long n = localFileHeaderDiskNumber();
        if (n == 0xFFFF) {
            return localFileHeaderDiskNumber64();
        }
        return n;
    }

    /**
     * return [uncompressed size, compressed size, local header offset, LFH disk number]
     * -1 for non-exists
     */
    private long[] zip64ExtendedInformation() {
        long[] values = {-1, -1, -1, -1};
        ExtraEntry extraEntry = findExtraEntryById(0x0001);
        if (extraEntry != null) {
            int fieldStart = extraEntry.start;
            if (uncompressedSize() == 0xFFFFFFFFL && fieldStart + 8 <= extraEntry.end) {
                values[0] = readUnsignedInt63LittleEndian(data, fieldStart);
                fieldStart += 8;
            }
            if (compressedSize() == 0xFFFFFFFFL && fieldStart + 8 <= extraEntry.end) {
                values[1] = readUnsignedInt63LittleEndian(data, fieldStart);
                fieldStart += 8;
            }
            if (localFileHeaderDiskOffset() == 0xFFFFFFFFL && fieldStart + 8 <= extraEntry.end) {
                values[2] = readUnsignedInt63LittleEndian(data, fieldStart);
                fieldStart += 8;
            }
            if (localFileHeaderDiskNumber() == 0xFFFF && fieldStart + 4 <= extraEntry.end) {
                values[3] = readUnsignedInt32LittleEndian(data, fieldStart);
            }
        }
        return values;
    }

    /**
     * AES extra field 0x9901 的 strength；1/2/3 对应 128/192/256，0 表示不存在或非法
     */
    public int aesStrength() {
        ExtraEntry extraEntry = findExtraEntryById(0x9901);
        if (extraEntry != null) {
            if (extraEntry.end - extraEntry.start >= 7) {
                return data[extraEntry.start + 4] & 0xFF;
            }
        }
        return 0;
    }

    private ExtraEntry findExtraEntryById(int id) {
        int start = 46 + fileNameLength();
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
