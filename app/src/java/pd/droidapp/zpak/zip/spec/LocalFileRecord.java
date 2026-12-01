package pd.droidapp.zpak.zip.spec;

public final class LocalFileRecord {

    public final LocalFileHeader localFileHeader;

    public final EncryptionHeader encryptionHeader;

    public final byte[] compressedData;

    public final DataDescriptor dataDescriptor;

    public LocalFileRecord(LocalFileHeader localFileHeader, EncryptionHeader encryptionHeader, byte[] compressedData, DataDescriptor dataDescriptor) {
        this.localFileHeader = localFileHeader;
        this.encryptionHeader = encryptionHeader;
        this.compressedData = compressedData;
        this.dataDescriptor = dataDescriptor;
    }
}
