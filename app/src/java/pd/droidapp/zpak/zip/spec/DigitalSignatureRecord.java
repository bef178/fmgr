package pd.droidapp.zpak.zip.spec;

import java.util.Arrays;

import static pd.droidapp.fmgr.fileheader.BytesReadUtil.bytesStartsWith;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt16LittleEndian;

/**
 * 对 CD 区域签名，以验证目录结构完整性与真实性
 * 几乎已被弃用。现代 ZIP 解析器通常会识别并跳过该字段
 */
public final class DigitalSignatureRecord {

    // required
    public static final int[] SIGNATURE = new int[] {'P', 'K', 0x05, 0x05};

    public static boolean validate(byte[] a, int i) {
        if (a == null || i < 0 || i + 6 > a.length
                || !bytesStartsWith(a, i, SIGNATURE)) {
            return false;
        }
        return i + totalLength(a, i) <= a.length;
    }

    public static long totalLength(byte[] a, int i) {
        return 6 + readUnsignedInt16LittleEndian(a, i + 4);
    }

    /**
     * 将 zip 视为单一的 byte[] 时，此为记录起始偏移
     */
    public final long offset;

    public final byte[] data;

    public DigitalSignatureRecord(long offset, byte[] data) {
        this.offset = offset;
        this.data = data;
    }

    public long totalLength() {
        return totalLength(data, 0);
    }

    /**
     * byte 4,+2
     */
    public int signatureDataLength() {
        return readUnsignedInt16LittleEndian(data, 4);
    }

    /**
     * byte 6,+n
     */
    public byte[] signatureData() {
        return Arrays.copyOfRange(data, 6, data.length);
    }
}
