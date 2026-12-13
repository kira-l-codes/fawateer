package lb.kiral.fatura

import lb.kiral.fatura.update.UpdateCheck
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckTest {

    @Test
    fun aHigherVersionIsNewer() {
        assertTrue(UpdateCheck.isNewer("0.2.0", "0.1.0"))
        assertTrue(UpdateCheck.isNewer("1.0.0", "0.9.9"))
        assertTrue(UpdateCheck.isNewer("0.1.1", "0.1.0"))
    }

    @Test
    fun theSameOrLowerVersionIsNot() {
        assertFalse(UpdateCheck.isNewer("0.1.0", "0.1.0"))
        assertFalse(UpdateCheck.isNewer("0.1.0", "0.2.0"))
        assertFalse(UpdateCheck.isNewer("", "0.1.0"))
    }
}
