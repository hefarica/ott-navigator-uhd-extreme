package cristal.entrega;

import java.io.IOException;
import org.junit.Test;

public final class KrystalDeliverySelectorTest {
    @Test public void selectsAndObservesOnlyAuthorizedMedia() throws IOException {
        DeliveryChecks.main(new String[0]);
    }
}
