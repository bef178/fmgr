package pd.droidapp.zpak.zip;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

import pd.droidapp.zpak.zip.ZipEntry.CompressionType;
import pd.droidapp.zpak.zip.ZipEntry.EncryptionType;
import pd.droidapp.zpak.zip.spec.CentralDirectoryRecord;
import pd.droidapp.zpak.zip.spec.LocalFileRecord;

import static pd.droidapp.fmgr.util.FileReadUtil.read;

public final class ZipArchive {

    private static final int COMPRESSED_CHUNK_SIZE = 64 * 1024;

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

        CompressionType compressionType = entry.getCompressionType();
        if (compressionType == CompressionType.UNKNOWN) {
            return null;
        }

        long uncompressedSize = entry.getUncompressedSize();
        if (uncompressedSize < 0 || uncompressedSize > Integer.MAX_VALUE) {
            return null;
        }

        long compressedSize = entry.getCompressedSize();
        if (compressedSize < 0 || compressedSize > Integer.MAX_VALUE) {
            return null;
        }

        int contentSize = (int) Math.min(uncompressedSize, maxBytes);
        try (RandomAccessFile file = new RandomAccessFile(path, "r")) {
            if (zipHeader.localFileRecords == null) {
                return null;
            }
            int index = indexOf(entryPath);
            if (index == -1) {
                return null;
            }
            LocalFileRecord lfr = zipHeader.localFileRecords.get(index);
            if (lfr == null) {
                CentralDirectoryRecord cdr = zipHeader.centralDirectoryRecords.get(index);
                lfr = new ZipParser(path).loadLocalFileRecord(file, cdr, zipHeader.actualEocdDiskNumber());
                zipHeader.localFileRecords.set(index, lfr);
            }
            long compressedDataOffset = lfr.compressedDataOffset();
            if (compressedDataOffset < 0) {
                return null;
            }

            if (compressionType == CompressionType.STORED) {
                int storedSize = (int) Math.min(compressedSize, contentSize);
                return read(file, compressedDataOffset, storedSize);
            }

            byte[] content = new byte[contentSize];
            Inflater inflater = new Inflater(true);
            try {
                int filled = 0;
                long offset = compressedDataOffset;
                long remaining = compressedSize;
                while (filled < content.length && remaining > 0) {
                    int n = (int) Math.min(COMPRESSED_CHUNK_SIZE, remaining);
                    byte[] chunk = read(file, offset, n);
                    offset += n;
                    remaining -= n;
                    inflater.setInput(chunk);
                    while (filled < content.length) {
                        int produced = inflater.inflate(
                                content, filled, content.length - filled);
                        if (produced <= 0) {
                            break;
                        }
                        filled += produced;
                    }
                    if (inflater.finished()) {
                        break;
                    }
                    if (inflater.needsDictionary()) {
                        return null;
                    }
                }
                return filled == content.length ? content : null;
            } finally {
                inflater.end();
            }
        } catch (IOException | DataFormatException ignored) {
            return null;
        }
    }
}
