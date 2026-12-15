package pd.droidapp.zpak.zip;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.CRC32;

public class Crc32InputStream extends FilterInputStream {

    private final CRC32 crc32 = new CRC32();
    private final long crcValue;

    public Crc32InputStream(InputStream in, long crcValue) {
        super(in);
        this.crcValue = crcValue;
    }

    public long getCrc32() {
        return crc32.getValue();
    }

    @Override
    public int read() throws IOException {
        int b = super.read();
        if (b >= 0) {
            crc32.update(b);
        } else {
            verify();
        }
        return b;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        int n = super.read(b, off, len);
        if (n > 0) {
            crc32.update(b, off, n);
        } else if (n < 0) {
            verify();
        }
        return n;
    }

    private void verify() throws IOException {
        if (getCrc32() != crcValue) {
            throw new IOException("E: CRC mismatch");
        }
    }
}
