package lb.kiral.fatura.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lb.kiral.fatura.Customer
import lb.kiral.fatura.DocType
import lb.kiral.fatura.LineItem
import lb.kiral.fatura.Money
import lb.kiral.fatura.formatDate
import lb.kiral.fatura.formatMoney

@Composable
fun BuilderScreen() {
    var type by remember { mutableStateOf(DocType.INVOICE) }
    var money by remember { mutableStateOf(Money.USD) }
    var number by remember { mutableStateOf("0001") }
    var customer by remember { mutableStateOf(Customer("بقالة الأمل", "+961 70 412 890")) }
    var discount by remember { mutableStateOf("0") }
    var items by remember {
        mutableStateOf(
            listOf(
                LineItem("زيت زيتون بكر 1 لتر", 4, 15.0),
                LineItem("أرز بسمتي 5 كغ", 6, 12.5)
            )
        )
    }

    val subtotal = items.sumOf { it.total }
    val discountValue = discount.toDoubleOrNull() ?: 0.0
    val total = (subtotal - discountValue).coerceAtLeast(0.0)

    Column(modifier = Modifier.fillMaxSize().background(Paper)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("فاتورة جديدة", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = Navy)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Money.entries.forEach { option ->
                    Toggle(option.label, money == option) { money = option }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                DocType.entries.forEach { option ->
                    Toggle(option.title, type == option) { type = option }
                }
            }
            Spacer(Modifier.height(12.dp))

            FieldCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("رقم ال${type.title}", color = Muted, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = number,
                        onValueChange = { text -> number = text.filter { it.isDigit() }.take(6) },
                        singleLine = true,
                        modifier = Modifier.width(120.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            FieldCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(customer.name.ifBlank { "بلا زبون" }, fontSize = 18.sp, color = Navy)
                        if (customer.phone.isNotBlank()) {
                            Text(customer.phone, color = Muted, fontSize = 14.sp)
                        }
                    }
                    Button(
                        onClick = { },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Navy)
                    ) {
                        Text("اختيار زبون")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            FieldCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("التاريخ", color = Muted, modifier = Modifier.weight(1f))
                    Text(formatDate(System.currentTimeMillis()), color = Navy, fontSize = 18.sp)
                }
            }
            Spacer(Modifier.height(16.dp))

            Text("الأصناف", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Navy)
            Spacer(Modifier.height(8.dp))

            items.forEachIndexed { index, item ->
                ItemCard(
                    item = item,
                    money = money,
                    onName = { newName ->
                        items = items.toMutableList().also { it[index] = item.copy(name = newName) }
                    },
                    onQty = { newQty ->
                        items = items.toMutableList().also { it[index] = item.copy(qty = newQty.coerceAtLeast(1)) }
                    },
                    onPrice = { newPrice ->
                        items = items.toMutableList().also { it[index] = item.copy(unitPrice = newPrice) }
                    },
                    onDelete = { items = items.filterIndexed { i, _ -> i != index } }
                )
                Spacer(Modifier.height(10.dp))
            }

            Button(
                onClick = { items = items + LineItem() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Navy)
            ) {
                Text("+ صنف جديد")
            }
            Spacer(Modifier.height(16.dp))
        }

        Column(modifier = Modifier.fillMaxWidth().background(Color.White).padding(16.dp)) {
            TotalRow("المجموع", formatMoney(subtotal, money), big = false)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("خصم", color = Muted, modifier = Modifier.weight(1f))
                OutlinedTextField(
                    value = discount,
                    onValueChange = { text -> discount = text.filter { it.isDigit() || it == '.' } },
                    singleLine = true,
                    modifier = Modifier.width(110.dp)
                )
            }
            TotalRow("الإجمالي", formatMoney(total, money), big = true)
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Orange)
            ) {
                Text("معاينة ${type.title}", fontSize = 17.sp)
            }
        }
    }
}

@Composable
private fun Toggle(label: String, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) Navy else Color.White,
            contentColor = if (selected) Color.White else Navy
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(label, fontSize = 14.sp)
    }
}

@Composable
private fun FieldCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) { content() }
    }
}

@Composable
private fun ItemCard(
    item: LineItem,
    money: Money,
    onName: (String) -> Unit,
    onQty: (Int) -> Unit,
    onPrice: (Double) -> Unit,
    onDelete: () -> Unit
) {
    FieldCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = item.name,
                onValueChange = onName,
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "حذف",
                color = Muted,
                fontSize = 13.sp,
                modifier = Modifier.clickable { onDelete() }.padding(6.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                formatMoney(item.total, money),
                fontSize = 16.sp,
                color = Navy,
                modifier = Modifier.weight(1f)
            )
            Stepper(value = item.qty, onChange = onQty)
            Spacer(Modifier.width(10.dp))
            OutlinedTextField(
                value = if (item.unitPrice == 0.0) "" else item.unitPrice.toString(),
                onValueChange = { text -> onPrice(text.toDoubleOrNull() ?: 0.0) },
                singleLine = true,
                modifier = Modifier.width(110.dp)
            )
        }
    }
}

@Composable
private fun Stepper(value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Button(
            onClick = { onChange(value - 1) },
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Navy)
        ) {
            Text("-", fontSize = 18.sp)
        }
        Text(
            value.toString(),
            fontSize = 18.sp,
            color = Navy,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(44.dp)
        )
        Button(
            onClick = { onChange(value + 1) },
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Navy)
        ) {
            Text("+", fontSize = 18.sp)
        }
    }
}

@Composable
private fun TotalRow(label: String, value: String, big: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            color = if (big) Navy else Muted,
            fontSize = if (big) 18.sp else 15.sp,
            fontWeight = if (big) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            color = if (big) Orange else Navy,
            fontSize = if (big) 22.sp else 16.sp,
            fontWeight = if (big) FontWeight.Bold else FontWeight.Normal
        )
    }
}
