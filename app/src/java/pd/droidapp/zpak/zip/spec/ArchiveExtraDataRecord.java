package pd.droidapp.zpak.zip.spec;

// archive extra data record
public final class ArchiveExtraDataRecord {

    // byte [0,3]
    public static final int[] SIGNATURE = new int[] {'P', 'K', 6, 8};

    public final byte[] data;

    public ArchiveExtraDataRecord(byte[] data) {
        this.data = data;
    }
}
