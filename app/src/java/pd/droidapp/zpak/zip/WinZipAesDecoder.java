package pd.droidapp.zpak.zip;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import pd.droidapp.zpak.zip.ZipEntry.EncryptionType;
import pd.droidapp.zpak.zip.spec.CentralDirectoryRecord;
import pd.util.InputStreamExtension;

final class WinZipAesDecoder {

    static boolean isSupported(ZipArchive archive, ZipEntry zipEntry) {
        if (archive == null || zipEntry == null || zipEntry.isDirectory()) {
            return false;
        }
        EncryptionType type = zipEntry.getEncryptionType();
        if (type != EncryptionType.AES_128 && type != EncryptionType.AES_192
                && type != EncryptionType.AES_256) {
            return false;
        }
        int index = archive.indexOf(zipEntry);
        if (index < 0 || archive.zipHeader.centralDirectoryRecords == null
                || index >= archive.zipHeader.centralDirectoryRecords.size()) {
            return false;
        }
        CentralDirectoryRecord cdr = archive.zipHeader.centralDirectoryRecords.get(index);
        int version = cdr.aesVersion();
        int method = cdr.aesCompressionMethod();
        return (version == 1 || version == 2) && (method == 0 || method == 8);
    }

    /**
     * PBKDF2-HMAC-SHA1
     * returns `[aesKey[n], macKey[n], passwordVerifier[2]]`
     */
    public static byte[][] pbkdf2(byte[] password, byte[] salt, int aesKeyLength, int numIterations)
            throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA1");
        mac.init(new SecretKeySpec(password, "HmacSHA1"));
        int hashLength = mac.getMacLength();
        byte[] derived = new byte[aesKeyLength * 2 + 2];
        int offset = 0;
        for (int k = 1; offset < aesKeyLength * 2 + 2; k++) {
            mac.update(salt);
            mac.update(new byte[] {
                    (byte) (k >>> 24),
                    (byte) (k >>> 16),
                    (byte) (k >>> 8),
                    (byte) k,
            });
            byte[] u = mac.doFinal();
            byte[] t = u.clone();
            for (int i = 1; i < numIterations; i++) {
                u = mac.doFinal(u);
                for (int j = 0; j < hashLength; j++) {
                    t[j] ^= u[j];
                }
            }
            int n = Math.min(hashLength, aesKeyLength * 2 + 2 - offset);
            System.arraycopy(t, 0, derived, offset, n);
            offset += n;
        }
        return new byte[][] {
                Arrays.copyOfRange(derived, 0, aesKeyLength),
                Arrays.copyOfRange(derived, aesKeyLength, aesKeyLength * 2),
                Arrays.copyOfRange(derived, aesKeyLength * 2, aesKeyLength * 2 + 2),
        };
    }

    private final ZipArchive zipArchive;

    public WinZipAesDecoder(ZipArchive zipArchive) {
        this.zipArchive = zipArchive;
    }

    InputStream open(ZipEntry zipEntry, String password) throws IOException {
        return open(zipEntry, prepare(zipEntry, password));
    }

    private InputStream open(ZipEntry zipEntry, Entry aesEntry) throws IOException {
        InputStream raw = zipArchive.openCompressedData(zipEntry, aesEntry.cipherStart, aesEntry.cipherEnd);
        InputStream input = null;
        try {
            // AE-1/AE-2 都对密文做 HMAC-SHA1
            input = new WinZipAesDecryptingInputStream(
                    new WinZipAesMacInputStream(raw, aesEntry.macKey, aesEntry.authCode),
                    aesEntry.aesKey);
            if (aesEntry.aesCompressionMethod == 8) {
                input = new DeflateDecompressingInputStream(input);
            }
            // AE-1 需额外校验 CRC
            if (aesEntry.aesVersion == 1) {
                input = new Crc32InputStream(input, aesEntry.crc32);
            }
            return input;
        } catch (IOException | RuntimeException e) {
            if (input != null) {
                input.close();
            } else {
                raw.close();
            }
            throw e;
        }
    }

    boolean verify(ZipEntry zipEntry, String password) {
        try {
            Entry aesEntry = prepare(zipEntry, password);
            if (aesEntry.aesVersion == 1) {
                try (InputStream plain = open(zipEntry, aesEntry)) {
                    InputStreamExtension.consumeAll(plain);
                }
            } else {
                InputStream raw = zipArchive.openCompressedData(zipEntry,
                        aesEntry.cipherStart, aesEntry.cipherEnd);
                InputStream input = null;
                try {
                    input = new WinZipAesMacInputStream(raw, aesEntry.macKey, aesEntry.authCode);
                    InputStreamExtension.consumeAll(input);
                } finally {
                    if (input != null) {
                        input.close();
                    } else {
                        raw.close();
                    }
                }
            }
            return true;
        } catch (IOException | RuntimeException ignored) {
            return false;
        }
    }

    private Entry prepare(ZipEntry zipEntry, String password) throws IOException {
        if (zipEntry == null || zipEntry.isDirectory()) {
            throw new IOException("E: entry not a file");
        }

        if (password == null) {
            throw new IOException("E: null password");
        }

        if (password.isEmpty()) {
            throw new IOException("E: empty password");
        }

        int aesKeyLength;
        switch (zipEntry.getEncryptionType()) {
            case AES_128:
                aesKeyLength = 16;
                break;
            case AES_192:
                aesKeyLength = 24;
                break;
            case AES_256:
                aesKeyLength = 32;
                break;
            default:
                throw new IOException("E: entry not encrypted with WinZip AES");
        }

        CentralDirectoryRecord cdr = zipArchive.getCentralDirectoryRecord(zipEntry);
        if (cdr == null) {
            throw new IOException("E: entry not found in archive");
        }

        int aesVersion = cdr.aesVersion();
        if (aesVersion != 1 && aesVersion != 2) {
            throw new IOException("E: unsupported AES version: " + aesVersion);
        }

        int aesCompressionMethod = cdr.aesCompressionMethod();
        if (aesCompressionMethod != 0 && aesCompressionMethod != 8) {
            throw new IOException("E: unsupported AES compression method: " + aesCompressionMethod);
        }

        long compressedSize = zipEntry.getCompressedSize();
        int cipherStart = aesKeyLength / 2 + 2;
        int authCodeLength = WinZipAesDecryptingInputStream.AUTH_CODE_LENGTH;
        long cipherEnd = compressedSize - authCodeLength;
        if (cipherEnd < cipherStart) {
            throw new IOException("E: invalid AES entry");
        }

        byte[] salt;
        byte[] passwordVerifier;
        try (InputStream raw = zipArchive.openCompressedData(zipEntry, 0, cipherStart)) {
            salt = InputStreamExtension.read(raw, aesKeyLength / 2);
            passwordVerifier = InputStreamExtension.read(raw, 2);
        }
        if (salt.length != aesKeyLength / 2 || passwordVerifier.length != 2) {
            throw new IOException("E: invalid AES entry");
        }

        byte[] authCode;
        try (InputStream raw = zipArchive.openCompressedData(zipEntry,
                compressedSize - authCodeLength, compressedSize)) {
            authCode = InputStreamExtension.read(raw, authCodeLength);
        }
        if (authCode.length != authCodeLength) {
            throw new IOException("E: invalid AES entry");
        }

        byte[] aesKey;
        byte[] macKey;
        {
            byte[] actualPasswordVerifier;
            try {
                byte[][] derived = pbkdf2(password.getBytes(StandardCharsets.UTF_8), salt, aesKeyLength, 1000);
                aesKey = derived[0];
                macKey = derived[1];
                actualPasswordVerifier = derived[2];
            } catch (GeneralSecurityException e) {
                throw new IOException(e);
            }
            if (!MessageDigest.isEqual(passwordVerifier, actualPasswordVerifier)) {
                throw new IOException("E: incorrect password");
            }
        }
        return new Entry(aesVersion, aesCompressionMethod, aesKey, macKey, authCode,
                cipherStart, cipherEnd, cdr.crc32());
    }

    private static final class Entry {

        final int aesVersion;
        final int aesCompressionMethod;
        final byte[] aesKey;
        final byte[] macKey;
        final byte[] authCode;
        final int cipherStart;
        final long cipherEnd;
        final long crc32;

        Entry(int aesVersion, int aesCompressionMethod, byte[] aesKey, byte[] macKey,
                byte[] authCode, int cipherStart, long cipherEnd, long crc32) {
            this.aesVersion = aesVersion;
            this.aesCompressionMethod = aesCompressionMethod;
            this.aesKey = aesKey;
            this.macKey = macKey;
            this.authCode = authCode;
            this.cipherStart = cipherStart;
            this.cipherEnd = cipherEnd;
            this.crc32 = crc32;
        }
    }
}
