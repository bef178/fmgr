package pd.droidapp.zpak.zip;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;

import pd.droidapp.zpak.zip.ZipEntry.CompressionType;
import pd.droidapp.zpak.zip.ZipEntry.EncryptionType;
import pd.droidapp.zpak.zip.spec.ArchiveDecryptionHeader;
import pd.droidapp.zpak.zip.spec.ArchiveExtraDataRecord;
import pd.droidapp.zpak.zip.spec.CentralDirectoryRecord;
import pd.droidapp.zpak.zip.spec.DataDescriptor;
import pd.droidapp.zpak.zip.spec.DigitalSignatureRecord;
import pd.droidapp.zpak.zip.spec.EncryptionHeader;
import pd.droidapp.zpak.zip.spec.EndOfCentralDirectory;
import pd.droidapp.zpak.zip.spec.EndOfCentralDirectory64;
import pd.droidapp.zpak.zip.spec.EndOfCentralDirectory64Locator;
import pd.droidapp.zpak.zip.spec.LocalFileHeader;
import pd.droidapp.zpak.zip.spec.LocalFileRecord;
import pd.droidapp.zpak.zip.spec.SpanningMarker;

import static pd.droidapp.fmgr.fileheader.BytesReadUtil.bytesStartsWith;
import static pd.droidapp.fmgr.util.FileReadUtil.read;
import static pd.droidapp.fmgr.util.FileReadUtil.readHead;
import static pd.droidapp.fmgr.util.FileReadUtil.readTailAtMost;

public final class ZipParser {

    private static final int MAX_TAIL_LENGTH = 20 + 22 + 65535;
    private static final int MAX_EOCD64_EXTENSIBLE_DATA_LENGTH = 1024 * 1024;

    private final String path;

    public ZipParser(String path) {
        this.path = path;
    }

    public ZipArchive parse() {
        ZipHeader zipHeader = parseHeader();
        if (zipHeader == null) {
            return null;
        }
        return new ZipArchive(path, zipHeader, buildEntries(zipHeader));
    }

    private ZipHeader parseHeader() {
        ZipHeader outHeader = new ZipHeader();
        try (RandomAccessFile file = new RandomAccessFile(path, "r")) {
            long fileLength = file.length();

            if (!parseEocd(file, outHeader)) {
                return null;
            }

            byte[] head = readHead(file, 4);
            if (SpanningMarker.validate(head, 0)) {
                outHeader.spanningMarker = new SpanningMarker(head);
            }

            long eocdDiskNumber = outHeader.actualEocdDiskNumber();
            long cdDiskNumber = outHeader.eocd64 != null
                    ? outHeader.eocd64.centralDirectoryDiskNumber()
                    : outHeader.eocd.centralDirectoryDiskNumber();
            long cdDiskOffset = outHeader.eocd64 != null
                    ? outHeader.eocd64.centralDirectoryDiskOffset()
                    : outHeader.eocd.centralDirectoryDiskOffset();
            long numCentralDirectoryRecords = outHeader.eocd64 != null
                    ? outHeader.eocd64.numCentralDirectoryRecords()
                    : outHeader.eocd.numCentralDirectoryRecords();
            if (eocdDiskNumber != cdDiskNumber
                    || cdDiskOffset >= fileLength
                    || numCentralDirectoryRecords > Integer.MAX_VALUE) {
                // incomplete
                return outHeader;
            }

            if (!parseCentralDirectory(file, outHeader)) {
                return null;
            }

            if (outHeader.centralDirectoryRecords != null) {
                List<LocalFileRecord> records = new ArrayList<>(Collections.nCopies(outHeader.centralDirectoryRecords.size(), null));
                outHeader.localFileRecords = Collections.synchronizedList(records);
            }

            return outHeader;
        } catch (IOException ignored) {
            return null;
        }
    }

