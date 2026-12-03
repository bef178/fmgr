package pd.droidapp.zpak.zip;

import java.util.List;

import pd.droidapp.zpak.zip.spec.ArchiveDecryptionHeader;
import pd.droidapp.zpak.zip.spec.ArchiveExtraDataRecord;
import pd.droidapp.zpak.zip.spec.CentralDirectoryRecord;
import pd.droidapp.zpak.zip.spec.DigitalSignatureRecord;
import pd.droidapp.zpak.zip.spec.EndOfCentralDirectory;
import pd.droidapp.zpak.zip.spec.EndOfCentralDirectory64;
import pd.droidapp.zpak.zip.spec.EndOfCentralDirectory64Locator;
import pd.droidapp.zpak.zip.spec.LocalFileRecord;
import pd.droidapp.zpak.zip.spec.SpanningMarker;

public final class ZipHeader {

    public SpanningMarker spanningMarker;
    public List<LocalFileRecord> localFileRecords;
    public ArchiveDecryptionHeader archiveDecryptionHeader;
    public ArchiveExtraDataRecord archiveExtraDataRecord;
    public List<CentralDirectoryRecord> centralDirectoryRecords;
    public DigitalSignatureRecord digitalSignatureRecord;
    public EndOfCentralDirectory64 eocd64;
    public EndOfCentralDirectory64Locator eocd64Locator;
    public EndOfCentralDirectory eocd;

    public ZipHeader() {
    }

    public boolean isZip64() {
        return eocd != null && eocd.isZip64();
    }

    public boolean isCentralDirectoryComplete() {
        return centralDirectoryRecords != null;
    }
}
