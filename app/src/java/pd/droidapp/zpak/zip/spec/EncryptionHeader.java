package pd.droidapp.zpak.zip.spec;

/**
 * EncryptionHeader next to LFH for ZipCrypto(12 bytes) or AES
 */
public final class EncryptionHeader {

    public final long offset;

    public final byte[] data;

    public EncryptionHeader(long offset, byte[] data) {
        this.offset = offset;
        this.data = data;
    }

    public int totalLength() {
        return data.length;
    }
}
