package lb.kiral.fatura

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The three documents the app produces. Each has its own title on the PDF and its own number sequence. */
enum class DocType(val title: String, val numberPrefix: String, val numberLabel: String) {
    INVOICE("فاتورة", "INV", "رقم الفاتورة"),
    QUOTE("عرض سعر", "QT", "رقم العرض"),
    RECEIPT("إيصال استلام", "RCP", "رقم الإيصال")
}

enum class Money(val code: String, val label: String) {
    USD("USD", "دولار"),
    LBP("LBP", "ل.ل")
}

data class LineItem(
    val name: String = "",
    val qty: Int = 1,
    val unitPrice: Double = 0.0,
    /** The الوصف column on the printed sheet; free text, and empty is fine. */
    val desc: String = ""
) {
    val total: Double get() = qty * unitPrice
}

data class Customer(val name: String = "", val phone: String = "")

/**
 * Something he sells often: a name, the price, and the unit it goes by. The price carries its own
 * currency, because some of the shop is priced in dollars and some in pounds.
 */
data class Product(
    val name: String = "",
    val price: Double = 0.0,
    val unit: String = "",
    val money: Money = Money.USD,
    /**
     * What the line under the name says when the product is picked into an invoice. Free text, and
     * empty is normal: a product does not have to describe itself.
     */
    val desc: String = ""
)

data class Invoice(
    val id: String = "",
    val type: DocType = DocType.INVOICE,
    val number: Int = 1,
    val money: Money = Money.USD,
    val customer: Customer = Customer(),
    val items: List<LineItem> = emptyList(),
    val discount: Double = 0.0,
    val note: String = "",
    val date: Long = System.currentTimeMillis(),
    /**
     * What the customer has paid so far, typed on the invoice itself. Zero unless he says
     * otherwise, so a sheet never claims a payment that was not recorded.
     */
    val paid: Double = 0.0
) {
    val subtotal: Double get() = items.sumOf { it.total }
    val total: Double get() = (subtotal - discount).coerceAtLeast(0.0)
    /** المجموع minus what was paid; never below zero. */
    val balance: Double get() = (total - paid).coerceAtLeast(0.0)
    val label: String get() = "${type.title} رقم ${number.toString().padStart(4, '0')}"
}

/** Numeric DD/MM/YYYY everywhere, never a month name. */
fun formatDate(epochMillis: Long): String =
    SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(epochMillis))

/**
 * The calendar hands back midnight UTC of the day that was tapped. The invoice wants that same day
 * in the phone's own time zone, otherwise a date picked late in the evening lands a day early.
 */
fun localDayStart(utcMillis: Long): Long =
    java.time.Instant.ofEpochMilli(utcMillis)
        .atZone(java.time.ZoneOffset.UTC)
        .toLocalDate()
        .atStartOfDay(java.time.ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

/** Keeps a Latin amount or number reading left to right inside the Arabic layout. */
fun ltr(value: String): String = "\u2066" + value + "\u2069"

/** Money for the screen: the amount keeps its own direction, so "$ 12.50" never flips. */
fun formatMoneyUi(value: Double, money: Money): String = ltr(formatMoney(value, money))

/** 12.50 -> "$ 12.50", 150000 -> "150,000 ل.ل" */
fun formatMoney(value: Double, money: Money): String {
    val decimals = if (money == Money.LBP) 0 else 2
    val body = String.format(Locale.US, "%,.${decimals}f", value)
    return if (money == Money.USD) "\$ $body" else "$body ل.ل"
}
