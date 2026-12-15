package pd.droidapp.zpak.zip;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public class WinZipAesMacInputStream extends FilterInputStream {

    private final Mac mac;
    private final byte[] macValue;
    private byte[] actualMacValue;

    public WinZipAesMacInputStream(InputStream in, byte[] macKey, byte[] macValue) throws IOException {
        super(in);
        this.macValue = macValue;
        try {
            mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(macKey, "HmacSHA1"));
        } catch (GeneralSecurityException e) {
            throw new IOException(e);
        }
    }

    @Override
    public int read() throws IOException {
        int b = super.read();
        if (b >= 0) {
            mac.update((byte) b);
        } else {
            verify();
        }
        return b;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        int n = super.read(b, off, len);
        if (n > 0) {
            mac.update(b, off, n);
        } else if (n < 0) {
            verify();
        }
        return n;
    }

    private void verify() throws IOException {
        if (actualMacValue == null) {
            actualMacValue = mac.doFinal();
        }
        if (!MessageDigest.isEqual(
                Arrays.copyOf(actualMacValue, macValue.length), macValue)) {
            throw new IOException("E: authentication code mismatch");
        }
    }
}
