package ie.basket.groceries

import android.app.DatePickerDialog
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { BasketApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BasketApp() {
    val context = LocalContext.current
    val storage = remember { BasketStorage(context) }
    var data by remember { mutableStateOf(storage.load()) }
    var listText by rememberSaveable {
        mutableStateOf(data.shopping.joinToString("\n") { line ->
            val name = data.groceries.firstOrNull { it.id == line.id }?.name ?: line.id
            if (line.quantity > 1) "${line.quantity} $name" else name
        })
    }
    var storeMenu by remember { mutableStateOf(false) }
    var billDialog by remember { mutableStateOf(false) }
    var themeDialog by remember { mutableStateOf(false) }
    var customThemeDialog by remember { mutableStateOf(false) }
    var historyDialog by remember { mutableStateOf(false) }
    var billStore by remember { mutableStateOf(data.selectedStore) }
    var billDate by remember { mutableStateOf(today()) }
    var billAmount by remember { mutableStateOf("") }
    var billText by remember { mutableStateOf("") }
    var billPhotoName by remember { mutableStateOf("") }
    var billImagePath by remember { mutableStateOf("") }
    var billDetectedStore by remember { mutableStateOf<String?>(null) }
    var showScannedText by remember { mutableStateOf(false) }
    var scanBusy by remember { mutableStateOf(false) }
    val onlinePriceDrafts = remember { mutableStateMapOf<String, String>() }
    var priceLookupItemId by remember { mutableStateOf<String?>(null) }
    var priceLookupStore by remember { mutableStateOf(data.selectedStore) }
    var priceLookupQueue by remember { mutableStateOf<List<String>>(emptyList()) }

    fun commit(next: BasketState) {
        data = next
        storage.save(next)
    }

    fun showMessage(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    fun rememberStorePrice(itemId: String, store: String, price: Double) {
        val byStore = data.storePrices.toMutableMap()
        byStore[store] = byStore[store].orEmpty().toMutableMap().apply { put(itemId, price) }
        val groceries = data.groceries.map { if (it.id == itemId) it.copy(lastPrice = price, store = store) else it }
        commit(data.copy(storePrices = byStore, groceries = groceries))
        onlinePriceDrafts.remove(itemId)
    }

    fun advancePriceLookup() {
        priceLookupItemId = priceLookupQueue.firstOrNull()
        priceLookupQueue = priceLookupQueue.drop(1)
    }

    fun copyBillPhoto(uri: Uri): Pair<String, String> {
        val displayName = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "grocery-bill.jpg"
        val extension = displayName.substringAfterLast('.', "jpg").lowercase(Locale.ROOT)
            .filter { it.isLetterOrDigit() }.take(5).ifBlank { "jpg" }
        val folder = File(context.filesDir, "receipts").apply { mkdirs() }
        val destination = File(folder, "bill-${System.currentTimeMillis()}.$extension")
        context.contentResolver.openInputStream(uri)?.use { input ->
            destination.outputStream().use { output -> input.copyTo(output) }
        } ?: error("Could not read the selected bill")
        return displayName to destination.absolutePath
    }

    fun openBillForm() {
        billStore = data.selectedStore
        billDate = today()
        billAmount = ""
        billText = ""
        billPhotoName = ""
        billImagePath = ""
        billDetectedStore = null
        showScannedText = false
        billDialog = true
    }

    fun chooseBillDate() {
        val current = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(billDate) }.getOrNull() ?: Date()
        val calendar = Calendar.getInstance().apply { time = current }
        DatePickerDialog(context, { _, year, month, day ->
            billDate = "%04d-%02d-%02d".format(Locale.ROOT, year, month + 1, day)
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show()
    }

    val receiptPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            runCatching { copyBillPhoto(uri) }
                .onSuccess { (name, path) -> billPhotoName = name; billImagePath = path }
                .onFailure { showMessage("The photo could not be saved, but I’ll still try to read it") }
            scanBusy = true
            runCatching {
                val image = InputImage.fromFilePath(context, uri)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                recognizer.process(image)
                    .addOnSuccessListener { result ->
                        billText = result.text
                        val parsed = BasketData.parseReceipt(result.text)
                        BasketData.detectStore(result.text)?.let { store ->
                            billStore = store
                            billDetectedStore = store
                        }
                        parsed.total?.let { billAmount = "%.2f".format(Locale.US, it) }
                        showMessage("Found ${parsed.lines.size} item lines. Review before saving.")
                    }
                    .addOnFailureListener { showMessage("Could not read the photo. You can enter the bill amount and add text manually.") }
                    .addOnCompleteListener {
                        recognizer.close()
                        scanBusy = false
                    }
            }.onFailure {
                scanBusy = false
                showMessage("Could not open this photo")
            }
        }
    }

    val currentTheme = (BasketData.builtInThemes + data.customThemes)
        .firstOrNull { it.id == data.themeId } ?: BasketData.builtInThemes.first()

    BasketThemeFrame(currentTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(12.dp)) {
                                Icon(Icons.Filled.ShoppingBag, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(8.dp).size(20.dp))
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Basket", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                Text("Your store. Your list. Your total.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { historyDialog = true }) {
                            Icon(Icons.Filled.ReceiptLong, contentDescription = "Bill history")
                        }
                        IconButton(onClick = { themeDialog = true }) {
                            Icon(Icons.Filled.Palette, contentDescription = "Change appearance")
                        }
                    },
                )
            },
        ) { insets ->
            Column(
                Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                StorePicker(
                    selected = data.selectedStore,
                    expanded = storeMenu,
                    onExpand = { storeMenu = true },
                    onDismiss = { storeMenu = false },
                    onSelect = { store ->
                        onlinePriceDrafts.clear()
                        commit(data.copy(selectedStore = store))
                        storeMenu = false
                    },
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("What do you need?", fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    Text("Enter one item per line. Add a quantity if you need more than one.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }

                OutlinedTextField(
                    value = listText,
                    onValueChange = { listText = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    maxLines = 7,
                    label = { Text("Your grocery list") },
                    placeholder = { Text("Milk\n2 bananas\nBread") },
                    supportingText = { Text("Lines can also be separated with commas.", fontSize = 10.sp) },
                    shape = RoundedCornerShape(18.dp),
                )

                Button(onClick = {
                    val requested = parseShoppingList(listText)
                    if (requested.isEmpty()) {
                        showMessage("Type at least one grocery item")
                    } else {
                        val missingIds = requested.map { it.first.id }
                            .filter { data.storePrices[data.selectedStore]?.get(it) == null }
                        val known = data.groceries.associateBy { it.id }.toMutableMap()
                        requested.forEach { (item, _) ->
                            if (known[item.id] == null) known[item.id] = item.copy(store = data.selectedStore)
                        }
                        commit(data.copy(
                            shopping = requested.map { (item, quantity) -> BasketLine(item.id, quantity) },
                            groceries = known.values.sortedBy { it.name.lowercase(Locale.ROOT) },
                        ))
                        priceLookupStore = data.selectedStore
                        priceLookupItemId = missingIds.firstOrNull()
                        priceLookupQueue = missingIds.drop(1)
                    }
                }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp)) {
                    Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Price my list", fontWeight = FontWeight.SemiBold)
                }

                if (data.shopping.isEmpty()) {
                    EmptyListCard()
                } else {
                    val missing = data.shopping.count { data.storePrices[data.selectedStore]?.get(it.id) == null }
                    val total = data.shopping.sumOf { line ->
                        (data.storePrices[data.selectedStore]?.get(line.id) ?: 0.0) * line.quantity
                    }
                    PriceSummaryCard(total = total, missingCount = missing, store = data.selectedStore)
                    Text("ITEM PRICES", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                    data.shopping.forEach { line ->
                        val grocery = data.groceries.firstOrNull { it.id == line.id } ?: return@forEach
                        val savedPrice = data.storePrices[data.selectedStore]?.get(line.id)
                        PriceItemCard(
                            grocery = grocery,
                            quantity = line.quantity,
                            store = data.selectedStore,
                            savedPrice = savedPrice,
                            draft = onlinePriceDrafts[line.id].orEmpty(),
                            onDraft = { onlinePriceDrafts[line.id] = it },
                            onSearch = {
                                priceLookupStore = data.selectedStore
                                priceLookupQueue = emptyList()
                                priceLookupItemId = grocery.id
                            },
                            onSavePrice = {
                                val amount = onlinePriceDrafts[line.id].orEmpty().replace(',', '.').toDoubleOrNull()
                                if (amount == null || amount <= 0.0) showMessage("Enter a valid price")
                                else rememberStorePrice(line.id, data.selectedStore, amount)
                            },
                            onRemove = { commit(data.copy(shopping = data.shopping.filterNot { it.id == line.id })) },
                        )
                    }
                }

                OutlinedButton(onClick = ::openBillForm, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Add bill after shopping")
                }

                data.receipts.firstOrNull()?.let { recent ->
                    Text("Last bill · ${recent.store} · ${recent.date} · ${BasketData.money(recent.paid)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 3.dp))
                }
            }
        }
    }

    if (billDialog) {
        val parsed = BasketData.parseReceipt(billText)
        BillDialog(
            store = billStore,
            date = billDate,
            amount = billAmount,
            photoName = billPhotoName,
            detectedStore = billDetectedStore,
            scanBusy = scanBusy,
            itemCount = parsed.lines.size,
            text = billText,
            showText = showScannedText,
            onStore = { billStore = it },
            onDate = ::chooseBillDate,
            onAmount = { billAmount = it },
            onChoosePhoto = { receiptPicker.launch("image/*") },
            onToggleText = { showScannedText = !showScannedText },
            onText = { value ->
                billText = value
                BasketData.detectStore(value)?.let { detected -> billStore = detected; billDetectedStore = detected }
                if (billAmount.isBlank()) BasketData.parseReceipt(value).total?.let { billAmount = "%.2f".format(Locale.US, it) }
            },
            onDismiss = { billDialog = false },
            onSave = {
                val paid = billAmount.replace(',', '.').toDoubleOrNull() ?: parsed.total
                if (paid == null || paid <= 0.0) {
                    showMessage("Enter the amount paid")
                } else {
                    val receipt = GroceryReceipt(
                        id = "receipt-${System.currentTimeMillis()}",
                        store = billStore,
                        branch = "",
                        date = billDate,
                        lines = parsed.lines,
                        promotions = parsed.promotions,
                        voucher = parsed.voucher,
                        photoName = billPhotoName,
                        paidAmount = paid,
                        imagePath = billImagePath,
                    )
                    val groceries = data.groceries.associateBy { it.id }.toMutableMap()
                    parsed.lines.forEach { item ->
                        val previous = groceries[item.id]
                        groceries[item.id] = Grocery(
                            id = item.id,
                            name = item.name,
                            lastPrice = item.price,
                            store = billStore,
                            purchases = (previous?.purchases ?: 0) + item.quantity,
                        )
                    }
                    val storePrices = data.storePrices.toMutableMap()
                    storePrices[billStore] = storePrices[billStore].orEmpty().toMutableMap().apply {
                        parsed.lines.forEach { put(it.id, it.price) }
                    }
                    commit(data.copy(
                        shopping = emptyList(),
                        groceries = groceries.values.sortedBy { it.name.lowercase(Locale.ROOT) },
                        receipts = listOf(receipt) + data.receipts,
                        storePrices = storePrices,
                        selectedStore = billStore,
                    ))
                    listText = ""
                    billDialog = false
                    showMessage("Bill saved · ${parsed.lines.size} prices added to $billStore")
                }
            },
        )
    }

    if (themeDialog) {
        ThemeDialog(
            themes = BasketData.builtInThemes + data.customThemes,
            selectedId = data.themeId,
            onDismiss = { themeDialog = false },
            onSelect = { commit(data.copy(themeId = it.id)); themeDialog = false },
            onAdd = { themeDialog = false; customThemeDialog = true },
        )
    }

    if (customThemeDialog) {
        CustomThemeDialog(
            onDismiss = { customThemeDialog = false },
            onCreate = { name, accent ->
                val theme = BasketTheme("custom-${System.currentTimeMillis()}", name, accent, "#F5F4EE")
                commit(data.copy(customThemes = data.customThemes + theme, themeId = theme.id))
                customThemeDialog = false
            },
        )
    }

    if (historyDialog) {
        BillHistoryDialog(data.receipts, onDismiss = { historyDialog = false })
    }

    val lookupItem = priceLookupItemId?.let { id -> data.groceries.firstOrNull { it.id == id } }
    if (lookupItem != null) {
        RetailerPriceLookupDialog(
            store = priceLookupStore,
            itemName = lookupItem.name,
            onChoose = { option ->
                rememberStorePrice(lookupItem.id, priceLookupStore, option.price)
                advancePriceLookup()
            },
            onManualPrice = { amount ->
                rememberStorePrice(lookupItem.id, priceLookupStore, amount)
                advancePriceLookup()
            },
            onDismiss = {
                priceLookupItemId = null
                priceLookupQueue = emptyList()
            },
        )
    }
}

private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())

private fun parseShoppingList(raw: String): List<Pair<Grocery, Int>> {
    val merged = linkedMapOf<String, Pair<Grocery, Int>>()
    raw.split(Regex("[,\\n;]")).map(String::trim).filter(String::isNotBlank).forEach { rawLine ->
        val startsWithQuantity = Regex("^(\\d+)\\s*(?:x|×)?\\s+(.+)$", RegexOption.IGNORE_CASE).find(rawLine)
        val endsWithQuantity = Regex("^(.+?)\\s+(?:x|×)?(\\d+)$", RegexOption.IGNORE_CASE).find(rawLine)
        val quantity: Int
        val rawName: String
        if (startsWithQuantity != null) {
            quantity = startsWithQuantity.groupValues[1].toIntOrNull()?.coerceAtLeast(1) ?: 1
            rawName = startsWithQuantity.groupValues[2]
        } else if (endsWithQuantity != null) {
            rawName = endsWithQuantity.groupValues[1]
            quantity = endsWithQuantity.groupValues[2].toIntOrNull()?.coerceAtLeast(1) ?: 1
        } else {
            rawName = rawLine
            quantity = 1
        }
        val name = BasketData.cleanName(rawName)
        val id = BasketData.idFor(name)
        if (id.isNotBlank()) {
            val grocery = Grocery(id, name, 0.0, "")
            val existing = merged[id]
            merged[id] = grocery to (quantity + (existing?.second ?: 0))
        }
    }
    return merged.values.toList()
}

@Composable
private fun BasketThemeFrame(theme: BasketTheme, content: @Composable () -> Unit) {
    val primary = runCatching { Color(AndroidColor.parseColor(theme.accent)) }.getOrDefault(Color(0xFF486F56))
    val background = runCatching { Color(AndroidColor.parseColor(theme.background)) }.getOrDefault(Color(0xFFF5F4EE))
    val scheme = if (theme.dark) {
        darkColorScheme(primary = primary, onPrimary = Color(0xFF1E2B22), secondary = Color(0xFFB8CEB8),
            background = background, surface = Color(0xFF28332B), onSurface = Color(0xFFF0F2EC),
            onSurfaceVariant = Color(0xFFB1BCB0), surfaceVariant = Color(0xFF344137))
    } else {
        lightColorScheme(primary = primary, onPrimary = Color.White, secondary = primary, background = background,
            surface = Color(0xFFFFFEFA), onSurface = Color(0xFF1F2A24),
            onSurfaceVariant = Color(0xFF788179), surfaceVariant = Color(0xFFF0F0E8))
    }
    MaterialTheme(colorScheme = scheme) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
    }
}

@Composable
private fun StorePicker(
    selected: String,
    expanded: Boolean,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    Box {
        OutlinedButton(onClick = onExpand, shape = RoundedCornerShape(14.dp)) {
            Text("Shopping at", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            Spacer(Modifier.width(8.dp))
            Text(selected, fontWeight = FontWeight.SemiBold)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choose store")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
            BasketData.stores.forEach { store ->
                DropdownMenuItem(text = { Text(store) }, onClick = { onSelect(store) })
            }
        }
    }
}

@Composable
private fun EmptyListCard() {
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(Icons.Filled.ShoppingBag, contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(11.dp).size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Your list is empty", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("Add groceries above to see saved prices and a total.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun PriceSummaryCard(total: Double, missingCount: Int, store: String) {
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(if (missingCount == 0) "ESTIMATED TOTAL" else "TOTAL OF SAVED PRICES",
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = .8f), fontSize = 10.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text(BasketData.money(total), color = MaterialTheme.colorScheme.onPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(if (missingCount == 0) "All ${store} prices are available." else "$missingCount item${if (missingCount == 1) "" else "s"} still need a $store price; not included above.",
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = .9f), fontSize = 11.sp)
        }
    }
}

@Composable
private fun PriceItemCard(
    grocery: Grocery,
    quantity: Int,
    store: String,
    savedPrice: Double?,
    draft: String,
    onDraft: (String) -> Unit,
    onSearch: () -> Unit,
    onSavePrice: () -> Unit,
    onRemove: () -> Unit,
) {
    Card(shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(grocery.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("Qty $quantity · $store", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(if (savedPrice == null) "—" else BasketData.money(savedPrice * quantity),
                    fontSize = 15.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove ${grocery.name}", modifier = Modifier.size(18.dp))
                }
            }
            if (savedPrice != null) {
                Text("${BasketData.money(savedPrice)} each · from your $store bills or saved checks",
                    fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("Check $store’s online listing for this item", fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { onDraft(it.filter { char -> char.isDigit() || char == '.' || char == ',' }) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("Online price (€)") },
                        shape = RoundedCornerShape(12.dp),
                    )
                    IconButton(onClick = onSearch) {
                        Icon(Icons.Filled.OpenInNew, contentDescription = "Search ${grocery.name} at $store online")
                    }
                    TextButton(onClick = onSavePrice) { Text("Save") }
                }
            }
        }
    }
}

@Composable
private fun BillDialog(
    store: String,
    date: String,
    amount: String,
    photoName: String,
    detectedStore: String?,
    scanBusy: Boolean,
    itemCount: Int,
    text: String,
    showText: Boolean,
    onStore: (String) -> Unit,
    onDate: () -> Unit,
    onAmount: (String) -> Unit,
    onChoosePhoto: () -> Unit,
    onToggleText: () -> Unit,
    onText: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add bill", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Save the bill total and add its item prices to that store’s memory.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                StoreDropdownInDialog(store, onStore)
                if (detectedStore != null) Text("Detected $detectedStore from the bill.",
                    color = MaterialTheme.colorScheme.primary, fontSize = 11.sp)
                OutlinedButton(onClick = onDate, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Purchase date · $date")
                }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { onAmount(it.filter { char -> char.isDigit() || char == '.' || char == ',' }) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Amount paid (€)") },
                    shape = RoundedCornerShape(13.dp),
                )
                OutlinedButton(onClick = onChoosePhoto, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
                    if (scanBusy) CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (scanBusy) "Reading bill…" else "Upload bill photo")
                }
                if (photoName.isNotBlank()) Text("Attached: $photoName", fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (text.isNotBlank()) {
                    Text("$itemCount item lines found", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = onToggleText) { Text(if (showText) "Hide scanned text" else "Review scanned text") }
                    if (showText) OutlinedTextField(
                        value = text,
                        onValueChange = onText,
                        modifier = Modifier.fillMaxWidth().height(150.dp),
                        label = { Text("Receipt text") },
                        shape = RoundedCornerShape(13.dp),
                    )
                }
            }
        },
        confirmButton = { Button(onClick = onSave, enabled = !scanBusy) { Text("Save bill") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun StoreDropdownInDialog(selected: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
            Text("Store · $selected", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choose bill store")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            BasketData.stores.forEach { name -> DropdownMenuItem(text = { Text(name) }, onClick = { onSelect(name); expanded = false }) }
        }
    }
}

@Composable
private fun ThemeDialog(
    themes: List<BasketTheme>,
    selectedId: String,
    onDismiss: () -> Unit,
    onSelect: (BasketTheme) -> Unit,
    onAdd: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Appearance", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                themes.forEach { theme ->
                    val color = runCatching { Color(AndroidColor.parseColor(theme.accent)) }.getOrDefault(Color.Green)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onSelect(theme) }
                            .background(MaterialTheme.colorScheme.surfaceVariant).padding(11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(18.dp).clip(CircleShape).background(color))
                        Text(theme.name, modifier = Modifier.weight(1f).padding(start = 10.dp), fontSize = 13.sp)
                        if (theme.id == selectedId) Text("Selected", color = MaterialTheme.colorScheme.primary, fontSize = 10.sp)
                    }
                }
                TextButton(onClick = onAdd, modifier = Modifier.align(Alignment.End)) { Text("+ Add a theme") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun CustomThemeDialog(onDismiss: () -> Unit, onCreate: (String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var accent by rememberSaveable { mutableStateOf("#486F56") }
    val valid = runCatching { AndroidColor.parseColor(accent); true }.getOrDefault(false)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a theme") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedTextField(name, { name = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Theme name") })
                OutlinedTextField(accent, { accent = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Accent colour · hex") })
            }
        },
        confirmButton = { Button(onClick = { onCreate(name.trim(), accent) }, enabled = name.isNotBlank() && valid) { Text("Add theme") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun BillHistoryDialog(receipts: List<GroceryReceipt>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bill history", fontWeight = FontWeight.Bold) },
        text = {
            if (receipts.isEmpty()) {
                Text("Bills you add will appear here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Column(Modifier.height(340.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    receipts.forEach { receipt ->
                        Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(receipt.store, fontWeight = FontWeight.SemiBold)
                                    Text("${receipt.date} · ${receipt.lines.size} items", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(BasketData.money(receipt.paid), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun StoreDropdown(selected: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, shape = RoundedCornerShape(14.dp)) {
            Text("Shopping at", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            Spacer(Modifier.width(8.dp))
            Text(selected, fontWeight = FontWeight.SemiBold)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choose store")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            BasketData.stores.forEach { store -> DropdownMenuItem(text = { Text(store) }, onClick = { onSelect(store); expanded = false }) }
        }
    }
}
