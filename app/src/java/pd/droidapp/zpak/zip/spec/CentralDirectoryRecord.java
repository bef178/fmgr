package pd.droidapp.zpak.zip.spec;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;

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

    private Zip64Extra zip64Extra() {
        ExtraEntry extraEntry = findExtraEntryById(0x0001);
        if (extraEntry == null) {
            return null;
        }
        return new Zip64Extra(extraEntry, this);
    }

    public long zip64UncompressedSize() {
        Zip64Extra extra = zip64Extra();
        return extra != null ? extra.uncompressedSize : -1;
    }

    public long zip64CompressedSize() {
        Zip64Extra extra = zip64Extra();
        return extra != null ? extra.compressedSize : -1;
    }

    public long zip64LocalFileHeaderDiskOffset() {
        Zip64Extra extra = zip64Extra();
        return extra != null ? extra.lfhDiskOffset : -1;
    }

    public int zip64LocalFileHeaderDiskNumber() {
        Zip64Extra extra = zip64Extra();
        return extra != null ? (int) extra.lfhDiskNumber : -1;
    }

    public AesExtra aesExtra() {
        ExtraEntry extraEntry = findExtraEntryById(0x9901);
        if (extraEntry == null || extraEntry.dataSize != 7) {
            return null;
        }
        AesExtra aesExtra = new AesExtra(extraEntry, this);
        if (!Objects.equals(aesExtra.vendorId, "AE")) {
            return null;
        }
        return aesExtra;
    }

    /**
     * AES extra field 0x9901 的加密强度；1/2/3 对应 128/192/256，0 表示不存在或非法
     */
    public int aesEncryptionStrength() {
        AesExtra extra = aesExtra();
        return extra != null ? extra.encryptionStrength : 0;
    }

    /**
     * AES extra field 0x9901 的厂商版本（1=AE-1，2=AE-2）；-1 表示不存在或非法
     */
    public int aesVersion() {
        AesExtra extra = aesExtra();
        return extra != null ? extra.version : -1;
    }

    /**
     * AES extra field 0x9901 的实际压缩方法
     * 0 - store
     * 8 - deflate
     * 12 - bzip2
     * 14 - lzma
     * 93 - zstd
     * 95 - xz
     * -1 表示不存在或非法
     */
    public int aesCompressionMethod() {
        AesExtra extra = aesExtra();
        return extra != null ? extra.compressionMethod : -1;
    }

    private ExtraEntry findExtraEntryById(int id) {
        int i = 46 + fileNameLength();
        int j = i + extraFieldLength();
        while (i + 4 <= j) {
            int type = readUnsignedInt16LittleEndian(data, i);
            int length = readUnsignedInt16LittleEndian(data, i + 2);
            if (i + 4 + length > j) {
                break;
            }
            if (type == id) {
                return new ExtraEntry(i, type, length);
            }
            i += 4 + length;
        }
        return null;
    }

    private static class ExtraEntry {

        /**
         * 相对于 CDR 的偏移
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

        public ExtraEntry(long headerStart, int headerId, int dataSize) {
            this.headerStart = headerStart;
            this.headerId = headerId;
            this.dataSize = dataSize;
        }
    }

    public static final class Zip64Extra {

        public final long uncompressedSize;
        public final long compressedSize;
        public final long lfhDiskOffset;
        public final long lfhDiskNumber;

        Zip64Extra(ExtraEntry extraEntry, CentralDirectoryRecord cdr) {
            int i = (int) extraEntry.headerStart + 4;
            int dataEnd = i + extraEntry.dataSize;

            long uncompressed = -1;
            if (cdr.uncompressedSize() == 0xFFFFFFFFL && i + 8 <= dataEnd) {
                uncompressed = readUnsignedInt63LittleEndian(cdr.data, i);
                i += 8;
            }
            long compressed = -1;
            if (cdr.compressedSize() == 0xFFFFFFFFL && i + 8 <= dataEnd) {
                compressed = readUnsignedInt63LittleEndian(cdr.data, i);
                i += 8;
            }
            long localOffset = -1;
            if (cdr.localFileHeaderDiskOffset() == 0xFFFFFFFFL && i + 8 <= dataEnd) {
                localOffset = readUnsignedInt63LittleEndian(cdr.data, i);
                i += 8;
            }
            long disk = -1;
            if (cdr.localFileHeaderDiskNumber() == 0xFFFF && i + 4 <= dataEnd) {
                disk = readUnsignedInt32LittleEndian(cdr.data, i);
            }

            uncompressedSize = uncompressed;
            compressedSize = compressed;
            lfhDiskOffset = localOffset;
            lfhDiskNumber = disk;
        }
    }

    public static final class AesExtra {

        public final int version;
        public final String vendorId;
        public final int encryptionStrength;
        public final int compressionMethod;

        AesExtra(ExtraEntry extraEntry, CentralDirectoryRecord cdr) {
            int i = (int) extraEntry.headerStart + 4;
            version = readUnsignedInt16LittleEndian(cdr.data, i);
            vendorId = new String(cdr.data, i + 2, 2, StandardCharsets.US_ASCII);
            encryptionStrength = cdr.data[i + 4] & 0xFF;
            compressionMethod = readUnsignedInt16LittleEndian(cdr.data, i + 5);
        }
    }
}
