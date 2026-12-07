package pd.droidapp.fmgr.util;

import java.util.Set;

import pd.droidapp.zpak.zip.ZipEntry.EncryptionType;

public class FileProperties {

    /**
     * normalized absolute path without trailing '/'
     */
    public final String path;
    public final boolean isDirectory;

    public volatile boolean computed;

    public Long size;
    public String sha256sum;
    public String mimeType;
    public Set<EncryptionType> encryptionTypes;

    public Long numChildren;

    public FileProperties(String path, boolean isDirectory) {
        this.path = path;
        this.isDirectory = isDirectory;
    }
}
