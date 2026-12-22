package pd.droidapp.zpak;

import java.math.BigInteger;

final class CharsetSource implements PasswordSource {

    private final int[] charset;
    private final int length;
    private transient final BigInteger total;

    CharsetSource(int[] charset, int length) {
        this.charset = charset;
        this.length = length;
        total = BigInteger.valueOf(charset.length).pow(length);
    }

    String charset() {
        return new String(charset, 0, charset.length);
    }

    int length() {
        return length;
    }

    @Override
    public BigInteger total() {
        return total;
    }

    @Override
    public String get(BigInteger index) {
        int[] result = new int[length];
        BigInteger value = index;
        BigInteger base = BigInteger.valueOf(charset.length);
        for (int i = length - 1; i >= 0; i--) {
            result[i] = charset[value.mod(base).intValue()];
            value = value.divide(base);
        }
        return new String(result, 0, result.length);
    }
}
