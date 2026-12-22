package pd.droidapp.zpak.zip;

public final class ZipEntry {

    private final String path;
    private final boolean isDirectory;
    private final long uncompressedSize;
    private final long compressedSize;
    private final CompressionType compressionType;
    private final EncryptionType encryptionType;
    private final long modifiedAt;
    private String password;

    public ZipEntry(String path, boolean isDirectory, long uncompressedSize, long compressedSize,
            CompressionType compressionType, EncryptionType encryptionType, long modifiedAt) {
        this.path = path;
        this.isDirectory = isDirectory;
        this.uncompressedSize = uncompressedSize;
        this.compressedSize = compressedSize;
        this.compressionType = compressionType;
        this.encryptionType = encryptionType;
        this.modifiedAt = modifiedAt;
    }

    public String getPath() {
        return path;
    }

    public boolean isDirectory() {
        return isDirectory;
    }

    public long getUncompressedSize() {
        return uncompressedSize;
    }

    public long getCompressedSize() {
        return compressedSize;
    }

    public CompressionType getCompressionType() {
        return compressionType;
    }

    public long getModifiedAt() {
        return modifiedAt;
    }

    public EncryptionType getEncryptionType() {
        return encryptionType;
    }

    public boolean isEncrypted() {
        return encryptionType != EncryptionType.NONE;
    }

    public enum CompressionType {
        STORED,
        DEFLATED,
        UNKNOWN,
    }

    public enum EncryptionType {
        NONE,
        ZIP_CRYPTO,
        AES_128,
        AES_192,
        AES_256,
        STRONG_ENCRYPTION,
        UNKNOWN,
    }
}
