package lb.kiral.fatura.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.Collator
import java.util.Locale
import lb.kiral.fatura.Money
import lb.kiral.fatura.Product
import lb.kiral.fatura.formatMoneyUi
import lb.kiral.fatura.ltr

/**
 * Arabic sorts by letter, not by code point: أ sits with ا, and ة with ه. A plain string sort puts
 * every alef form in a block of its own, which reads as a list with no order at all.
 */
private val arabic: Collator = Collator.getInstance(Locale("ar")).apply { strength = Collator.PRIMARY }

/** Search and sort on the letters themselves: tatweel and harakat are not part of a word's identity. */
internal fun normalizeArabic(value: String): String = buildString {
    value.forEach { ch ->
        when {
            ch == '\u0640' -> Unit
            ch.code in 0x064B..0x0652 -> Unit
            ch == 'أ' || ch == 'إ' || ch == 'آ' -> append('ا')
            ch == 'ة' -> append('ه')
            ch == 'ى' -> append('ي')
            else -> append(ch)
        }
    }
}.trim()

internal fun sortedProducts(products: List<Product>): List<Product> =
    products.sortedWith { a, b -> arabic.compare(a.name, b.name) }

/** The units he actually sells by; anything else can be typed. */
private val UNIT_PICKS = listOf("كغ", "لتر", "قطعة", "علبة", "متر", "كرتونة")

/**
 * المنتجات: the catalog he bills from. The same screen does both jobs — the destination in the bar,
 * where a tap edits a product, and the picker opened from an invoice, where a tap fills a line.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProductsScreen(
    products: List<Product>,
    onPick: (Product) -> Unit,
    onSave: (Product, Product?) -> Unit,
    onDelete: (Product) -> Unit,
    onBack: () -> Unit,
    picking: Boolean = false,
    draftMoney: Money = Money.USD
) {
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Product?>(null) }
    var adding by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Product?>(null) }

    confirmDelete?.let { doomed ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = Surface,
            shape = RoundedCornerShape(Dimens.cardRadius),
            title = { Text("حذف " + doomed.name + "؟", style = FaturaType.headlineMd) },
            text = { Text("رح ينحذف من المنتجات. الفواتير المحفوظة ما بتتأثر.", style = FaturaType.bodyMd, color = Muted) },
            confirmButton = {
                TextButton(onClick = { Sounds.done(); onDelete(doomed); confirmDelete = null }) {
                    Text("حذف", style = FaturaType.labelLg, color = Orange)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) {
                    Text("رجوع", style = FaturaType.labelLg, color = Muted)
                }
            }
        )
    }

    val needle = normalizeArabic(query)
    val matched = sortedProducts(products).filter {
        needle.isEmpty() || normalizeArabic(it.name).contains(needle, ignoreCase = true) ||
            normalizeArabic(it.unit).contains(needle, ignoreCase = true)
    }
    // An invoice is in one currency, so the picker offers the products priced in it and says plainly
    // how many it is holding back rather than adding a price in the wrong money.
    val shown = if (picking) matched.filter { it.money == draftMoney } else matched
    val hidden = if (picking) matched.size - shown.size else 0

    Box(modifier = Modifier.fillMaxSize().background(Paper)) {
        Column(modifier = Modifier.fillMaxSize()) {
            FaturaTopBar(
                title = if (picking) "اختيار منتج" else "المنتجات",
                onBack = onBack,
                trailing = {
                    Row(
                        modifier = Modifier
                            .height(44.dp)
                            .background(Orange, RoundedCornerShape(Dimens.fieldRadius))
                            .clickable { Sounds.tap(); adding = true }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("منتج جديد", style = FaturaType.small, color = Surface)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Outlined.Add, contentDescription = "منتج جديد", tint = Surface, modifier = Modifier.size(18.dp))
                    }
                }
            )

            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Dimens.gutter)
            ) {
                Spacer(Modifier.height(12.dp))
                SearchField(value = query, onValueChange = { query = it }, placeholder = "ابحث عن منتج أو وحدة")

                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (products.isEmpty()) "الكتالوغ فاضي" else "${shown.size} منتج",
                        style = FaturaType.small,
                        color = Muted,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Right
                    )
                    Text("مرتّبة أبجدياً", style = FaturaType.small, color = Muted)
                }
                Spacer(Modifier.height(8.dp))

                if (shown.isEmpty()) {
                    EmptyProducts(picking = picking, money = draftMoney)
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Surface, RoundedCornerShape(Dimens.cardRadius))
                            .border(1.dp, Line, RoundedCornerShape(Dimens.cardRadius))
                    ) {
                        shown.forEachIndexed { index, product ->
                            ProductRow(
                                product = product,
                                onClick = {
                                    Sounds.tap()
                                    if (picking) onPick(product) else editing = product
                                },
                                onLongClick = { confirmDelete = product }
                            )
                            if (index != shown.lastIndex) Hairline()
                        }
                    }
                }

                if (hidden > 0) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "$hidden منتج بعملة تانية، مخفي لأن الفاتورة بـ" +
                            if (draftMoney == Money.USD) "الدولار" else "الليرة",
                        style = FaturaType.small,
                        color = Muted,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Right
                    )
                }

                Spacer(Modifier.height(24.dp))
            }
        }

        if (adding || editing != null) {
            ProductSheet(
                initial = editing,
                money = draftMoney,
                onDismiss = { adding = false; editing = null },
                onSave = { value, replaced ->
                    Sounds.done()
                    onSave(value, replaced)
                    adding = false
                    editing = null
                }
            )
        }
    }
}

/** One line of the catalog: the name and its unit on the right, the price on its own on the left. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProductRow(product: Product, onClick: () -> Unit, onLongClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                product.name,
                style = FaturaType.titleMd,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Right,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                if (product.unit.isBlank()) "بلا وحدة" else product.unit,
                style = FaturaType.small,
                color = Muted,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Right
            )
            // Only when there is one: an empty description is a product with nothing to say, not a
            // blank line to look at.
            if (product.desc.isNotBlank()) {
                Text(
                    product.desc,
                    style = FaturaType.small,
                    color = Muted,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Right,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            formatMoneyUi(product.price, product.money),
            style = FaturaType.monoMd,
            color = Navy,
            textAlign = TextAlign.Left
        )
    }
}

@Composable
private fun EmptyProducts(picking: Boolean, money: Money) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface, RoundedCornerShape(Dimens.cardRadius))
            .border(1.dp, Line, RoundedCornerShape(Dimens.cardRadius))
            .padding(vertical = 28.dp, horizontal = Dimens.gutter),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(56.dp).background(Tint, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.Storefront, contentDescription = null, tint = Navy, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(
            if (picking) "ما في منتجات بـ" + (if (money == Money.USD) "الدولار" else "الليرة") + " بعد" else "ما في منتجات بعد",
            style = FaturaType.titleMd,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "أضف منتجاً باسمه وسعره ووحدته، وبعدها بتقدر تحطه بالفاتورة بضغطة.",
            style = FaturaType.bodyMd,
            color = Muted,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * The add/edit form, as a sheet from the bottom so the save button stays in view with the keyboard
 * up. [initial] is the product being edited, and it travels back out as the one it replaces.
 */
