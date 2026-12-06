package ie.basket.groceries

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import java.text.SimpleDateFormat
import java.io.File
import java.util.Date
import java.util.Calendar
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { BasketApp() }
    }
}

private enum class AppPage(val label: String, val icon: ImageVector) {
    Overview("Home", Icons.Filled.Dashboard),
    Shopping("List", Icons.Filled.ShoppingCart),
    Pantry("Groceries", Icons.Filled.Inventory2),
    Receipts("Receipts", Icons.Filled.ReceiptLong),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BasketApp() {
    val context = LocalContext.current
    val storage = remember { BasketStorage(context) }
    var data by remember { mutableStateOf(storage.load()) }
    var page by rememberSaveable { mutableStateOf(AppPage.Overview) }
    var storeMenu by remember { mutableStateOf(false) }
    var themeDialog by remember { mutableStateOf(false) }
    var customThemeDialog by remember { mutableStateOf(false) }
    var receiptDialog by remember { mutableStateOf(false) }
    var addItemDialog by remember { mutableStateOf(false) }
    var priceDialog by remember { mutableStateOf(false) }
    var priceSearchGrocery by remember { mutableStateOf<Grocery?>(null) }
    var budgetDialog by remember { mutableStateOf(false) }

    var receiptStore by remember { mutableStateOf(data.selectedStore) }
    var receiptBranch by remember { mutableStateOf("") }
    var receiptDate by remember { mutableStateOf(today()) }
    var receiptAmount by remember { mutableStateOf("") }
    var receiptText by remember { mutableStateOf("") }
    var receiptVoucher by remember { mutableStateOf("") }
    var receiptPhotoName by remember { mutableStateOf("") }
    var receiptImagePath by remember { mutableStateOf("") }
    var receiptDetectedStore by remember { mutableStateOf<String?>(null) }
    var ocrBusy by remember { mutableStateOf(false) }

    val currentTheme = (BasketData.builtInThemes + data.customThemes)
        .firstOrNull { it.id == data.themeId } ?: BasketData.builtInThemes.first()

    fun commit(next: BasketState) {
        data = next
        storage.save(next)
    }

    fun update(transform: (BasketState) -> BasketState) = commit(transform(data))

    fun showMessage(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    fun startStoreSearch(item: Grocery) {
        val domain = when (data.selectedStore) {
            "Dunnes Stores" -> "dunnesstores.com"
            "Tesco" -> "tesco.ie"
            "Lidl" -> "lidl.ie"
            "SuperValu" -> "supervalu.ie"
            else -> "aldi.ie"
        }
        val query = Uri.encode("site:$domain ${item.name} price")
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$query")))
        }.onFailure { showMessage("No browser app is available") }
    }

    fun storeReceiptImage(uri: Uri): Pair<String, String> {
        val displayName = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "grocery-bill.jpg"
        val extension = displayName.substringAfterLast('.', "jpg").lowercase(Locale.ROOT)
            .filter { it.isLetterOrDigit() }.take(5).ifBlank { "jpg" }
        val directory = File(context.filesDir, "receipts").apply { mkdirs() }
        val destination = File(directory, "bill-${System.currentTimeMillis()}.$extension")
        context.contentResolver.openInputStream(uri)?.use { input ->
            destination.outputStream().use { output -> input.copyTo(output) }
        } ?: error("Could not read the selected bill")
        return displayName to destination.absolutePath
    }

    fun chooseReceiptDate() {
        val current = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(receiptDate) }.getOrNull() ?: Date()
        val calendar = Calendar.getInstance().apply { time = current }
        DatePickerDialog(context, { _, year, month, day ->
            receiptDate = "%04d-%02d-%02d".format(Locale.ROOT, year, month + 1, day)
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show()
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            runCatching { storeReceiptImage(uri) }
                .onSuccess { (name, path) -> receiptPhotoName = name; receiptImagePath = path }
                .onFailure { showMessage("Could not save this bill photo, but I’ll still try to read it") }
            ocrBusy = true
            runCatching {
                val image = InputImage.fromFilePath(context, uri)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                recognizer.process(image)
                    .addOnSuccessListener { result ->
                        receiptText = result.text
                        val parsed = BasketData.parseReceipt(result.text)
                        BasketData.detectStore(result.text)?.let { detected ->
                            receiptStore = detected
                            receiptDetectedStore = detected
                        }
                        parsed.total?.let { receiptAmount = "%.2f".format(Locale.US, it) }
                        receiptVoucher = if (parsed.voucher > 0) "%.2f".format(Locale.US, parsed.voucher) else ""
                        showMessage("Read ${parsed.lines.size} items${if (parsed.total != null) " and the bill total" else ""}. Review before saving.")
                    }
                    .addOnFailureListener { showMessage("Could not read this photo. You can paste the receipt text instead.") }
                    .addOnCompleteListener {
                        recognizer.close()
                        ocrBusy = false
                    }
            }.onFailure {
                ocrBusy = false
                showMessage("Could not open this photo")
            }
        }
    }

    BasketThemeFrame(currentTheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(11.dp)) {
                                Icon(Icons.Filled.ShoppingBag, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(8.dp).size(18.dp))
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("basket", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, lineHeight = 20.sp)
                                Text("your grocery planner", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                            }
                        }
                    },
                    actions = {
                        Box {
                            TextButton(onClick = { storeMenu = true }) {
                                Text(data.selectedStore, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                                Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choose store")
                            }
                            DropdownMenu(expanded = storeMenu, onDismissRequest = { storeMenu = false }) {
                                BasketData.stores.forEach { store ->
                                    DropdownMenuItem(text = { Text(store) }, onClick = {
                                        update { it.copy(selectedStore = store) }
                                        storeMenu = false
                                    })
                                }
                            }
                        }
                        IconButton(onClick = { themeDialog = true }) {
                            Icon(Icons.Filled.Palette, contentDescription = "Choose theme")
                        }
                        TextButton(onClick = {
                            receiptStore = data.selectedStore
                            receiptBranch = ""
                            receiptDate = today()
                            receiptAmount = ""
                            receiptText = ""
                            receiptVoucher = ""
                            receiptPhotoName = ""
                            receiptImagePath = ""
                            receiptDetectedStore = null
                            receiptDialog = true
                        }) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text("Add bill")
                        }
                    },
                )
            },
            bottomBar = {
                NavigationBar {
                    AppPage.entries.forEach { item ->
                        NavigationBarItem(
                            selected = page == item,
                            onClick = { page = item },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(item.label, fontSize = 10.sp) },
                        )
                    }
                }
            },
            floatingActionButton = {
                if (page == AppPage.Shopping || page == AppPage.Pantry) {
                    FloatingActionButton(onClick = { addItemDialog = true }) {
                        Icon(Icons.Filled.Add, contentDescription = "Add grocery")
                    }
                }
            },
        ) { insets ->
            Box(Modifier.padding(insets)) {
            val estimate = shoppingTotal(data)
            when (page) {
                AppPage.Overview -> OverviewScreen(
                    data = data,
                    estimate = estimate,
                    onNavigate = { page = it },
                    onAddBill = {
                        receiptStore = data.selectedStore
                        receiptBranch = ""
                        receiptDate = today()
                        receiptAmount = ""
                        receiptText = ""
                        receiptVoucher = ""
                        receiptPhotoName = ""
                        receiptImagePath = ""
                        receiptDetectedStore = null
                        receiptDialog = true
                    },
                    onToggle = { id -> update { old -> old.copy(shopping = old.shopping.map { line -> if (line.id == id) line.copy(checked = !line.checked) else line }) } },
                    onPriceCheck = { priceSearchGrocery = null; priceDialog = true },
                    onBudget = { budgetDialog = true },
                )
                AppPage.Shopping -> ShoppingScreen(
                    data = data,
                    estimate = estimate,
                    onToggle = { id -> update { old -> old.copy(shopping = old.shopping.map { line -> if (line.id == id) line.copy(checked = !line.checked) else line }) } },
                    onQuantity = { id, delta ->
                        update { old -> old.copy(shopping = old.shopping.mapNotNull { item ->
                            if (item.id != id) item else {
                                val next = item.quantity + delta
                                if (next <= 0) null else item.copy(quantity = next)
                            }
                        }) }
                    },
                    onRemove = { id -> update { it.copy(shopping = it.shopping.filterNot { line -> line.id == id }) } },
                    onPriceCheck = { priceSearchGrocery = null; priceDialog = true },
                )
                AppPage.Pantry -> PantryScreen(
                    data = data,
                    onAdd = { grocery ->
                        update { old ->
                            val existing = old.shopping.firstOrNull { it.id == grocery.id }
                            val shopping = if (existing == null) old.shopping + BasketLine(grocery.id)
                            else old.shopping.map { if (it.id == grocery.id) it.copy(quantity = it.quantity + 1, checked = false) else it }
                            old.copy(shopping = shopping)
                        }
                        showMessage("Added to your shopping list")
                    },
                    onSearchPrice = { grocery -> priceSearchGrocery = grocery; priceDialog = true },
                )
                AppPage.Receipts -> ReceiptsScreen(data.receipts)
            }
            }
        }
    }

    if (receiptDialog) {
        val parsed = BasketData.parseReceipt(receiptText)
        ReceiptDialog(
            store = receiptStore,
            branch = receiptBranch,
            date = receiptDate,
            amount = receiptAmount,
            text = receiptText,
            voucher = receiptVoucher,
            photoName = receiptPhotoName,
            detectedStore = receiptDetectedStore,
            parsing = ocrBusy,
            parsed = parsed,
            onStore = { receiptStore = it },
            onBranch = { receiptBranch = it },
            onAmount = { receiptAmount = it },
            onText = {
                receiptText = it
                BasketData.detectStore(it)?.let { detected -> receiptStore = detected; receiptDetectedStore = detected }
                if (receiptAmount.isBlank()) BasketData.parseReceipt(it).total?.let { total -> receiptAmount = "%.2f".format(Locale.US, total) }
            },
            onVoucher = { receiptVoucher = it },
            onChoosePhoto = { photoPicker.launch("image/*") },
            onPickDate = ::chooseReceiptDate,
            onDismiss = { receiptDialog = false },
            onSave = {
                val enteredAmount = receiptAmount.replace(',', '.').toDoubleOrNull() ?: parsed.total
                if (enteredAmount == null || enteredAmount <= 0.0) {
                    showMessage("Enter the bill amount or upload a bill with a readable total")
                } else {
                    val voucher = receiptVoucher.toDoubleOrNull() ?: parsed.voucher
                    val receipt = GroceryReceipt(
                        id = "receipt-${System.currentTimeMillis()}",
                        store = receiptStore,
                        branch = receiptBranch.trim(),
                        date = receiptDate,
                        lines = parsed.lines,
                        promotions = parsed.promotions,
                        voucher = voucher,
                        photoName = receiptPhotoName,
                        paidAmount = enteredAmount,
                        imagePath = receiptImagePath,
                    )
                    update { old ->
                        val groceryMap = old.groceries.associateBy { it.id }.toMutableMap()
                        parsed.lines.forEach { line ->
                            val oldGrocery = groceryMap[line.id]
                            groceryMap[line.id] = Grocery(
                                id = line.id,
                                name = line.name,
                                lastPrice = line.price,
                                store = receiptStore,
                                purchases = (oldGrocery?.purchases ?: 0) + line.quantity,
                            )
                        }
                        val storePrices = old.storePrices.toMutableMap()
                        val updatedPrices = storePrices[receiptStore].orEmpty().toMutableMap()
                        parsed.lines.forEach { updatedPrices[it.id] = it.price }
                        storePrices[receiptStore] = updatedPrices
                        old.copy(
                            groceries = groceryMap.values.sortedBy { it.name.lowercase() },
                            receipts = listOf(receipt) + old.receipts,
                            storePrices = storePrices,
                            selectedStore = receiptStore,
                        )
                    }
                    receiptDialog = false
                    page = AppPage.Receipts
                    showMessage(if (parsed.lines.isEmpty()) "Bill saved · add item lines later to grow this store’s grocery list" else "Bill saved · ${parsed.lines.size} items added to ${receiptStore} prices")
                }
            },
        )
    }

    if (addItemDialog) {
        AddGroceryDialog(
            data = data,
            onDismiss = { addItemDialog = false },
            onCreate = { name ->
                val normalized = BasketData.cleanName(name)
                val id = BasketData.idFor(normalized)
                val grocery = data.groceries.firstOrNull { it.id == id }
                    ?: Grocery(id, normalized, 0.0, data.selectedStore)
                val groceries = if (data.groceries.any { it.id == id }) data.groceries
                else data.groceries + grocery
                val existing = data.shopping.firstOrNull { it.id == id }
                val shopping = if (existing == null) data.shopping + BasketLine(id)
                else data.shopping.map { if (it.id == id) it.copy(quantity = it.quantity + 1, checked = false) else it }
                commit(data.copy(groceries = groceries, shopping = shopping))
                addItemDialog = false
                if (data.storePrices[data.selectedStore]?.get(id) == null) priceDialog = true
            },
            onAdd = { grocery ->
                val existing = data.shopping.firstOrNull { it.id == grocery.id }
                val shopping = if (existing == null) data.shopping + BasketLine(grocery.id)
                else data.shopping.map { if (it.id == grocery.id) it.copy(quantity = it.quantity + 1, checked = false) else it }
                commit(data.copy(shopping = shopping))
                addItemDialog = false
                if (data.storePrices[data.selectedStore]?.get(grocery.id) == null) priceDialog = true
            },
        )
    }

    if (priceDialog) {
        PriceCheckDialog(
            data = data,
            focusItem = priceSearchGrocery,
            onDismiss = { priceDialog = false; priceSearchGrocery = null },
            onSearch = ::startStoreSearch,
            onSave = { changes ->
                val byStore = data.storePrices.toMutableMap()
                val prices = byStore[data.selectedStore].orEmpty().toMutableMap()
                prices.putAll(changes)
                byStore[data.selectedStore] = prices
                commit(data.copy(storePrices = byStore))
                priceDialog = false
                priceSearchGrocery = null
                showMessage("Prices saved for ${data.selectedStore}")
            },
        )
    }

    if (themeDialog) {
        ThemeDialog(
            themes = BasketData.builtInThemes + data.customThemes,
            selectedId = data.themeId,
            onDismiss = { themeDialog = false },
            onSelect = { theme -> commit(data.copy(themeId = theme.id)); themeDialog = false },
            onAddTheme = { themeDialog = false; customThemeDialog = true },
        )
    }

    if (customThemeDialog) {
        CustomThemeDialog(
            onDismiss = { customThemeDialog = false },
            onCreate = { name, accent ->
                val theme = BasketTheme("custom-${System.currentTimeMillis()}", name, accent, "#F5F4EE")
                commit(data.copy(customThemes = data.customThemes + theme, themeId = theme.id))
                customThemeDialog = false
                showMessage("Theme added")
            },
        )
    }

    if (budgetDialog) {
        BudgetDialog(
            current = data.budget,
            onDismiss = { budgetDialog = false },
            onSave = { value -> commit(data.copy(budget = value)); budgetDialog = false },
        )
    }
}

