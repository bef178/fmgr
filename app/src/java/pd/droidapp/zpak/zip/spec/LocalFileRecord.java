package pd.droidapp.zpak.zip.spec;

public final class LocalFileRecord {

    public final LocalFileHeader lfh;

    /**
     * 未加密时，此即为压缩数据
     * ZipCrypto时，前 12 字节为 EncryptionHeader，后为密文
     * WinAES 时，先 salt，后接 2 字节的 verifier，再密文，最后是 10 字节的 auth code
     */
    public final byte[] compressedData;

    public final DataDescriptor dataDescriptor;

    public LocalFileRecord(LocalFileHeader lfh, byte[] compressedData, DataDescriptor dataDescriptor) {
        this.lfh = lfh;
        this.compressedData = compressedData;
        this.dataDescriptor = dataDescriptor;
    }

    public long compressedDataOffset() {
        if (lfh == null) {
            return -1;
        }
        return lfh.offset + lfh.totalLength();
    }
}
