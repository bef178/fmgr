package pd.droidapp.zpak;

import java.math.BigInteger;

public interface PasswordSource {

    String get(BigInteger index);

    BigInteger total();
}