@Composable
private fun ProductSheet(
    initial: Product?,
    money: Money,
    onDismiss: () -> Unit,
    onSave: (Product, Product?) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var desc by remember { mutableStateOf(initial?.desc ?: "") }
    var priceText by remember { mutableStateOf(if (initial == null || initial.price == 0.0) "" else trimNumber(initial.price)) }
    var unit by remember { mutableStateOf(initial?.unit ?: "") }
    var currency by remember { mutableStateOf(initial?.money ?: money) }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().background(Navy.copy(alpha = 0.28f)).clickable { onDismiss() })
        // The sheet is bounded by the screen and lifts itself above the keyboard, so the save button
        // never ends up underneath the keys. Only the fields scroll; the actions stay put.
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .imePadding()
                .background(Surface, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.gutter).padding(top = 16.dp)
            ) {
                Text(
                    if (initial == null) "منتج جديد" else "تعديل المنتج",
                    style = FaturaType.headlineMd,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Right
                )
                Box(modifier = Modifier.size(36.dp).clickable { onDismiss() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Close, contentDescription = "إغلاق", tint = Muted, modifier = Modifier.size(18.dp))
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.gutter)
                    .padding(top = 8.dp, bottom = 8.dp)
            ) {
                Text("الاسم", style = FaturaType.small, color = Muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
                Spacer(Modifier.height(6.dp))
                FaturaField(value = name, onValueChange = { name = it }, placeholder = "مثال: دهان أبيض 20 لتر")

                Spacer(Modifier.height(12.dp))
                // Optional, and it is the line that appears under the name on the invoice, the same
                // way a line item already has one. Left empty, the sheet prints nothing there.
                Text("الوصف", style = FaturaType.small, color = Muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
                Spacer(Modifier.height(6.dp))
                FaturaField(value = desc, onValueChange = { desc = it }, placeholder = "اختياري، مثال: عبوة 20 لتر")

                Spacer(Modifier.height(12.dp))
                // The currency sits on the label line, next to the word it belongs to, so the price
                // keeps the full width and cannot be squeezed out of the sheet.
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "السعر",
                        style = FaturaType.small,
                        color = Muted,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Right
                    )
                    SegmentedControl(
                        options = Money.entries.map { it.label to (currency == it) },
                        onSelect = { index -> currency = Money.entries[index] }
                    )
                }
                Spacer(Modifier.height(6.dp))
                FaturaField(
                    value = priceText,
                    onValueChange = { priceText = it.filter { c -> c.isDigit() || c == '.' } },
                    placeholder = "0",
                    style = FaturaType.monoMd,
                    prefix = if (currency == Money.USD) "$" else "ل.ل",
                    align = TextAlign.Left
                )

                Spacer(Modifier.height(12.dp))
                Text("الوحدة", style = FaturaType.small, color = Muted, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
                Spacer(Modifier.height(6.dp))
                FaturaField(value = unit, onValueChange = { unit = it }, placeholder = "كغ، لتر، قطعة…")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    UNIT_PICKS.forEach { pick ->
                        val selected = unit == pick
                        Box(
                            modifier = Modifier
                                .heightIn(min = 32.dp)
                                .background(if (selected) Navy else Subtle, RoundedCornerShape(Dimens.chipRadius))
                                .clickable { unit = pick }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(pick, style = FaturaType.small, color = if (selected) Surface else Navy)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.gutter).padding(top = 4.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("إلغاء", style = FaturaType.labelLg, color = Muted)
                }
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(2f)) {
                    PrimaryButton(
                        text = if (initial == null) "أضف المنتج" else "حفظ التعديل",
                        onClick = {
                            val clean = name.trim()
                            if (clean.isNotEmpty()) {
                                onSave(
                                    Product(
                                        name = clean,
                                        price = priceText.toDoubleOrNull() ?: 0.0,
                                        unit = unit.trim(),
                                        money = currency,
                                        desc = desc.trim()
                                    ),
                                    initial
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}

/** 12.5 prints as "12.5", 150000 as "150000": the field is for editing, not for the sheet. */
private fun trimNumber(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()
