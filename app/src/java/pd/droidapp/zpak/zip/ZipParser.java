package pd.droidapp.zpak.zip;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;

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
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt16LittleEndian;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt32LittleEndian;
import static pd.droidapp.fmgr.fileheader.BytesReadUtil.readUnsignedInt63LittleEndian;
import static pd.droidapp.fmgr.util.FileReadUtil.read;
import static pd.droidapp.fmgr.util.FileReadUtil.readHead;
import static pd.droidapp.fmgr.util.FileReadUtil.readTailAtMost;

final class ZipParser {

    private static final int MAX_EXTENSIBLE_DATA_LENGTH = 1024 * 1024;
    private static final int MAX_EXTRA_DATA_SIZE = 1024 * 1024;
    private static final int MAX_TAIL_LENGTH = 20 + 22 + 65535;

    private final String path;

    ZipParser(String path) {
        this.path = path;
    }

    ZipHeader parse() {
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

            long eocdDiskNumber = outHeader.eocd64 != null
                    ? outHeader.eocd64.diskNumber()
                    : outHeader.eocd.diskNumber();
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
                outHeader.localFileRecords = Collections.unmodifiableList(
                        loadLocalFileRecords(file, eocdDiskNumber, outHeader.centralDirectoryRecords));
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
        if (eocd64Length < 56 || eocd64Length > 56 + MAX_EXTENSIBLE_DATA_LENGTH || eocd64Offset + eocd64Length > fileLength) {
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

    private static boolean hasZip64ExtraField(byte[] extraField) {
        for (int offset = 0; offset + 4 <= extraField.length; ) {
            int headerId = readUnsignedInt16LittleEndian(extraField, offset);
            int dataSize = readUnsignedInt16LittleEndian(extraField, offset + 2);
            if (headerId == 0x0001) {
                return true;
            }
            if (offset + 4 + dataSize > extraField.length) {
                break;
            }
            offset += 4 + dataSize;
        }
        return false;
    }

    private static List<LocalFileRecord> loadLocalFileRecords(RandomAccessFile file, long diskNumber,
            List<CentralDirectoryRecord> records) {
        List<LocalFileRecord> localFileRecords = new ArrayList<>(records.size());
        for (CentralDirectoryRecord record : records) {
            long compressedSize = record.actualCompressedSize();
            long uncompressedSize = record.actualUncompressedSize();
            long localFileHeaderOffset = record.actualLocalFileHeaderDiskOffset();
            long startDiskNumber = record.actualLocalFileHeaderDiskNumber();
            LocalFileHeader localFileHeader = startDiskNumber == diskNumber
                    && localFileHeaderOffset >= 0
                    ? readLocalFileHeader(file, localFileHeaderOffset)
                    : null;
            DataDescriptor dataDescriptor = localFileHeader == null ? null
                    : readDataDescriptor(file, localFileHeaderOffset, localFileHeader,
                    compressedSize, uncompressedSize);
            EncryptionHeader encryptionHeader = localFileHeader == null ? null
                    : readEntryEncryptionHeader(file, localFileHeaderOffset, localFileHeader,
                    compressedSize, record);
            localFileRecords.add(new LocalFileRecord(localFileHeader, encryptionHeader, null, dataDescriptor));
        }
        return localFileRecords;
    }

    private static LocalFileHeader readLocalFileHeader(RandomAccessFile file, long offset) {
        try {
            file.seek(offset);
            byte[] header = new byte[30];
            if (file.read(header) != header.length) {
                return null;
            }
            if (!bytesStartsWith(header, 0, LocalFileHeader.SIGNATURE)) {
                return null;
            }
            int fileNameLength = readUnsignedInt16LittleEndian(header, 26);
            int extraFieldLength = readUnsignedInt16LittleEndian(header, 28);
            if (fileNameLength < 0 || extraFieldLength < 0) {
                return null;
            }
            byte[] fileNameBytes = new byte[fileNameLength];
            if (file.read(fileNameBytes) != fileNameLength) {
                return null;
            }
            byte[] extraField = new byte[extraFieldLength];
            if (file.read(extraField) != extraFieldLength) {
                return null;
            }
            long uncompressedSize = readUnsignedInt32LittleEndian(header, 22);
            long compressedSize = readUnsignedInt32LittleEndian(header, 18);
            if (uncompressedSize == 0xFFFFFFFFL || compressedSize == 0xFFFFFFFFL) {
                for (int extraOffset = 0; extraOffset + 4 <= extraField.length; ) {
                    int headerId = readUnsignedInt16LittleEndian(extraField, extraOffset);
                    int dataSize = readUnsignedInt16LittleEndian(extraField, extraOffset + 2);
                    int dataOffset = extraOffset + 4;
                    if (dataOffset + dataSize > extraField.length) {
                        break;
                    }
                    if (headerId == 0x0001) {
                        int fieldOffset = dataOffset;
                        if (uncompressedSize == 0xFFFFFFFFL && fieldOffset + 8 <= dataOffset + dataSize) {
                            uncompressedSize = readUnsignedInt63LittleEndian(extraField, fieldOffset);
                            fieldOffset += 8;
                        }
                        if (compressedSize == 0xFFFFFFFFL && fieldOffset + 8 <= dataOffset + dataSize) {
                            compressedSize = readUnsignedInt63LittleEndian(extraField, fieldOffset);
                        }
                        break;
                    }
                    extraOffset = dataOffset + dataSize;
                }
            }
            return new LocalFileHeader(
                    readUnsignedInt16LittleEndian(header, 4),
                    readUnsignedInt16LittleEndian(header, 6),
                    readUnsignedInt16LittleEndian(header, 8),
                    readUnsignedInt16LittleEndian(header, 10),
                    readUnsignedInt16LittleEndian(header, 12),
                    readUnsignedInt32LittleEndian(header, 14),
                    compressedSize,
                    uncompressedSize,
                    fileNameLength, extraFieldLength, fileNameBytes, extraField);
        } catch (IOException ignored) {
            return null;
        }
    }

    private static EncryptionHeader readEntryEncryptionHeader(RandomAccessFile file,
            long localFileHeaderOffset, LocalFileHeader localFileHeader,
            long compressedSize, CentralDirectoryRecord record) {
        int flags = record.generalPurposeBitFlag();
        if ((flags & 0x0001) == 0 || (flags & 0x0040) != 0) {
            return null;    // 未加密，或 strong encryption 结构不同
        }
        int length;
        if (record.compressionMethod() == 99) {
            int strength = aesStrength(record.extraField());
            if (strength < 1 || strength > 3) {
                return null;
            }
            length = (strength == 1 ? 8 : strength == 2 ? 12 : 16) + 2;
        } else {
            length = 12;
        }
        if (compressedSize < length) {
            return null;
        }
        long dataOffset = localFileHeaderOffset + localFileHeader.recordLength();
        try {
            file.seek(dataOffset);
            byte[] data = new byte[length];
            return file.read(data) == data.length ? new EncryptionHeader(data) : null;
        } catch (IOException ignored) {
            return null;
        }
    }

    private static int aesStrength(byte[] extraField) {
        for (int offset = 0; offset + 4 <= extraField.length; ) {
            int headerId = readUnsignedInt16LittleEndian(extraField, offset);
            int dataSize = readUnsignedInt16LittleEndian(extraField, offset + 2);
            int dataOffset = offset + 4;
            if (dataOffset + dataSize > extraField.length) {
                return 0;
            }
            if (headerId == 0x9901) {
                return dataSize >= 7 ? extraField[dataOffset + 4] & 0xFF : 0;
            }
            offset = dataOffset + dataSize;
        }
        return 0;
    }

    private static DataDescriptor readDataDescriptor(RandomAccessFile file,
            long localFileHeaderOffset, LocalFileHeader localFileHeader,
            long compressedSize, long uncompressedSize) {
        if ((localFileHeader.generalPurposeBitFlag & 0x0008) == 0
                || compressedSize < 0 || compressedSize == 0xFFFFFFFFL) {
            return null;
        }
        boolean isZip64 = compressedSize > 0xFFFFFFFFL || uncompressedSize > 0xFFFFFFFFL
                || localFileHeader.compressedSize == 0xFFFFFFFFL
                || localFileHeader.uncompressedSize == 0xFFFFFFFFL
                || hasZip64ExtraField(localFileHeader.extraField);

        long offset = localFileHeaderOffset + localFileHeader.recordLength() + compressedSize;
        byte[] buffer = isZip64 ? new byte[24] : new byte[16];
        int nRead;
        try {
            file.seek(offset);
            nRead = file.read(buffer);
        } catch (IOException ignored) {
            return null;
        }

        boolean signatureSpecified = nRead >= 4 && bytesStartsWith(buffer, 0, DataDescriptor.SIGNATURE);
        if (isZip64) {
            if (signatureSpecified && nRead >= 24) {
                return new DataDescriptor(true, Arrays.copyOfRange(buffer, 4, 24));
            } else if (!signatureSpecified && nRead >= 20) {
                return new DataDescriptor(false, Arrays.copyOfRange(buffer, 0, 20));
            }
        } else {
            if (signatureSpecified && nRead >= 16) {
                return new DataDescriptor(true, Arrays.copyOfRange(buffer, 4, 16));
            } else if (!signatureSpecified && nRead >= 12) {
                return new DataDescriptor(false, Arrays.copyOfRange(buffer, 0, 12));
            }
        }
        return null;
    }
}
