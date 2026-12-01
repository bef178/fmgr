package pd.droidapp.zpak.zip.spec;

public final class ArchiveExtraDataRecord {

    // byte [0,4)
    public static final int[] SIGNATURE = new int[] {'P', 'K', 6, 8};

    // byte [4,8)
    public final long dataLength;

    public final byte[] data;

    public ArchiveExtraDataRecord(byte[] data) {
        this.dataLength = data.length;
        this.data = data;
    }
}
