package pd.droidapp.zpak.zip.spec;

// central directory digital signature
public final class DigitalSignature {

    // byte [0,3]
    public static final int[] SIGNATURE = new int[] {'P', 'K', 5, 5};

    public final byte[] data;

    public DigitalSignature(byte[] data) {
        this.data = data;
    }
}
