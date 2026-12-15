package pd.droidapp.zpak.zip;

import java.io.IOException;
import java.io.InputStream;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

import pd.util.InputStreamExtension;

final class DeflateDecompressingInputStream extends InflaterInputStream {

    private static final int BUFFER_SIZE = 64 * 1024;

    private final Inflater inflater;
    private boolean consumed;

    DeflateDecompressingInputStream(InputStream in) {
        this(in, new Inflater(true));
    }

    private DeflateDecompressingInputStream(InputStream in, Inflater inflater) {
        super(in, inflater, BUFFER_SIZE);
        this.inflater = inflater;
    }

    @Override
    public int read() throws IOException {
        int b = super.read();
        if (b < 0) {
            consumeInput();
        }
        return b;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        int n = super.read(b, off, len);
        if (n < 0) {
            consumeInput();
        }
        return n;
    }

    private void consumeInput() throws IOException {
        if (consumed) {
            return;
        }
        consumed = true;
        InputStreamExtension.consumeAll(in);
    }

    @Override
    public void close() throws IOException {
        try {
            super.close();
        } finally {
            inflater.end();
        }
    }
}
