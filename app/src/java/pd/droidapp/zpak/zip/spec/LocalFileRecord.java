package pd.droidapp.zpak.zip.spec;

public final class LocalFileRecord {

    public final LocalFileHeader lfh;

    public final EncryptionHeader encryptionHeader;

    public final byte[] compressedData;

    public final DataDescriptor dataDescriptor;

    public LocalFileRecord(LocalFileHeader lfh, EncryptionHeader encryptionHeader, byte[] compressedData, DataDescriptor dataDescriptor) {
        this.lfh = lfh;
        this.encryptionHeader = encryptionHeader;
        this.compressedData = compressedData;
        this.dataDescriptor = dataDescriptor;
    }

    public long compressedDataOffset() {
        if (lfh == null) {
            return -1;
        }
        long offset = lfh.offset + lfh.totalLength();
        if ((lfh.generalPurposeBitFlag() & 0x0001) == 0) {
            return offset;
        }
        if (encryptionHeader != null) {
            return offset + encryptionHeader.totalLength();
        }
        return -1;
    }
}
