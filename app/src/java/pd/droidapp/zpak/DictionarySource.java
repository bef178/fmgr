package pd.droidapp.zpak;

import java.math.BigInteger;
import java.util.List;

final class DictionarySource implements PasswordSource {

    private final List<String> words;
    private final BigInteger total;

    DictionarySource(List<String> words) {
        this.words = words;
        total = BigInteger.valueOf(words.size());
    }

    @Override
    public BigInteger total() {
        return total;
    }

    @Override
    public String get(BigInteger index) {
        return words.get(index.intValue());
    }
}
