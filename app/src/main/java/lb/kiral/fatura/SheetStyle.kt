package lb.kiral.fatura

/**
 * The printed sheet is a template the salesman chooses, not one fixed drawing.
 *
 * A template only sets the starting position of the switches below it: every switch can then be
 * turned on or off on its own, and the choice is saved. The preview on the phone and the printed
 * PDF are drawn by the same renderer from this one object, so they cannot drift apart.
 */
enum class SheetTemplate(val title: String, val hint: String) {
    CLASSIC("كلاسيكي", "شريط ملوّن، جدول مسطّر، صندوق المبلغ والتوقيع"),
    MODERN("عصري", "شريط ملوّن وخطوط رقيقة، بلا صناديق"),
    PLAIN("مختصر", "اسم النشاط وسطر واحد لكل صنف، أقل حبر")
}

data class BandColor(val title: String, val argb: Long)

/**
 * How big the shop mark is printed, as three steps rather than a slider: a mark that is too big or
 * too small is a mistake on a page the customer keeps, and three steps cannot be dragged into one.
 */
enum class LogoSize(val title: String, val a4W: Float, val a4H: Float, val mmW: Float, val mmH: Float) {
    SMALL("صغير", 26f, 16f, 20f, 9f),
    MEDIUM("متوسط", 36f, 22f, 28f, 12f),
    LARGE("كبير", 46f, 28f, 36f, 15f)
}

/**
 * Where the mark sits in the header. On the A4 page يمين and يسار put the mark at that side with the
 * shop name still centred beside it, and وسط puts it centred on its own line above the name. On the
 * 80mm receipt the header is one centred column, so all three only move the mark: the name stays
 * centred under it, because a name squeezed beside the mark there wraps into three lines.
 */
enum class LogoPlace(val title: String) {
    RIGHT("يمين"), CENTER("وسط"), LEFT("يسار")
}

/**
 * The three typefaces the sheet can be set in. [title] is the font's own name, printed in the font
 * itself in the picker, because a font is chosen by looking at it, not by reading about it.
 */
enum class SheetFont(val title: String, val cssFamily: String) {
    ALMARAI("Almarai", "Almarai"),
    CAIRO("Cairo", "Cairo"),
    ZAIN("Zain", "Zain")
}

/**
 * How heavy the sheet's type is. Three steps, each one a real file of the family, never a stretched
 * outline: [css] is the weight the web page asks for and the app picks the matching file.
 */
enum class SheetWeight(val title: String, val css: Int) {
    NORMAL("عادي", 400),
    MEDIUM("متوسط", 700),
    BOLD("عريض", 900)
}

data class SheetStyle(
    val template: SheetTemplate = SheetTemplate.CLASSIC,
    val band: Boolean = true,
    val bandColor: Long = 0xFF12263A,
    /** The shop mark: the logo when he set one, a dashed placeholder when he did not. */
    val logo: Boolean = true,
    /** The address lines and the shop phone under the shop name. */
    val address: Boolean = true,
    /** The bordered box holding the number, the date and the amount due. */
    val amountBox: Boolean = true,
    /** A ruled table with a tinted header, or hairlines only. */
    val ruled: Boolean = true,
    /** المبلغ المدفوع and الرصيد المستحق. Off unless he records a payment on the invoice. */
    val paidRows: Boolean = false,
    val signature: Boolean = true,
    val terms: Boolean = true,
    /** The typeface the whole sheet is set in. */
    val font: SheetFont = SheetFont.ALMARAI,
    /** How heavy that typeface is drawn. */
    val weight: SheetWeight = SheetWeight.NORMAL,
    /** The ink the sheet's words are printed in. */
    val ink: Long = 0xFF12263A,
    /** How big the shop mark prints. */
    val logoSize: LogoSize = LogoSize.MEDIUM,
    /** Where it sits in the header. */
    val logoPlace: LogoPlace = LogoPlace.RIGHT
) {
    companion object {
        val BAND_COLORS = listOf(
            BandColor("كحلي", 0xFF12263A),
            BandColor("حبري", 0xFF1F2A37),
            BandColor("أخضر", 0xFF2F6F4E),
            BandColor("عنابي", 0xFF7A2E2E),
            BandColor("برتقالي", 0xFFC05621),
            BandColor("رمادي", 0xFF4D6076)
        )

        /** The eight inks the sheet can be printed in, in the order the picker shows them. */
        val INK_COLORS = listOf(
            BandColor("كحلي", 0xFF12263A),
            BandColor("أسود", 0xFF1A1A1A),
            BandColor("طيني", 0xFFC05621),
            BandColor("زيتوني", 0xFF55663C),
            BandColor("عنابي", 0xFF7A2E2E),
            BandColor("رمادي دافئ", 0xFF7C7669),
            BandColor("أزرق", 0xFF2F5D8A),
            BandColor("بنفسجي", 0xFF5B3A8A)
        )

        /** What each template starts from; he can then change any switch. */
        fun of(template: SheetTemplate): SheetStyle = when (template) {
            SheetTemplate.CLASSIC -> SheetStyle(template = template)
            SheetTemplate.MODERN -> SheetStyle(template = template, amountBox = false, ruled = false)
            SheetTemplate.PLAIN -> SheetStyle(
                template = template,
                band = false, logo = false, address = false,
                amountBox = false, ruled = false, signature = false, terms = false
            )
        }
    }
}

/** The line the sheet ends with unless he edits it. */
const val DEFAULT_TERMS = "البضاعة المباعة لا تُرد ولا تُستبدل بعد 3 أيام، ويُرجى التحقق من الكميات عند الاستلام"
