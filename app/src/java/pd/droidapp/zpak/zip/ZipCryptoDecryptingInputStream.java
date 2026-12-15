package pd.droidapp.zpak.zip;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public final class ZipCryptoDecryptingInputStream extends FilterInputStream {

    private static final int[] CRC_TABLE;

    static {
        CRC_TABLE = new int[256];
        for (int i = 0; i < CRC_TABLE.length; i++) {
            int c = i;
            for (int k = 0; k < 8; k++) {
                c = (c >>> 1) ^ ((c & 1) != 0 ? 0xEDB88320 : 0);
            }
            CRC_TABLE[i] = c;
        }
    }

    private static int[] initKeys(byte[] password) {
        int[] keys = {0x12345678, 0x23456789, 0x34567890};
        for (byte b : password) {
            updateKeys(keys, b);
        }
        return keys;
    }

    private static void updateKeys(int[] keys, byte b) {
        keys[0] = (keys[0] >>> 8) ^ CRC_TABLE[(keys[0] ^ b) & 0xFF];
        keys[1] = keys[1] + (keys[0] & 0xFF);
        keys[1] = keys[1] * 134775813 + 1;
        keys[2] = (keys[2] >>> 8) ^ CRC_TABLE[(keys[2] ^ (byte) (keys[1] >>> 24)) & 0xFF];
    }

    private static int decryptKey2(int key2) {
        int i = (key2 | 2) & 0xFFFF;
        return ((i * (i ^ 1)) >>> 8) & 0xFF;
    }

    /**
     * 有副作用，须顺序调用
     */
    private static byte decryptByte(int[] keys, byte encrypted) {
        int plain = (encrypted & 0xFF) ^ decryptKey2(keys[2]);
        byte result = (byte) plain;
        updateKeys(keys, result);
        return result;
    }

    private final int[] keys;

    public ZipCryptoDecryptingInputStream(InputStream in, String password) {
        super(in);
        this.keys = initKeys(password.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public int read() throws IOException {
        int c = in.read();
        if (c < 0) {
            return -1;
        }
        return decryptByte(keys, (byte) c) & 0xFF;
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
            b[off + i] = decryptByte(keys, b[off + i]);
        }
        return n;
    }

}
