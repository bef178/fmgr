package pd.droidapp.zpak.zip;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import pd.droidapp.zpak.zip.ZipEntry.EncryptionType;
import pd.droidapp.zpak.zip.spec.CentralDirectoryRecord;
import pd.droidapp.zpak.zip.spec.LocalFileRecord;
import pd.util.InputStreamExtension;

public final class ZipArchive {

    private static final long MAX_CACHED_COMPRESSED_DATA = 4 * 1024 * 1024;

    public final String path;
    public final ZipHeader zipHeader;
    private final List<ZipEntry> cdrEntries;

    public ZipArchive(String path, ZipHeader zipHeader, List<ZipEntry> cdrEntries) {
        this.path = path;
        this.zipHeader = zipHeader;
        this.cdrEntries = cdrEntries;
    }

    public boolean isEncrypted() {
        for (ZipEntry entry : cdrEntries) {
            if (entry.isEncrypted()) {
                return true;
            }
        }
        return false;
    }

    public Set<EncryptionType> getEncryptionTypes() {
        Set<EncryptionType> encryptionTypes = EnumSet.noneOf(EncryptionType.class);
        for (ZipEntry entry : cdrEntries) {
            EncryptionType type = entry.getEncryptionType();
            if (type != EncryptionType.NONE) {
                encryptionTypes.add(type);
            }
        }
        return encryptionTypes;
    }

    public List<ZipEntry> getEntries() {
        return Collections.unmodifiableList(cdrEntries);
    }

    private int indexOf(String entryPath) {
        for (int i = cdrEntries.size() - 1; i >= 0; i--) {
            if (cdrEntries.get(i).getPath().equals(entryPath)) {
                return i;
            }
        }
        return -1;
    }

    int indexOf(ZipEntry entry) {
        for (int i = 0; i < cdrEntries.size(); i++) {
            if (cdrEntries.get(i) == entry) {
                return i;
            }
        }
        return -1;
    }

    CentralDirectoryRecord getCentralDirectoryRecord(ZipEntry zipEntry) {
        int index = indexOf(zipEntry);
        if (index < 0) {
            return null;
        }
        return zipHeader.centralDirectoryRecords.get(index);
    }

    LocalFileRecord getLocalFileRecord(ZipEntry zipEntry) {
        int index = indexOf(zipEntry);
        if (index < 0) {
            return null;
        }
        return getLocalFileRecord(index);
    }

    private LocalFileRecord getLocalFileRecord(int index) {
        if (zipHeader.localFileRecords == null || index < 0 || index >= zipHeader.localFileRecords.size()) {
            return null;
        }
        LocalFileRecord lfr = zipHeader.localFileRecords.get(index);
        if (lfr == null) {
            if (!new ZipParser(path).parseLocalFile(zipHeader)) {
                return null;
            }
            if (zipHeader.localFileRecords == null || index >= zipHeader.localFileRecords.size()) {
                return null;
            }
            lfr = zipHeader.localFileRecords.get(index);
        }
        return lfr;
    }

    public ZipEntry stat(String entryPath) {
        if (entryPath != null) {
            int i = indexOf(entryPath);
            if (i >= 0) {
                return cdrEntries.get(i);
            }
        }
        return null;
    }

    public boolean exists(String entryPath) {
        return stat(entryPath) != null;
    }

    public boolean isDirectory(String entryPath) {
        ZipEntry entry = stat(entryPath);
        return entry != null && entry.isDirectory();
    }

    public boolean isEncrypted(String entryPath) {
        ZipEntry entry = stat(entryPath);
        return entry != null && entry.isEncrypted();
    }

    InputStream openCompressedData(ZipEntry entry) throws IOException {
        return openCompressedData(entry, 0, entry.getCompressedSize());
    }