    private boolean parseEocd(RandomAccessFile file, final ZipHeader outHeader) throws IOException {
        long fileLength = file.length();

        if (fileLength < 22) {
            return false;
        }

        // eocd + possible eocd64 locator
        byte[] tail = readTailAtMost(file, MAX_TAIL_LENGTH);

        long tailExternalOffset = fileLength - tail.length;
        EndOfCentralDirectory eocd = findEocd(tailExternalOffset, tail);
        if (eocd == null) {
            return false;
        }
        outHeader.eocd = eocd;

        if (eocd.isZip64()) {
            EndOfCentralDirectory64Locator eocd64Locator = loadEocd64Locator(tailExternalOffset, tail, eocd.offset);
            if (eocd64Locator == null) {
                return false;
            }
            outHeader.eocd64Locator = eocd64Locator;

            EndOfCentralDirectory64 eocd64 = loadEocd64(file, fileLength, eocd64Locator);
            if (eocd64 == null) {
                return false;
            }
            outHeader.eocd64 = eocd64;

            if (eocd64Locator.numDisks() == 0 || eocd64Locator.eocd64DiskNumber() != eocd64.diskNumber()) {
                return false;
            }
        }

        return true;
    }

    private EndOfCentralDirectory findEocd(long tailExternalOffset, byte[] tail) {
        // comment 可变长，最多 65535 字节
        for (int l = 22; l <= 22 + 65535; l++) {
            int i = tail.length - l;
            if (i < 0) {
                break;
            }
            if (EndOfCentralDirectory.validate(tail, i)) {
                return new EndOfCentralDirectory(tailExternalOffset + i, Arrays.copyOfRange(tail, i, tail.length));
            }
        }
        return null;
    }

    private EndOfCentralDirectory64Locator loadEocd64Locator(long tailExternalOffset, byte[] tail, long eocdOffset) {
        int i = (int) (eocdOffset - tailExternalOffset - 20);
        if (EndOfCentralDirectory64Locator.validate(tail, i)) {
            return new EndOfCentralDirectory64Locator(tailExternalOffset + i, Arrays.copyOfRange(tail, i, tail.length));
        }
        return null;
    }

    private EndOfCentralDirectory64 loadEocd64(RandomAccessFile file, long fileLength, EndOfCentralDirectory64Locator eocd64Locator) throws IOException {
        long eocd64Offset = eocd64Locator.eocd64DiskOffset();
        if (eocd64Offset > fileLength) {
            return null;
        }
        long eocd64Length = eocd64Locator.offset - eocd64Offset; // FIXME 分卷
        if (eocd64Length < 56 || eocd64Length > 56 + MAX_EOCD64_EXTENSIBLE_DATA_LENGTH || eocd64Offset + eocd64Length > fileLength) {
            return null;
        }
        byte[] buffer = read(file, eocd64Offset, (int) eocd64Length);
        if (EndOfCentralDirectory64.validate(buffer, 0)) {
            return new EndOfCentralDirectory64(eocd64Offset, buffer);
        }
        return null;
    }

    private boolean parseCentralDirectory(RandomAccessFile file, final ZipHeader outHeader) throws IOException {
        long eocdStart;
        long start;
        if (outHeader.isZip64()) {
            eocdStart = outHeader.eocd64.offset;
            start = outHeader.eocd64.centralDirectoryDiskOffset();
        } else {
            eocdStart = outHeader.eocd.offset;
            start = outHeader.eocd.centralDirectoryDiskOffset();
        }

        // accept max 4M central directory area
        if (eocdStart < start || eocdStart - start > 4 * 1024 * 1024) {
            return false;
        }

        byte[] buffer = read(file, start, (int) (eocdStart - start));
        int i = 0;
        if (loadArchiveExtraDataRecord(start, buffer, i, outHeader)) {
            i += (int) outHeader.archiveExtraDataRecord.totalLength();
            if (loadCentralDirectoryRecords(start, buffer, i, outHeader)) {
                i += (int) outHeader.centralDirectoryRecords.stream().mapToLong(CentralDirectoryRecord::totalLength).sum();
                loadDigitalSignatureRecord(start, buffer, i, outHeader);
                return true;
            }
        } else if (loadCentralDirectoryRecords(start, buffer, i, outHeader)) {
            i += (int) outHeader.centralDirectoryRecords.stream().mapToLong(CentralDirectoryRecord::totalLength).sum();
            loadDigitalSignatureRecord(start, buffer, i, outHeader);
            return true;
        } else if (loadArchiveDecryptionHeader(start, buffer, i, outHeader)) {
            i += (int) outHeader.archiveDecryptionHeader.totalLength();
            // optional ArchiveExtraDataRecord
            loadArchiveExtraDataRecord(start, buffer, i, outHeader);
            // CDR 是密文，不再尝试
            return true;
        }
        return false;
    }

