package pd.droidapp.zpak.zip.spec;

import static pd.droidapp.fmgr.fileheader.BytesReadUtil.bytesStartsWith;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt32LittleEndian;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt63LittleEndian;

/**
 * 当 LFH.generalPurposeBitFlag bit-3 设为 1 时才有此结构
 * 常见于流式压缩，生成 LFH 时文件大小和校验值未知，压缩完后补写于此
 */
public final class DataDescriptor {

    // optional
    public static final int[] SIGNATURE = new int[] {'P', 'K', 0x07, 0x08};

    public final long offset;

    public final byte[] data;

    public DataDescriptor(long offset, byte[] data) {
        this.offset = offset;
        this.data = data;
    }

    public int totalLength() {
        return data.length;
    }

    public boolean signatureSpecified() {
        return data.length >= 4 && bytesStartsWith(data, 0, SIGNATURE);
    }

    public boolean isZip64() {
        return data.length == 20 || data.length == 24;
    }

    public long crc32() {
        return readUnsignedInt32LittleEndian(data, signatureSpecified() ? 4 : 0);
    }

    public long compressedSize() {
        int offset = signatureSpecified() ? 8 : 4;
        return isZip64()
                ? readUnsignedInt63LittleEndian(data, offset)
                : readUnsignedInt32LittleEndian(data, offset);
    }

    public long uncompressedSize() {
        int offset = isZip64()
                ? signatureSpecified() ? 16 : 12
                : signatureSpecified() ? 12 : 8;
        return isZip64()
                ? readUnsignedInt63LittleEndian(data, offset)
                : readUnsignedInt32LittleEndian(data, offset);
    }
}