    InputStream openCompressedData(ZipEntry entry, long start, long end) throws IOException {
        int index = indexOf(entry);
        if (index < 0) {
            throw new IOException("E: entry not found in archive");
        }

        long compressedSize = entry.getCompressedSize();
        if (start < 0 || end < start || end > compressedSize) {
            throw new IOException("E: invalid compressed data range");
        }

        LocalFileRecord lfr = getLocalFileRecord(index);
        if (lfr == null) {
            throw new IOException("E: local file record not available");
        }

        long compressedDataOffset = lfr.compressedDataOffset();
        if (compressedDataOffset < 0) {
            throw new IOException("E: invalid compressed data");
        }

        if (compressedSize <= MAX_CACHED_COMPRESSED_DATA) {
            synchronized (lfr) {
                byte[] data = lfr.compressedData;
                if (data == null) {
                    try (InputStream input = FileRangeInputStream.open(path,
                            compressedDataOffset, compressedDataOffset + compressedSize)) {
                        data = InputStreamExtension.read(input, (int) compressedSize);
                    }
                    if (data.length != compressedSize) {
                        throw new IOException("E: invalid compressed data");
                    }
                    lfr.compressedData = data;
                }
                return new ByteArrayInputStream(data, (int) start, (int) (end - start));
            }
        }

        return FileRangeInputStream.open(path, compressedDataOffset + start, compressedDataOffset + end);
    }

    public boolean canOpenEntry(ZipEntry entry) {
        if (entry == null || entry.isDirectory()) {
            return false;
        }

        switch (entry.getEncryptionType()) {
            case NONE:
                return UnencryptedDecoder.isSupported(entry);
            case ZIP_CRYPTO:
                return ZipCryptoDecoder.isSupported(entry);
            case AES_128:
            case AES_192:
            case AES_256:
                return WinZipAesDecoder.isSupported(this, entry);
            default:
                return false;
        }
    }

    public InputStream openEntry(ZipEntry entry, String password) throws IOException {
        if (entry == null) {
            throw new IOException("E: entry is null");
        }
        switch (entry.getEncryptionType()) {
            case NONE:
                return new UnencryptedDecoder(this).open(entry);
            case ZIP_CRYPTO:
                return new ZipCryptoDecoder(this).open(entry, password);
            case AES_128:
            case AES_192:
            case AES_256:
                return new WinZipAesDecoder(this).open(entry, password);
            default:
                throw new IOException("E: unsupported encryption");
        }
    }

    public boolean verifyEntry(ZipEntry entry, String password) {
        if (entry == null || entry.isDirectory()) {
            return false;
        }
        switch (entry.getEncryptionType()) {
            case NONE:
            case ZIP_CRYPTO:
                try (InputStream input = openEntry(entry, password)) {
                    InputStreamExtension.consumeAll(input);
                    return true;
                } catch (IOException | RuntimeException ignored) {
                    return false;
                }
            case AES_128:
            case AES_192:
            case AES_256:
                return new WinZipAesDecoder(this).verify(entry, password);
            default:
                return false;
        }
    }

    /**
     * Returns up to `maxBytes` bytes of the decompressed content, or `null` if encrypted,
     * decompression failed, metadata is invalid or `maxBytes` is not positive
     */
    public byte[] readEntry(String entryPath, int maxBytes) {
        if (maxBytes <= 0) {
            return null;
        }

        ZipEntry entry = stat(entryPath);
        if (entry == null || entry.isDirectory() || entry.isEncrypted()) {
            return null;
        }

        long uncompressedSize = entry.getUncompressedSize();
        if (uncompressedSize < 0 || uncompressedSize > Integer.MAX_VALUE) {
            return null;
        }

        int contentLength = (int) Math.min(uncompressedSize, maxBytes);
        try (InputStream plain = openEntry(entry, null)) {
            byte[] content = InputStreamExtension.read(plain, contentLength);
            if (content.length != contentLength) {
                return null;
            }
            InputStreamExtension.consumeAll(plain);
            return content;
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }
}
