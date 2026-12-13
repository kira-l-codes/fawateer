package lb.kiral.fatura

import org.junit.Assert.assertEquals
import org.junit.Test

class InvoiceTest {

    private val sample = Invoice(
        items = listOf(
            LineItem("زيت زيتون بكر 1 لتر", 4, 15.0),
            LineItem("أرز بسمتي 5 كغ", 6, 12.5),
            LineItem("شاي سيلاني 400 غ", 3, 5.0)
        ),
        discount = 5.0
    )

    @Test
    fun subtotalAddsLineTotals() {
        assertEquals(150.0, sample.subtotal, 0.001)
    }

    @Test
    fun totalTakesTheDiscountOff() {
        assertEquals(145.0, sample.total, 0.001)
    }

    @Test
    fun discountCannotPushTheTotalBelowZero() {
        val big = sample.copy(discount = 500.0)
        assertEquals(0.0, big.total, 0.001)
    }

    @Test
    fun labelCarriesTheTypeAndAPaddedNumber() {
        assertEquals("فاتورة رقم 0042", sample.copy(number = 42).label)
        assertEquals("عرض سعر رقم 0007", sample.copy(type = DocType.QUOTE, number = 7).label)
        assertEquals("إيصال استلام رقم 0001", sample.copy(type = DocType.RECEIPT, number = 1).label)
    }

    @Test
    fun moneyShowsDollarsWithCentsAndLiraWithout() {
        assertEquals("\$ 12.50", formatMoney(12.5, Money.USD))
        assertEquals("150,000 ل.ل", formatMoney(150000.0, Money.LBP))
    }

    @Test
    fun dateIsNumericDayMonthYear() {
        assertEquals(10, formatDate(0L).length)
        assertEquals('/', formatDate(0L)[2])
        assertEquals('/', formatDate(0L)[5])
    }
}
