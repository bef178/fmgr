package pd.droidapp.zpak.zip.spec;

// central directory digital signature record
public final class DigitalSignatureRecord {

    // byte [0,3]
    public static final int[] SIGNATURE = new int[] {'P', 'K', 0x05, 0x05};

    // byte [4,5] data length
    public final int length;

    public final byte[] data;

    public DigitalSignatureRecord(byte[] data) {
        this.length = data.length;
        this.data = data;
    }
}
