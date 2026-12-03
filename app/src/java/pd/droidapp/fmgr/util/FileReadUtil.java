package pd.droidapp.fmgr.util;

import java.io.EOFException;
import java.io.IOException;
import java.io.RandomAccessFile;

import pd.droidapp.fmgr.fileheader.BytesReadUtil;
import pd.util.Int8ArrayExtension;

public final class FileReadUtil {

    public static byte[] read(RandomAccessFile file, long offset, int requiredLength) throws IOException {
        if (offset < 0 || requiredLength < 0) {
            throw new IllegalArgumentException();
        }
        long fileLength = file.length();
        if (offset + requiredLength > fileLength) {
            throw new EOFException();
        }

        byte[] buffer = new byte[requiredLength];
        file.seek(offset);
        file.readFully(buffer);
        return buffer;
    }

    public static byte[] safeRead(RandomAccessFile file, long offset, int requiredLength) {
        try {
            return read(file, offset, requiredLength);
        } catch (IOException ignored) {
            return null;
        }
    }

    public static byte[] readHead(RandomAccessFile file, int requiredLength) throws IOException {
        return read(file, 0, requiredLength);
    }

    public static byte[] readTailAtMost(RandomAccessFile file, int maxTailLength) throws IOException {
        long fileLength = file.length();
        int tailLength = (int) Math.min(fileLength, maxTailLength);
        return read(file, fileLength - tailLength, tailLength);
    }

    public static long readUnsignedInt32LittleEndian(RandomAccessFile file, long offset) {
        try {
            byte[] buffer = read(file, offset, 4);
            return BytesReadUtil.readUnsignedInt32LittleEndian(buffer, 0);
        } catch (Exception ignored) {
            return -1;
        }
    }

    public static boolean startsWith(RandomAccessFile file, long offset, int[] needle) {
        try {
            byte[] haystack = read(file, offset, needle.length);
            return Int8ArrayExtension.startsWith(haystack, 0, haystack.length, needle, 0, needle.length);
        } catch (Exception ignored) {
            return false;
        }
    }
}
