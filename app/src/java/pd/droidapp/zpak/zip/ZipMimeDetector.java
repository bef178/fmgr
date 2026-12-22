package pd.droidapp.zpak.zip;

import java.nio.charset.StandardCharsets;

public final class ZipMimeDetector {

    private static final int MAX_MIMETYPE_ENTRY_SIZE = 4096;
    private static final String MIMETYPE = "mimetype";
    private static final String ANDROID_MANIFEST = "AndroidManifest.xml";
    private static final String CLASSES_JAR = "classes.jar";
    private static final String CLASSES_DEX = "classes.dex";
    private static final String RESOURCES_ARSC = "resources.arsc";
    private static final String BASE_MANIFEST = "base/manifest/AndroidManifest.xml";
    private static final String CONTENT_TYPES = "[Content_Types].xml";
    private static final String WORD_D = "word/";
    private static final String XL_D = "xl/";
    private static final String PPT_D = "ppt/";
    private static final String MANIFEST_MF = "META-INF/MANIFEST.MF";

    private final ZipArchive archive;

    public ZipMimeDetector(String path) {
        archive = ZipArchive.parse(path);
    }

    public String getMimeType() {
        if (archive == null) {
            return null;
        }
        if (archive.zipHeader.centralDirectoryRecords == null) {
            return "application/zip";
        }
        byte[] mimetypeContent = archive.readEntry(MIMETYPE, MAX_MIMETYPE_ENTRY_SIZE);
        String mimetype = mimetypeContent != null
                ? new String(mimetypeContent, StandardCharsets.UTF_8)
                : null;
        if (mimetype != null && mimetype.trim().equals("application/epub+zip")) {
            return "application/epub+zip";
        }
        if (exists(ANDROID_MANIFEST)) {
            return exists(CLASSES_JAR)
                    && !exists(CLASSES_DEX)
                    && !exists(RESOURCES_ARSC)
                    ? "application/vnd.android.aar" : "application/vnd.android.package-archive";
        }
        if (exists(BASE_MANIFEST)) {
            return "application/vnd.android.bundle";
        }
        if (exists(CONTENT_TYPES)) {
            if (isDirectory(WORD_D)) {
                return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            } else if (isDirectory(XL_D)) {
                return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            } else if (isDirectory(PPT_D)) {
                return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
            }
        }
        if (exists(MANIFEST_MF)) {
            return "application/java-archive";
        }
        return "application/zip";
    }

    private boolean exists(String entryPath) {
        return archive.stat(entryPath) != null;
    }

    private boolean isDirectory(String entryPath) {
        ZipEntry entry = archive.stat(entryPath);
        return entry != null && entry.isDirectory();
    }
}
