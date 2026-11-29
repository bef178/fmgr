package pd.droidapp.zpak.zip.spec;

// 中央目录加密时的归档解密头；没有签名
public final class ArchiveDecryptionHeader {

    public final byte[] data;

    public ArchiveDecryptionHeader(byte[] data) {
        this.data = data;
    }
}
