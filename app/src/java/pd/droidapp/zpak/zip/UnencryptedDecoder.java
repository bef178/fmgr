package pd.droidapp.zpak.zip;

import java.io.IOException;
import java.io.InputStream;

import pd.droidapp.zpak.zip.ZipEntry.CompressionType;
import pd.droidapp.zpak.zip.ZipEntry.EncryptionType;
import pd.droidapp.zpak.zip.spec.CentralDirectoryRecord;

final class UnencryptedDecoder {

    static boolean isSupported(ZipEntry zipEntry) {
        if (zipEntry == null || zipEntry.isDirectory()
                || zipEntry.getEncryptionType() != EncryptionType.NONE) {
            return false;
        }
        CompressionType type = zipEntry.getCompressionType();
        return type == CompressionType.STORED || type == CompressionType.DEFLATED;
    }

    private final ZipArchive zipArchive;

    public UnencryptedDecoder(ZipArchive zipArchive) {
        this.zipArchive = zipArchive;
    }

    InputStream open(ZipEntry zipEntry) throws IOException {
        if (zipEntry == null || zipEntry.isDirectory()) {
            throw new IOException("E: entry not a file");
        }

        if (zipEntry.isEncrypted()) {
            throw new IOException("E: entry encrypted");
        }

        CentralDirectoryRecord cdr = zipArchive.getCentralDirectoryRecord(zipEntry);
        if (cdr == null) {
            throw new IOException("E: entry not found in archive");
        }

        long crcValue = cdr.crc32();
        InputStream raw = zipArchive.openCompressedData(zipEntry);
        try {
            switch (zipEntry.getCompressionType()) {
                case STORED:
                    return new Crc32InputStream(raw, crcValue);
                case DEFLATED:
                    return new Crc32InputStream(new DeflateDecompressingInputStream(raw), crcValue);
                default:
                    throw new IOException("E: unsupported compression method");
            }
        } catch (IOException | RuntimeException e) {
            raw.close();
            throw e;
        }
    }
}