private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())

private fun priceFor(data: BasketState, id: String): Pair<Double, String> {
    val saved = data.storePrices[data.selectedStore]?.get(id)
    if (saved != null) return saved to "Saved ${data.selectedStore} price"
    return 0.0 to "No ${data.selectedStore} price yet"
}

private fun shoppingTotal(data: BasketState): Double = data.shopping.filterNot { it.checked }.sumOf { item ->
    priceFor(data, item.id).first * item.quantity
}

private fun missingPriceCount(data: BasketState): Int = data.shopping
    .filterNot { it.checked }
    .count { data.storePrices[data.selectedStore]?.get(it.id) == null }

@Composable
private fun BasketThemeFrame(theme: BasketTheme, content: @Composable () -> Unit) {
    val primary = runCatching { Color(AndroidColor.parseColor(theme.accent)) }.getOrDefault(Color(0xFF486F56))
    val background = runCatching { Color(AndroidColor.parseColor(theme.background)) }.getOrDefault(Color(0xFFF5F4EE))
    val scheme = if (theme.dark) {
        darkColorScheme(
            primary = primary,
            onPrimary = Color(0xFF1E2B22),
            secondary = Color(0xFFB8CEB8),
            background = background,
            surface = Color(0xFF28332B),
            onSurface = Color(0xFFF0F2EC),
            onSurfaceVariant = Color(0xFFB1BCB0),
            surfaceVariant = Color(0xFF344137),
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            secondary = primary,
            background = background,
            surface = Color(0xFFFFFEFA),
            onSurface = Color(0xFF1F2A24),
            onSurfaceVariant = Color(0xFF788179),
            surfaceVariant = Color(0xFFF0F0E8),
        )
    }
    MaterialTheme(colorScheme = scheme) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            content()
        }
    }
}

