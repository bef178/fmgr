package pd.droidapp.zpak.zip;

import java.io.IOException;
import java.io.InputStream;

import pd.droidapp.zpak.zip.ZipEntry.CompressionType;
import pd.droidapp.zpak.zip.ZipEntry.EncryptionType;
import pd.droidapp.zpak.zip.spec.CentralDirectoryRecord;
import pd.util.InputStreamExtension;

final class ZipCryptoDecoder {

    static boolean isSupported(ZipEntry zipEntry) {
        if (zipEntry == null || zipEntry.isDirectory()
                || zipEntry.getEncryptionType() != EncryptionType.ZIP_CRYPTO) {
            return false;
        }
        CompressionType type = zipEntry.getCompressionType();
        return type == CompressionType.STORED || type == CompressionType.DEFLATED;
    }

    private final ZipArchive zipArchive;

    public ZipCryptoDecoder(ZipArchive zipArchive) {
        this.zipArchive = zipArchive;
    }

    InputStream open(ZipEntry zipEntry, String password) throws IOException {
        if (zipEntry == null || zipEntry.isDirectory()) {
            throw new IOException("E: entry not a file");
        }

        if (zipEntry.getEncryptionType() != EncryptionType.ZIP_CRYPTO) {
            throw new IOException("E: entry not encrypted with ZipCrypto");
        }

        if (password == null) {
            throw new IOException("E: null password");
        }

        if (password.isEmpty()) {
            throw new IOException("E: empty password");
        }

        CentralDirectoryRecord cdr = zipArchive.getCentralDirectoryRecord(zipEntry);
        if (cdr == null) {
            throw new IOException("E: entry not found in archive");
        }

        int fastCheckByte = (cdr.generalPurposeBitFlag() & 0x0008) == 0
                ? (int) ((cdr.crc32() >>> 24) & 0xFF)
                : (cdr.lastModFileTime() >>> 8) & 0xFF;

        InputStream raw = zipArchive.openCompressedData(zipEntry);
        try {
            ZipCryptoDecryptingInputStream decrypted = new ZipCryptoDecryptingInputStream(raw, password);
            byte[] header = InputStreamExtension.read(decrypted, 12);
            if (header.length != 12 || (header[11] & 0xFF) != fastCheckByte) {
                // true negative
                throw new IOException("E: incorrect password");
            }

            long crcValue = cdr.crc32();
            switch (zipEntry.getCompressionType()) {
                case STORED:
                    return new Crc32InputStream(decrypted, crcValue);
                case DEFLATED:
                    return new Crc32InputStream(new DeflateDecompressingInputStream(decrypted), crcValue);
                default:
                    throw new IOException("E: unsupported compression method");
            }
        } catch (IOException | RuntimeException e) {
            raw.close();
            throw e;
        }
    }
}