    private boolean loadArchiveDecryptionHeader(long externalOffset, byte[] a, int i, ZipHeader outHeader) {
        if (ArchiveDecryptionHeader.validate(a, i)) {
            int totalLength = (int) ArchiveDecryptionHeader.totalLength(a, i);
            outHeader.archiveDecryptionHeader = new ArchiveDecryptionHeader(externalOffset + i, Arrays.copyOfRange(a, i, i + totalLength));
            return true;
        }
        return false;
    }

    private boolean loadArchiveExtraDataRecord(long externalOffset, byte[] a, int i, ZipHeader outHeader) {
        if (ArchiveExtraDataRecord.validate(a, i)) {
            int totalLength = (int) ArchiveExtraDataRecord.totalLength(a, i);
            outHeader.archiveExtraDataRecord = new ArchiveExtraDataRecord(externalOffset + i, Arrays.copyOfRange(a, i, i + totalLength));
            return true;
        }
        return false;
    }

    private boolean loadCentralDirectoryRecords(long externalOffset, byte[] a, int i, ZipHeader outHeader) {
        int numRecords = (int) (outHeader.isZip64()
                ? outHeader.eocd64.numCentralDirectoryRecords()
                : outHeader.eocd.numCentralDirectoryRecords());
        List<CentralDirectoryRecord> records = new LinkedList<>();
        for (int k = 0; k < numRecords; k++) {
            if (!CentralDirectoryRecord.validate(a, i)) {
                return false;
            }
            int totalLength = (int) CentralDirectoryRecord.totalLength(a, i);
            if (i + totalLength > a.length) {
                return false;
            }
            records.add(new CentralDirectoryRecord(externalOffset + i, Arrays.copyOfRange(a, i, i + totalLength)));
            i += totalLength;
        }
        outHeader.centralDirectoryRecords = Collections.unmodifiableList(records);
        return true;
    }

    private boolean loadDigitalSignatureRecord(long externalOffset, byte[] a, int i, ZipHeader outHeader) {
        if (DigitalSignatureRecord.validate(a, i)) {
            int totalLength = (int) DigitalSignatureRecord.totalLength(a, i);
            outHeader.digitalSignatureRecord = new DigitalSignatureRecord(externalOffset + i, Arrays.copyOfRange(a, i, i + totalLength));
            return true;
        }
        return false;
    }

    /**
     * 以 CDR 为依托解析 LFR
     */
    void parseLocalFile(RandomAccessFile file, ZipHeader outHeader) {
        if (outHeader.centralDirectoryRecords == null) {
            // 可能 CD 整体加密
            return;
        }

        long eocdDiskNumber = outHeader.actualEocdDiskNumber();
        List<LocalFileRecord> records = new LinkedList<>();
        for (CentralDirectoryRecord cdr : outHeader.centralDirectoryRecords) {
            records.add(loadLocalFileRecord(file, cdr, eocdDiskNumber));
        }
        outHeader.localFileRecords = Collections.unmodifiableList(records);
    }

