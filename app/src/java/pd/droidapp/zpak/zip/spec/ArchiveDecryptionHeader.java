package pd.droidapp.zpak.zip.spec;

public final class ArchiveDecryptionHeader {

    // byte [0,2)
    public final int ivLength;

    // initialization vector
    // byte [2,2+ivLength)
    public final byte[] iv;

    // byte [2+ivLength,6+ivLength)
    public final long dataLength;

    // byte [6+ivLength,6+ivLength+dataLength)
    public final byte[] data;

    public ArchiveDecryptionHeader(int ivLength, byte[] iv, long dataLength, byte[] data) {
        this.ivLength = ivLength;
        this.iv = iv;
        this.dataLength = dataLength;
        this.data = data;
    }
}
