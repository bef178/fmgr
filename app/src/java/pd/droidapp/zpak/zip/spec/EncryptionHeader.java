package pd.droidapp.zpak.zip.spec;

/**
 * EncryptionHeader next to LFH for ZipCrypto(12 bytes) or AES
 */
public final class EncryptionHeader {

    public final byte[] data;

    public EncryptionHeader(byte[] data) {
        this.data = data;
    }
}