    LocalFileRecord loadLocalFileRecord(RandomAccessFile file, CentralDirectoryRecord cdr, long eocdDiskNumber) {
        long lfhDiskNumber = cdr.actualLocalFileHeaderDiskNumber();
        long lfhDiskOffset = cdr.actualLocalFileHeaderDiskOffset();
        LocalFileHeader lfh = lfhDiskNumber == eocdDiskNumber && lfhDiskOffset >= 0
                ? loadLocalFileHeader(file, lfhDiskOffset)
                : null;
        EncryptionHeader encryptionHeader = loadEncryptionHeader(file, lfh, cdr);
        DataDescriptor dataDescriptor = loadDataDescriptor(file, lfh, cdr);
        return new LocalFileRecord(lfh, encryptionHeader, null, dataDescriptor);
    }

    private LocalFileHeader loadLocalFileHeader(RandomAccessFile file, long offset) {
        try {
            byte[] buffer = read(file, offset, 30);
            if (bytesStartsWith(buffer, LocalFileHeader.SIGNATURE)) {
                int lfhLength = LocalFileHeader.totalLength(buffer, 0);
                buffer = read(file, offset, lfhLength);
                if (LocalFileHeader.validate(buffer, 0)) {
                    return new LocalFileHeader(offset, buffer);
                }
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    private EncryptionHeader loadEncryptionHeader(RandomAccessFile file, LocalFileHeader lfh, CentralDirectoryRecord cdr) {
        if (lfh == null || cdr == null) {
            return null;
        }

        int flags = cdr.generalPurposeBitFlag();
        if ((flags & 0x0001) == 0) {
            // not encrypted
            return null;
        }

        if ((flags & 0x0040) != 0) {
            // strong encryption
            return null;
        }

        // per-entry encryption header to read
        int n;
        if (cdr.compressionMethod() == 99) {
            // AES / AE-x
            int aesStrength = cdr.aesStrength();
            if (aesStrength == 1) {
                n = 10;
            } else if (aesStrength == 2) {
                n = 14;
            } else if (aesStrength == 3) {
                n = 18;
            } else {
                return null;
            }
        } else {
            // 视为 ZipCrypto
            n = 12;
        }

        if (cdr.actualCompressedSize() < n) {
            return null;
        }

        long offset = lfh.offset + lfh.totalLength();
        try {
            byte[] buffer = read(file, offset, n);
            return new EncryptionHeader(offset, buffer);
        } catch (IOException ignored) {
        }
        return null;
    }

    private DataDescriptor loadDataDescriptor(RandomAccessFile file, LocalFileHeader lfh, CentralDirectoryRecord cdr) {
        if (lfh == null || cdr == null) {
            return null;
        }

        if ((lfh.generalPurposeBitFlag() & 0x0008) == 0) {
            // no data descriptor
            return null;
        }

        long cdrActualCompressedSize = cdr.actualCompressedSize();
        long cdrActualUncompressedSize = cdr.actualUncompressedSize();
        if (cdrActualCompressedSize < 0 || cdrActualUncompressedSize < 0) {
            // invalid zip64 extra
            return null;
        }

        boolean isZip64 = cdr.compressedSize() == 0xFFFFFFFFL && cdr.compressedSize64() >= 0
                || cdr.uncompressedSize() == 0xFFFFFFFFL && cdr.uncompressedSize64() >= 0
                || lfh.compressedSize() == 0xFFFFFFFFL && lfh.compressedSize64() >= 0
                || lfh.uncompressedSize() == 0xFFFFFFFFL && lfh.uncompressedSize64() >= 0;

        long offset = lfh.offset + lfh.totalLength() + cdrActualCompressedSize;
        byte[] buffer = new byte[isZip64 ? 24 : 16];
        int nRead;
        try {
            file.seek(offset);
            nRead = file.read(buffer);
        } catch (IOException ignored) {
            return null;
        }

        boolean signatureSpecified = nRead >= 4 && bytesStartsWith(buffer, 0, DataDescriptor.SIGNATURE);
        int length = isZip64
                ? signatureSpecified ? 24 : 20
                : signatureSpecified ? 16 : 12;
        if (nRead < length) {
            return null;
        }
        return new DataDescriptor(offset, Arrays.copyOfRange(buffer, 0, length));
    }

    /**
     * be honest
     */
    private List<ZipEntry> buildEntries(ZipHeader zipHeader) {
        List<ZipEntry> cdrEntries = new LinkedList<>();
        if (zipHeader.centralDirectoryRecords != null) {
            for (CentralDirectoryRecord cdr : zipHeader.centralDirectoryRecords) {
                cdrEntries.add(cdr2entry(cdr));
            }
        }
        return cdrEntries;
    }

    private ZipEntry cdr2entry(CentralDirectoryRecord cdr) {
        String entryPath = getFileName(cdr);
        return new ZipEntry(entryPath,
                entryPath.endsWith("/") || getDirectory(cdr),
                cdr.actualUncompressedSize(),
                cdr.actualCompressedSize(),
                getCompressionType(cdr),
                getModifiedAt(cdr),
                getEncryptionType(cdr));
    }

    private String getFileName(CentralDirectoryRecord cdr) {
        byte[] fileName = cdr.fileName();
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(fileName))
                    .toString();
        } catch (CharacterCodingException e) {
            return new String(fileName, Charset.forName("GBK"));
        }
    }

    private boolean getDirectory(CentralDirectoryRecord cdr) {
        int host = (cdr.versionCreated() >>> 8) & 0xFF;
        if (host == 3 || host == 19) {
            long mode = (cdr.externalFileAttributes() >>> 16) & 0xFFFF;
            if ((mode & 0xF000) == 0x4000) {
                return true;
            }
        }
        return (cdr.externalFileAttributes() & 0x10) != 0;
    }

    private CompressionType getCompressionType(CentralDirectoryRecord cdr) {
        switch (cdr.compressionMethod()) {
            case 0:
                return CompressionType.STORED;
            case 8:
                return CompressionType.DEFLATED;
            default:
                return CompressionType.UNKNOWN;
        }
    }

    private long getModifiedAt(CentralDirectoryRecord cdr) {
        // MS-DOS format
        int lastModFileDate = cdr.lastModFileDate();
        int year = 1980 + ((lastModFileDate >>> 9) & 0x7F); // 7 bits
        int month = (lastModFileDate >>> 5) & 0x0F; // 4 bits 1-12
        int day = lastModFileDate & 0x1F; // 5 bits 1-31
        if (month < 1 || month > 12 || day < 1) {
            return -1;
        }

        int lastModFileTime = cdr.lastModFileTime();
        int hour = (lastModFileTime >>> 11) & 0x1F; // 5 bits 0-23
        int minute = (lastModFileTime >>> 5) & 0x3F; // 6 bits 0-59
        int second = (lastModFileTime & 0x1F) * 2; // 5 bits 0-29
        if (hour > 23 || minute > 59 || second > 59) {
            return -1;
        }

        try {
            return LocalDateTime.of(year, month, day, hour, minute, second)
                    .toInstant(ZoneOffset.UTC)
                    .toEpochMilli();
        } catch (DateTimeException e) {
            return -1;
        }
    }

    private EncryptionType getEncryptionType(CentralDirectoryRecord cdr) {
        int flags = cdr.generalPurposeBitFlag();
        if ((flags & 0x0001) == 0) {
            // not encrypted
            return EncryptionType.NONE;
        }
        if ((flags & 0x0040) != 0) {
            // strong encryption
            return EncryptionType.STRONG_ENCRYPTION;
        }
        if (cdr.compressionMethod() == 99) {
            // AES / AE-x
            switch (cdr.aesStrength()) {
                case 1:
                    return EncryptionType.AES_128;
                case 2:
                    return EncryptionType.AES_192;
                case 3:
                    return EncryptionType.AES_256;
                default:
                    return EncryptionType.UNKNOWN;
            }
        }
        // 视为 ZipCrypto
        return EncryptionType.ZIP_CRYPTO;
    }
}
