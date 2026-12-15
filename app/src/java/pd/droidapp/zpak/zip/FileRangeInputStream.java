package pd.droidapp.zpak.zip;

import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;

public final class FileRangeInputStream extends InputStream {

    public static FileRangeInputStream open(String path, long i, long j) throws IOException {
        if (j < i) {
            throw new IOException("E: invalid range");
        }
        RandomAccessFile file = new RandomAccessFile(path, "r");
        try {
            file.seek(i);
            return new FileRangeInputStream(file, j - i);
        } catch (IOException e) {
            try {
                file.close();
            } catch (IOException ignored) {
            }
            throw e;
        }
    }

    private final RandomAccessFile file;
    private long remaining;

    private FileRangeInputStream(RandomAccessFile file, long length) {
        this.file = file;
        this.remaining = length;
    }

    @Override
    public int read() throws IOException {
        if (remaining <= 0) {
            return -1;
        }
        int b = file.read();
        if (b >= 0) {
            remaining--;
        }
        return b;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        if (len == 0) {
            return 0;
        }
        if (remaining <= 0) {
            return -1;
        }
        int n = file.read(b, off, (int) Math.min(len, remaining));
        if (n > 0) {
            remaining -= n;
        }
        return n;
    }

    @Override
    public void close() throws IOException {
        file.close();
    }
}
