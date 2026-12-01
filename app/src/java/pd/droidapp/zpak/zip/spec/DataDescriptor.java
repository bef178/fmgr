package pd.droidapp.zpak.zip.spec;

import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt32LittleEndian;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt63LittleEndian;

/**
 * 当 LFH.generalPurposeBitFlag bit-3 设为 1 时才有此结构
 * 常见于流式打包，生成 LFH 时文件大小和校验值未知，压缩完后补写于此
 */
public final class DataDescriptor {

    // optional
    public static final int[] SIGNATURE = new int[] {'P', 'K', 0x07, 0x08};

    public final boolean signatureSpecified;

    public final byte[] data;

    public DataDescriptor(boolean signatureSpecified, byte[] data) {
        this.signatureSpecified = signatureSpecified;
        this.data = data;
    }

    public long crc32() {
        return readUnsignedInt32LittleEndian(data, 0);
    }

    public long compressedSize() {
        return data.length == 20
                ? readUnsignedInt63LittleEndian(data, 4)
                : readUnsignedInt32LittleEndian(data, 4);
    }

    public long uncompressedSize() {
        return data.length == 20
                ? readUnsignedInt63LittleEndian(data, 12)
                : readUnsignedInt32LittleEndian(data, 8);
    }
}
