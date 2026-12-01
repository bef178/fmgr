package pd.droidapp.zpak.zip;

import java.util.ArrayList;
import java.util.Collections;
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

    public final SpanningMarker spanningMarker;
    public final List<LocalFileRecord> localFileRecords;
    public final ArchiveDecryptionHeader archiveDecryptionHeader;
    public final ArchiveExtraDataRecord archiveExtraDataRecord;
    public final List<CentralDirectoryRecord> centralDirectoryRecords;
    public final DigitalSignatureRecord digitalSignatureRecord;
    public final EndOfCentralDirectory64 eocd64;
    public final EndOfCentralDirectory64Locator eocd64Locator;
    public final EndOfCentralDirectory eocd;

    public ZipHeader(SpanningMarker spanningMarker,
            List<LocalFileRecord> localFileRecords,
            ArchiveDecryptionHeader archiveDecryptionHeader,
            ArchiveExtraDataRecord archiveExtraDataRecord,
            List<CentralDirectoryRecord> centralDirectoryRecords,
            DigitalSignatureRecord digitalSignatureRecord,
            EndOfCentralDirectory64 eocd64,
            EndOfCentralDirectory64Locator eocd64Locator,
            EndOfCentralDirectory eocd) {
        this.spanningMarker = spanningMarker;
        this.localFileRecords = localFileRecords == null ? null
                : Collections.unmodifiableList(new ArrayList<>(localFileRecords));
        this.archiveDecryptionHeader = archiveDecryptionHeader;
        this.archiveExtraDataRecord = archiveExtraDataRecord;
        this.centralDirectoryRecords = centralDirectoryRecords == null ? null
                : Collections.unmodifiableList(new ArrayList<>(centralDirectoryRecords));
        this.digitalSignatureRecord = digitalSignatureRecord;
        this.eocd64 = eocd64;
        this.eocd64Locator = eocd64Locator;
        this.eocd = eocd;
    }

    public boolean isCentralDirectoryComplete() {
        return centralDirectoryRecords != null;
    }
}