@Composable
private fun ScreenColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

@Composable
private fun ScreenTitle(eyebrow: String, title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(eyebrow.uppercase(), color = MaterialTheme.colorScheme.primary, fontSize = 10.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.Bold, lineHeight = 29.sp)
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun StatTile(label: String, value: String, helper: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
            }
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 21.sp)
            Text(helper, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SectionCard(title: String, subtitle: String? = null, trailing: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(17.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
                }
                trailing?.invoke()
            }
            Spacer(Modifier.height(12.dp))
            Column(content = content)
        }
    }
}

@Composable
private fun OverviewScreen(
    data: BasketState,
    estimate: Double,
    onNavigate: (AppPage) -> Unit,
    onAddBill: () -> Unit,
    onToggle: (String) -> Unit,
    onPriceCheck: () -> Unit,
    onBudget: () -> Unit,
) {
    val open = data.shopping.filterNot { it.checked }
    ScreenColumn {
        ScreenTitle("Your basket", "A fresh start.", "Add bills as you shop. Basket will learn what you buy and what it costs at each store.")
        if (data.receipts.isEmpty() && data.groceries.isEmpty() && data.shopping.isEmpty()) {
            SectionCard(title = "Start with your first bill", subtitle = "Add the total and date, then upload a receipt photo. We’ll detect the store and read the items where possible.") {
                Button(onClick = onAddBill, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add your first bill")
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                StatTile("Known subtotal", BasketData.money(estimate), "${missingPriceCount(data)} prices unknown at ${data.selectedStore}", Icons.Filled.ShoppingCart, Modifier.weight(1f))
                StatTile("On your list", open.size.toString(), "Items to pick up", Icons.Filled.ShoppingBag, Modifier.weight(1f))
                StatTile("Master items", data.groceries.size.toString(), "From your bills", Icons.Filled.ReceiptLong, Modifier.weight(1f))
            }
            if (data.budget > 0.0) BudgetCard(data.budget, estimate, onBudget)
            else OutlinedButton(onClick = onBudget, modifier = Modifier.fillMaxWidth()) { Text("＋ Set a weekly budget") }
        }
        SectionCard(
            title = "Next shop",
            subtitle = "Prices are looked up separately for ${data.selectedStore}.",
            trailing = { TextButton(onClick = { onNavigate(AppPage.Shopping) }) { Text("Full list →", fontSize = 11.sp) } },
        ) {
            if (open.isEmpty()) EmptyMessage("Your list is clear", "Add a few groceries whenever you are ready.")
            else open.take(5).forEach { item ->
                val grocery = data.groceries.firstOrNull { it.id == item.id }
                if (grocery != null) GroceryRow(item, grocery, data, compact = true, onToggle = onToggle)
            }
            Divider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.surfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (missingPriceCount(data) == 0) "Estimated total" else "Known-price subtotal", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                Text(BasketData.money(estimate), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            if (missingPriceCount(data) > 0) {
                Text("${missingPriceCount(data)} item${if (missingPriceCount(data) == 1) "" else "s"} still need a ${data.selectedStore} price. Check online below.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, modifier = Modifier.padding(top = 5.dp))
            }
        }
        val last = data.receipts.firstOrNull()
        if (last != null) ReceiptSummaryCard(last, onClick = { onNavigate(AppPage.Receipts) })
        PriceCheckCard(data.selectedStore, onCheck = onPriceCheck)
    }
}

@Composable
private fun BudgetCard(budget: Double, estimate: Double, onEdit: () -> Unit) {
    SectionCard(
        title = "Weekly budget",
        trailing = { TextButton(onClick = onEdit, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) { Text("Edit", fontSize = 11.sp) } },
    ) {
        LinearProgressIndicator(
            progress = { if (budget <= 0) 0f else (estimate / budget).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        Spacer(Modifier.height(9.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${BasketData.money(estimate)} planned", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${BasketData.money((budget - estimate).coerceAtLeast(0.0))} left of ${BasketData.money(budget)}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun GroceryRow(
    line: BasketLine,
    grocery: Grocery,
    data: BasketState,
    compact: Boolean = false,
    onToggle: (String) -> Unit,
    onQuantity: ((String, Int) -> Unit)? = null,
    onRemove: ((String) -> Unit)? = null,
) {
    val (price, source) = priceFor(data, grocery.id)
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(checked = line.checked, onCheckedChange = { onToggle(line.id) }, modifier = Modifier.size(38.dp))
        Column(Modifier.weight(1f)) {
            Text(grocery.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                color = if (line.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Qty ${line.quantity} · $source", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!compact && onQuantity != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    TinyAction("−") { onQuantity(line.id, -1) }
                    Text(line.quantity.toString(), fontSize = 10.sp, modifier = Modifier.padding(horizontal = 6.dp))
                    TinyAction("+") { onQuantity(line.id, 1) }
                }
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(if (price > 0) BasketData.money(price * line.quantity) else "—", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            Text(if (price > 0) "${BasketData.money(price)} each" else "Add a price", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onRemove != null) IconButton(onClick = { onRemove(line.id) }, modifier = Modifier.size(30.dp)) {
            Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove ${grocery.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
        }
    }
}

@Composable
private fun TinyAction(label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(22.dp)) {
        Box(contentAlignment = Alignment.Center) { Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun ShoppingScreen(
    data: BasketState,
    estimate: Double,
    onToggle: (String) -> Unit,
    onQuantity: (String, Int) -> Unit,
    onRemove: (String) -> Unit,
    onPriceCheck: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val active = data.shopping.filter { !it.checked }.filter { line ->
        data.groceries.firstOrNull { it.id == line.id }?.name?.contains(query, true) == true
    }
    val done = data.shopping.filter { it.checked }.filter { line ->
        data.groceries.firstOrNull { it.id == line.id }?.name?.contains(query, true) == true
    }
    ScreenColumn {
        ScreenTitle("Ready when you are", "Your shopping list", "Prices and estimates use ${data.selectedStore} only. Unknown prices are not included in the subtotal.")
        SectionCard(
            title = "The next shop",
            subtitle = "${data.shopping.count { !it.checked }} to pick up · ${data.selectedStore} · ${missingPriceCount(data)} unknown prices",
            trailing = { Text(BasketData.money(estimate), fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        ) {
            OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Find a grocery") }, leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) })
            Spacer(Modifier.height(8.dp))
            if (active.isEmpty()) EmptyMessage("No matching groceries", "Add an item from your grocery history.")
            else active.forEach { item -> data.groceries.firstOrNull { it.id == item.id }?.let { grocery ->
                GroceryRow(item, grocery, data, onToggle = onToggle, onQuantity = onQuantity, onRemove = onRemove)
            } }
            if (done.isNotEmpty()) {
                Divider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.surfaceVariant)
                Text("Picked up · ${done.size}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                done.forEach { item -> data.groceries.firstOrNull { it.id == item.id }?.let { grocery ->
                    GroceryRow(item, grocery, data, onToggle = onToggle, onRemove = onRemove)
                } }
            }
        }
        PriceCheckCard(data.selectedStore, onCheck = onPriceCheck)
        Text("Known-price subtotal: ${BasketData.money(estimate)}. ${missingPriceCount(data)} items without a saved ${data.selectedStore} price are excluded. Search online below and save each found price.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
private fun PantryScreen(data: BasketState, onAdd: (Grocery) -> Unit, onSearchPrice: (Grocery) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    ScreenColumn {
        ScreenTitle("Built from your bills", "Your grocery cupboard", "One master grocery list, with a separate saved price for each store. Prices shown below are for ${data.selectedStore} only.")
        OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Search grocery history") }, leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) })
        if (data.groceries.isEmpty()) EmptyMessage("No groceries yet", "Save a receipt to start your master list.")
        data.groceries.filter { it.name.contains(query, true) }.forEach { grocery ->
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(grocery.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("${data.selectedStore} · ${if (data.storePrices[data.selectedStore]?.get(grocery.id) == null) "price not saved" else "price from your bills or online check"}", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        val storePrice = data.storePrices[data.selectedStore]?.get(grocery.id)
                        Text(storePrice?.let(BasketData::money) ?: "—", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onSearchPrice(grocery) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Filled.Search, contentDescription = "Search ${grocery.name} online", modifier = Modifier.size(17.dp))
                            }
                            TextButton(onClick = { onAdd(grocery) }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) { Text("+ Add", fontSize = 10.sp) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptsScreen(receipts: List<GroceryReceipt>) {
    ScreenColumn {
        ScreenTitle("Your grocery story", "Receipts, remembered", "Every saved bill updates your master list and price history.")
        if (receipts.isEmpty()) EmptyMessage("No receipts yet", "Add a receipt from the top of the screen to get started.")
        receipts.forEach { receipt ->
            SectionCard(
                title = "${receipt.store} · ${receipt.branch.ifBlank { "Grocery shop" }}",
                subtitle = buildString {
                    append(if (receipt.date.isBlank()) "Date not shown" else receipt.date)
                    append(" · ")
                    append(if (receipt.lines.isEmpty()) "Bill total only" else "${receipt.lines.size} item lines")
                },
                trailing = { Text(BasketData.money(receipt.paid), fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            ) {
                receipt.lines.forEach { line ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(line.name + if (line.quantity > 1) " × ${line.quantity}" else "", fontSize = 11.sp,
                            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(BasketData.money(line.price * line.quantity), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Divider(Modifier.padding(vertical = 9.dp), color = MaterialTheme.colorScheme.surfaceVariant)
                if (receipt.lines.isNotEmpty()) ReceiptTotal("Items", receipt.subtotal)
                if (receipt.promotions > 0) ReceiptTotal("Saver deal", -receipt.promotions)
                if (receipt.voucher > 0) ReceiptTotal("Voucher", -receipt.voucher)
                ReceiptTotal("Paid", receipt.paid, bold = true)
                if (receipt.photoName.isNotBlank()) Text("Bill photo saved: ${receipt.photoName}", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 5.dp))
            }
        }
    }
}

@Composable
private fun ReceiptTotal(label: String, amount: Double, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 10.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(if (amount < 0) "−${BasketData.money(kotlin.math.abs(amount))}" else BasketData.money(amount), fontSize = 10.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun ReceiptSummaryCard(receipt: GroceryReceipt, onClick: () -> Unit) {
    Card(onClick = onClick, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("LATEST SHOP · ${receipt.store.uppercase()}", color = MaterialTheme.colorScheme.onPrimary.copy(alpha = .72f), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(5.dp))
            Text(BasketData.money(receipt.paid), color = MaterialTheme.colorScheme.onPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("${receipt.branch} · ${if (receipt.date.isBlank()) "Date not shown" else receipt.date}", color = MaterialTheme.colorScheme.onPrimary.copy(alpha = .8f), fontSize = 10.sp)
            Spacer(Modifier.height(10.dp))
            Text(if (receipt.lines.isEmpty()) "Bill total saved · no item lines detected" else "${receipt.lines.size} item lines · ${BasketData.money(receipt.savings)} saved", color = MaterialTheme.colorScheme.onPrimary, fontSize = 10.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PriceCheckCard(store: String, onCheck: () -> Unit) {
    SectionCard(title = "Prices around you", subtitle = "Check listings for your chosen store, then save the price you find.") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            BasketData.stores.forEach { name ->
                Surface(shape = CircleShape, color = if (name == store) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                    Text(name, fontSize = 9.sp, color = if (name == store) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (name == store) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Text("Store searches open in your browser. Prices can vary by branch, stock and loyalty offer.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, lineHeight = 14.sp)
        Spacer(Modifier.height(10.dp))
        Button(onClick = onCheck, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(7.dp))
            Text("Check list prices online", fontSize = 12.sp)
        }
    }
}

@Composable
private fun EmptyMessage(title: String, detail: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Filled.ShoppingBag, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
        Spacer(Modifier.height(8.dp))
        Text(title, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, lineHeight = 14.sp)
    }
}

@Composable
private fun ReceiptDialog(
    store: String,
    branch: String,
    date: String,
    amount: String,
    text: String,
    voucher: String,
    photoName: String,
    detectedStore: String?,
    parsing: Boolean,
    parsed: ParsedReceipt,
    onStore: (String) -> Unit,
    onBranch: (String) -> Unit,
    onAmount: (String) -> Unit,
    onText: (String) -> Unit,
    onVoucher: (String) -> Unit,
    onChoosePhoto: () -> Unit,
    onPickDate: () -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a grocery bill", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Record the amount and date. Add a bill photo to detect the store and build its item-price list.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                StoreDropdown(store, onStore, label = "Store")
                Text(
                    detectedStore?.let { "Detected $it from the bill — change the store above if needed." }
                        ?: "We’ll try to detect the store from your uploaded bill.",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 10.sp,
                )
                OutlinedTextField(branch, onBranch, label = { Text("Branch or note") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedButton(onClick = onPickDate, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Purchase date · $date")
                }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { onAmount(it.filter { c -> c.isDigit() || c == '.' || c == ',' }) },
                    label = { Text("Bill amount paid (€)") },
                    placeholder = { Text("0.00") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                OutlinedButton(onClick = onChoosePhoto, modifier = Modifier.fillMaxWidth()) {
                    if (parsing) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (parsing) "Reading bill photo…" else "Upload bill photo · detect store and items", fontSize = 11.sp)
                }
                if (photoName.isNotBlank()) Text("Bill attached: $photoName", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                OutlinedTextField(
                    text, onText, modifier = Modifier.fillMaxWidth().height(150.dp),
                    label = { Text("Review or correct scanned bill text") },
                    placeholder = { Text("MILK                 1.49\nSAVER DEAL          -4.00\nDISCOUNT VOUCHER    10.00", fontSize = 10.sp) },
                    supportingText = { Text("Scanning runs on the phone. Correct item names or prices here before saving.", fontSize = 9.sp) },
                )
                OutlinedTextField(voucher, onVoucher, label = { Text("Voucher (€)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                if (text.isNotBlank()) {
                    Text("${parsed.lines.size} item lines · ${parsed.total?.let { BasketData.money(it) } ?: "bill total not detected"} · ${BasketData.money(parsed.promotions + parsed.voucher)} detected savings",
                        color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = { Button(onClick = onSave, enabled = !parsing) { Text("Save bill") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun StoreDropdown(selected: String, onSelect: (String) -> Unit, label: String = "Store") {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: $selected", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            BasketData.stores.forEach { store -> DropdownMenuItem(text = { Text(store) }, onClick = { onSelect(store); expanded = false }) }
        }
    }
}

@Composable
private fun AddGroceryDialog(data: BasketState, onDismiss: () -> Unit, onCreate: (String) -> Unit, onAdd: (Grocery) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to your list", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth().height(400.dp)) {
                OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Find a grocery") })
                Spacer(Modifier.height(8.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.weight(1f)) {
                    items(data.groceries.filter { it.name.contains(query, true) }.take(30), key = { it.id }) { item ->
                        Row(Modifier.fillMaxWidth().clickable { onAdd(item) }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.name, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                val storePrice = data.storePrices[data.selectedStore]?.get(item.id)
                                Text(storePrice?.let { "${data.selectedStore} · ${BasketData.money(it)}" } ?: "No ${data.selectedStore} price yet",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp)
                            }
                            TextButton(onClick = { onAdd(item) }) { Text("Add") }
                        }
                        Divider(color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
                if (query.isNotBlank() && data.groceries.none { it.name.equals(query, true) }) {
                    TextButton(onClick = { onCreate(query) }, modifier = Modifier.align(Alignment.End)) { Text("+ Create ‘$query’") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun PriceCheckDialog(data: BasketState, focusItem: Grocery?, onDismiss: () -> Unit, onSearch: (Grocery) -> Unit, onSave: (Map<String, Double>) -> Unit) {
    val targetLines = focusItem?.let { listOf(BasketLine(it.id)) } ?: data.shopping.filterNot { it.checked }
    val draft = remember(data.selectedStore, data.shopping, data.storePrices, focusItem?.id) {
        mutableStateMapOf<String, String>().apply {
            targetLines.forEach { line ->
                val price = data.storePrices[data.selectedStore]?.get(line.id)
                put(line.id, price?.toString().orEmpty())
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (focusItem == null) "Check ${data.selectedStore} prices" else "${data.selectedStore}: ${focusItem.name}", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth().height(420.dp)) {
                Text("Search opens store-focused results. Enter the listing price here to save it.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                Spacer(Modifier.height(8.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    items(targetLines, key = { it.id }) { line ->
                        val grocery = data.groceries.firstOrNull { it.id == line.id } ?: return@items
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(grocery.name, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val savedPrice = data.storePrices[data.selectedStore]?.get(grocery.id)
                                Text(savedPrice?.let { "Saved here · ${BasketData.money(it)}" } ?: "No ${data.selectedStore} price · search online",
                                    fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onSearch(grocery) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Filled.OpenInNew, contentDescription = "Search ${grocery.name}", modifier = Modifier.size(16.dp))
                            }
                            OutlinedTextField(
                                value = draft[grocery.id].orEmpty(),
                                onValueChange = { draft[grocery.id] = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                                modifier = Modifier.width(82.dp), singleLine = true,
                                label = { Text("€ price", fontSize = 8.sp) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val changes = draft.mapNotNull { (id, value) -> value.replace(',', '.').toDoubleOrNull()?.let { id to it } }.toMap()
                onSave(changes)
            }) { Text("Save prices") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeDialog(themes: List<BasketTheme>, selectedId: String, onDismiss: () -> Unit, onSelect: (BasketTheme) -> Unit, onAddTheme: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pick a mood", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                themes.forEach { theme ->
                    val color = runCatching { Color(AndroidColor.parseColor(theme.accent)) }.getOrDefault(Color.Green)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onSelect(theme) }
                            .border(if (theme.id == selectedId) 2.dp else 1.dp, if (theme.id == selectedId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                            .padding(11.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(18.dp).clip(CircleShape).background(color))
                        Text(theme.name, modifier = Modifier.weight(1f).padding(start = 10.dp), fontWeight = FontWeight.Medium, fontSize = 12.sp)
                        if (theme.id == selectedId) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                    }
                }
                TextButton(onClick = onAddTheme, modifier = Modifier.align(Alignment.End)) { Text("+ Add a theme") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomThemeDialog(onDismiss: () -> Unit, onCreate: (String, String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var accent by rememberSaveable { mutableStateOf("#486F56") }
    val swatches = listOf("#486F56", "#965772", "#41718A", "#B46E42", "#657B45", "#655D9B", "#C25745", "#303B34")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create a theme", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Give it a name and pick an accent colour.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                OutlinedTextField(name, { name = it.take(22) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Theme name") })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    swatches.forEach { hex ->
                        val color = Color(AndroidColor.parseColor(hex))
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(color)
                                .border(if (accent == hex) 3.dp else 1.dp, if (accent == hex) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surface, CircleShape)
                                .clickable { accent = hex },
                            contentAlignment = Alignment.Center,
                        ) { if (accent == hex) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(17.dp)) }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { if (name.isNotBlank()) onCreate(name.trim(), accent) }, enabled = name.isNotBlank()) { Text("Add theme") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun BudgetDialog(current: Double, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    var value by rememberSaveable { mutableStateOf(current.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Weekly grocery budget", fontWeight = FontWeight.Bold) },
        text = { OutlinedTextField(value, { value = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
            modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Budget in euros") }) },
        confirmButton = { Button(onClick = { value.replace(',', '.').toDoubleOrNull()?.let(onSave) }) { Text("Save budget") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
