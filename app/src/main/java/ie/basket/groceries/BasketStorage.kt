package ie.basket.groceries

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class BasketStorage(context: Context) {
    private val preferences = context.getSharedPreferences("basket-data", Context.MODE_PRIVATE)

    fun load(): BasketState {
        val saved = preferences.getString("state", null) ?: return BasketData.initialState()
        val loaded = runCatching { decode(JSONObject(saved)) }.getOrElse { BasketData.initialState() }
        // The first app version shipped with a demonstration receipt and list. Clear that seed once
        // so an upgrade also opens on a genuinely empty basket.
        if (loaded.receipts.any { it.id == "example-dunnes-receipt" }) {
            val clean = BasketData.initialState().copy(
                selectedStore = loaded.selectedStore,
                themeId = loaded.themeId,
                customThemes = loaded.customThemes,
            )
            save(clean)
            return clean
        }
        return loaded
    }

    fun save(state: BasketState) {
        preferences.edit().putString("state", encode(state).toString()).apply()
    }

    private fun encode(state: BasketState): JSONObject = JSONObject().apply {
        put("shopping", JSONArray().apply {
            state.shopping.forEach { item ->
                put(JSONObject().put("id", item.id).put("quantity", item.quantity).put("checked", item.checked))
            }
        })
        put("groceries", JSONArray().apply {
            state.groceries.forEach { item ->
                put(JSONObject().put("id", item.id).put("name", item.name).put("lastPrice", item.lastPrice)
                    .put("store", item.store).put("purchases", item.purchases))
            }
        })
        put("receipts", JSONArray().apply {
            state.receipts.forEach { receipt ->
                put(JSONObject().apply {
                    put("id", receipt.id)
                    put("store", receipt.store)
                    put("branch", receipt.branch)
                    put("date", receipt.date)
                    put("promotions", receipt.promotions)
                    put("voucher", receipt.voucher)
                    put("photoName", receipt.photoName)
                    put("paidAmount", receipt.paidAmount ?: JSONObject.NULL)
                    put("imagePath", receipt.imagePath)
                    put("lines", JSONArray().apply {
                        receipt.lines.forEach { line ->
                            put(JSONObject().put("id", line.id).put("name", line.name).put("price", line.price)
                                .put("quantity", line.quantity))
                        }
                    })
                })
            }
        })
        put("storePrices", JSONObject().apply {
            state.storePrices.forEach { (store, prices) ->
                put(store, JSONObject().apply { prices.forEach { (id, price) -> put(id, price) } })
            }
        })
        put("selectedStore", state.selectedStore)
        put("budget", state.budget)
        put("themeId", state.themeId)
        put("customThemes", JSONArray().apply {
            state.customThemes.forEach { theme ->
                put(JSONObject().put("id", theme.id).put("name", theme.name).put("accent", theme.accent)
                    .put("background", theme.background).put("dark", theme.dark))
            }
        })
    }

    private fun decode(root: JSONObject): BasketState {
        val defaults = BasketData.initialState()
        val migratedIds = mutableMapOf<String, String>()
        val groceries = root.optJSONArray("groceries").toList { item ->
            val oldId = item.getString("id")
            val name = item.getString("name")
            val id = BasketData.idFor(name).ifBlank { oldId }
            migratedIds[oldId] = id
            Grocery(id, name, item.optDouble("lastPrice"), item.optString("store", "Dunnes Stores"), item.optInt("purchases"))
        }
        val shopping = root.optJSONArray("shopping").toList { item ->
            val oldId = item.getString("id")
            BasketLine(migratedIds[oldId] ?: oldId, item.optInt("quantity", 1), item.optBoolean("checked"))
        }
        val receipts = root.optJSONArray("receipts").toList { receipt ->
            val lines = receipt.optJSONArray("lines").toList { line ->
                val oldId = line.getString("id")
                val name = line.getString("name")
                val id = BasketData.idFor(name).ifBlank { oldId }
                migratedIds[oldId] = id
                ReceiptLine(id, name, line.optDouble("price"), line.optInt("quantity", 1))
            }
            GroceryReceipt(
                receipt.getString("id"), receipt.optString("store", "Dunnes Stores"), receipt.optString("branch"),
                receipt.optString("date"), lines, receipt.optDouble("promotions"), receipt.optDouble("voucher"),
                receipt.optString("photoName"),
                if (receipt.has("paidAmount") && !receipt.isNull("paidAmount")) receipt.optDouble("paidAmount") else null,
                receipt.optString("imagePath"),
            )
        }
        val prices = buildMap {
            val json = root.optJSONObject("storePrices") ?: JSONObject()
            json.keys().forEach { store ->
                val storeJson = json.optJSONObject(store) ?: JSONObject()
                put(store, buildMap {
                    storeJson.keys().forEach { id -> put(migratedIds[id] ?: id, storeJson.optDouble(id)) }
                })
            }
        }
        val themes = root.optJSONArray("customThemes").toList { theme ->
            BasketTheme(theme.getString("id"), theme.getString("name"), theme.getString("accent"),
                theme.getString("background"), theme.optBoolean("dark"))
        }
        return BasketState(
            shopping = shopping,
            groceries = groceries,
            receipts = receipts,
            storePrices = prices,
            selectedStore = root.optString("selectedStore", defaults.selectedStore),
            budget = root.optDouble("budget", defaults.budget),
            themeId = root.optString("themeId", defaults.themeId),
            customThemes = themes,
        )
    }

    private inline fun <T> JSONArray?.toList(block: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        return buildList {
            for (index in 0 until length()) {
                val value = optJSONObject(index) ?: continue
                runCatching { block(value) }.getOrNull()?.let(::add)
            }
        }
    }
}
