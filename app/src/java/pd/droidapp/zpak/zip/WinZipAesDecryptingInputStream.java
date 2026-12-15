package pd.droidapp.zpak.zip;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

public final class WinZipAesDecryptingInputStream extends FilterInputStream {

    public static final int AUTH_CODE_LENGTH = 10;

    private final Cipher cipher;
    private final byte[] counter = new byte[16];
    private final byte[] keystream = new byte[16];
    private int keystreamOffset = keystream.length;

    public WinZipAesDecryptingInputStream(InputStream in, byte[] aesKey) throws IOException {
        super(in);
        if (aesKey == null || aesKey.length <= 0) {
            throw new IOException("E: invalid AES parameters");
        }
        try {
            cipher = Cipher.getInstance("AES/ECB/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(aesKey, "AES"));
        } catch (GeneralSecurityException e) {
            throw new IOException(e);
        }
        counter[0] = 1;
    }

    @Override
    public int read() throws IOException {
        int c = in.read();
        if (c < 0) {
            return -1;
        }
        return c ^ nextKeystreamByte();
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        if (len == 0) {
            return 0;
        }
        int n = in.read(b, off, len);
        if (n < 0) {
            return -1;
        }
        for (int i = 0; i < n; i++) {
            b[off + i] = (byte) ((b[off + i] & 0xFF) ^ nextKeystreamByte());
        }
        return n;
    }

    private int nextKeystreamByte() throws IOException {
        if (keystreamOffset >= keystream.length) {
            try {
                cipher.doFinal(counter, 0, counter.length, keystream, 0);
            } catch (GeneralSecurityException e) {
                throw new IOException(e);
            }
            for (int i = 0; i < counter.length; i++) {
                if (++counter[i] != 0) {
                    break;
                }
            }
            keystreamOffset = 0;
        }
        return keystream[keystreamOffset++] & 0xFF;
    }
}
