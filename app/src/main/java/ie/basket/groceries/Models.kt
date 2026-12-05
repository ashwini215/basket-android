package ie.basket.groceries

import java.text.NumberFormat
import java.util.Locale

data class Grocery(
    val id: String,
    val name: String,
    val lastPrice: Double,
    val store: String,
    val purchases: Int = 0,
)

data class BasketLine(
    val id: String,
    val quantity: Int = 1,
    val checked: Boolean = false,
)

data class ReceiptLine(
    val id: String,
    val name: String,
    val price: Double,
    val quantity: Int = 1,
)

data class GroceryReceipt(
    val id: String,
    val store: String,
    val branch: String,
    val date: String,
    val lines: List<ReceiptLine>,
    val promotions: Double = 0.0,
    val voucher: Double = 0.0,
    val photoName: String = "",
) {
    val subtotal: Double get() = lines.sumOf { it.price * it.quantity }
    val paid: Double get() = (subtotal - promotions - voucher).coerceAtLeast(0.0)
    val savings: Double get() = promotions + voucher
}

data class BasketTheme(
    val id: String,
    val name: String,
    val accent: String,
    val background: String,
    val dark: Boolean = false,
)

data class BasketState(
    val shopping: List<BasketLine>,
    val groceries: List<Grocery>,
    val receipts: List<GroceryReceipt>,
    val storePrices: Map<String, Map<String, Double>>,
    val selectedStore: String,
    val budget: Double,
    val themeId: String,
    val customThemes: List<BasketTheme> = emptyList(),
)

data class ParsedReceipt(
    val lines: List<ReceiptLine>,
    val promotions: Double,
    val voucher: Double,
)

object BasketData {
    val stores = listOf("Dunnes Stores", "Tesco", "Lidl", "SuperValu", "Aldi")
    val builtInThemes = listOf(
        BasketTheme("sage", "Garden", "#486F56", "#F5F4EE"),
        BasketTheme("berry", "Berry", "#965772", "#F8F3F4"),
        BasketTheme("ocean", "Ocean", "#41718A", "#F1F5F5"),
        BasketTheme("night", "Night", "#91B993", "#202923", dark = true),
    )

    fun idFor(name: String): String = name.lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9]+"), "-")
        .trim('-')

    fun cleanName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("^[*#]+\\s*"), "")
            .replace(Regex("^(D/S|DS)\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
        return when (cleaned.uppercase(Locale.ROOT)) {
            "CHOC COOKIES" -> "Chocolate cookies"
            "BARRYS LOOSE", "BARRY'S LOOSE" -> "Barry’s loose tea"
            "GRINDER" -> "Spice grinder"
            "APPLE BAG" -> "Apple bag"
            else -> cleaned.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
        }
    }

    fun money(value: Double): String = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IE"))
        .format(value)

    fun initialState(): BasketState {
        val rawLines = listOf(
            "CHOC COOKIES" to 3.99,
            "DS OLIVE OIL" to 5.79,
            "D/S MILK" to 1.49,
            "BABY POTATOES" to 1.49,
            "BARRYS LOOSE" to 4.35,
            "D/S LARGE EGGS" to 1.85,
            "KITCHEN TOWEL" to 1.19,
            "D/S LARGE EGGS" to 5.35,
            "FINGER CHILLI" to 0.99,
            "DS GRINDER" to 1.69,
            "ALWAYS TOWELS" to 1.50,
            "APPLE BAG" to 2.19,
            "BANANAS" to 1.92,
            "TOMATOES" to 1.29,
            "TOMATOES" to 1.29,
            "TOOTHPASTE" to 8.00,
            "MOISTURISER" to 11.50,
            "SWEET POTATO" to 1.09,
            "SWEET POTATO" to 1.09,
            "ONION NET" to 0.99,
        )
        val receiptLines = rawLines.map { (rawName, price) ->
            val name = cleanName(rawName)
            ReceiptLine(idFor(name), name, price)
        }
        val groceries = receiptLines.groupBy { it.id }.map { (id, matching) ->
            val lastLine = matching.last()
            Grocery(id, lastLine.name, lastLine.price, "Dunnes Stores", matching.size)
        }
        val receipt = GroceryReceipt(
            id = "example-dunnes-receipt",
            store = "Dunnes Stores",
            branch = "Swan Centre",
            date = "",
            lines = receiptLines,
            promotions = 4.0,
            voucher = 10.0,
        )
        return BasketState(
            shopping = listOf("Milk", "Bananas", "Tomatoes", "Large eggs", "Olive oil", "Sweet potato", "Baby potatoes", "Finger chilli")
                .map { BasketLine(idFor(it)) },
            groceries = groceries,
            receipts = listOf(receipt),
            storePrices = mapOf("Dunnes Stores" to groceries.associate { it.id to it.lastPrice }),
            selectedStore = "Dunnes Stores",
            budget = 60.0,
            themeId = "sage",
        )
    }

    fun parseReceipt(text: String): ParsedReceipt {
        val lines = mutableListOf<ReceiptLine>()
        var promotions = 0.0
        var voucher = 0.0
        val amountAtEnd = Regex("^(.*?)(?:\\s+)(-?\\d+[.,]\\d{2})\\s*€?\\s*$")

        text.lineSequence().forEach { source ->
            val cleaned = source.trim().trimEnd('<', '>').replace("€", "").trim()
            val match = amountAtEnd.find(cleaned) ?: return@forEach
            val name = match.groupValues[1].trim()
            val amount = match.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return@forEach
            if (name.isBlank() || Regex("(?i)^(BAL|TOTAL|SUBTOTAL|CHANGE|CASH|CARD|VAT)\\b").containsMatchIn(name)) {
                return@forEach
            }
            if (name.contains("VOUCHER", ignoreCase = true) || name.contains("DISCOUNT", ignoreCase = true)) {
                if (amount > 0) voucher += amount else promotions += kotlin.math.abs(amount)
                return@forEach
            }
            if (name.contains("SAVER DEAL", ignoreCase = true) || amount < 0) {
                promotions += kotlin.math.abs(amount)
                return@forEach
            }
            val itemName = name.replace(
                Regex("^\\d+(?:\\.\\d+)?\\s*kg\\s*@\\s*\\d+(?:[.,]\\d{2})?\\s*/kg\\s*", RegexOption.IGNORE_CASE),
                "",
            )
            val normalizedName = cleanName(itemName)
            if (normalizedName.isNotBlank()) {
                lines += ReceiptLine(idFor(normalizedName), normalizedName, amount)
            }
        }
        return ParsedReceipt(lines, promotions, voucher)
    }
}
