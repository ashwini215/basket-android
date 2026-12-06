package ie.basket.groceries

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONTokener
import java.util.Locale

internal data class OnlinePriceOption(val name: String, val price: Double)

@Composable
internal fun RetailerPriceLookupDialog(
    store: String,
    itemName: String,
    onChoose: (OnlinePriceOption) -> Unit,
    onManualPrice: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = remember(store, itemName) { mutableStateListOf<OnlinePriceOption>() }
    var loading by remember(store, itemName) { mutableStateOf(true) }
    var pageMessage by remember(store, itemName) { mutableStateOf("Searching the $store website…") }
    var manualPrice by remember(store, itemName) { mutableStateOf("") }
    val startUrl = remember(store, itemName) { retailerStartUrl(store, itemName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Online price · $itemName", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier.heightIn(max = 570.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Prices found on $store. Choose the matching product and pack size.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)

                key(store, itemName) {
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().height(180.dp),
                        factory = { viewContext ->
                            createRetailerWebView(
                                context = viewContext,
                                store = store,
                                itemName = itemName,
                                startUrl = startUrl,
                                onPageText = { text ->
                                    val found = parseOnlinePriceOptions(text, itemName)
                                    options.clear()
                                    options.addAll(found)
                                    loading = false
                                    pageMessage = if (found.isEmpty()) {
                                        "No price cards were readable. You can enter the price shown on the store page below."
                                    } else {
                                        "${found.size} matching product${if (found.size == 1) "" else "s"} found"
                                    }
                                },
                                onStatus = { message -> pageMessage = message },
                            )
                        },
                        update = { },
                    )
                }

                if (loading) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(pageMessage, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    Text(pageMessage, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                options.forEach { option ->
                    Card(
                        onClick = { onChoose(option) },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(option.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text("From the $store online listing", fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(BasketData.money(option.price), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                if (!loading) {
                    OutlinedTextField(
                        value = manualPrice,
                        onValueChange = { manualPrice = it.filter { char -> char.isDigit() || char == '.' || char == ',' } },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Enter listed price (€)") },
                        shape = RoundedCornerShape(12.dp),
                    )
                }
            }
        },
        confirmButton = {
            val amount = manualPrice.replace(',', '.').toDoubleOrNull()
            Button(onClick = { amount?.takeIf { it > 0.0 }?.let(onManualPrice) }, enabled = !loading && amount != null && amount > 0.0) {
                Text("Use price")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Skip") } },
    )
}

private fun retailerStartUrl(store: String, itemName: String): String {
    val query = java.net.URLEncoder.encode(itemName, Charsets.UTF_8.name())
    return when (store) {
        "Tesco" -> "https://www.tesco.ie/shop/en-IE/search?query=$query"
        // rsid 258 is the Dunnes grocery store shown in the user's example link.
        "Dunnes Stores" -> if (BasketData.idFor(itemName) == "banana") {
            "https://www.dunnesstoresgrocery.com/sm/delivery/rsid/258/categories/fresh-fruit/bananas-id-50069"
        } else {
            "https://www.dunnesstoresgrocery.com/sm/delivery/rsid/258"
        }
        "SuperValu" -> "https://shop.supervalu.ie/sm/delivery/rsid/314"
        "Lidl" -> "https://www.lidl.ie/c/grocery-range/s10021044"
        else -> "https://www.aldi.ie/"
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createRetailerWebView(
    context: Context,
    store: String,
    itemName: String,
    startUrl: String,
    onPageText: (String) -> Unit,
    onStatus: (String) -> Unit,
): WebView = WebView(context).apply {
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.loadsImagesAutomatically = false
    settings.blockNetworkImage = true
    setBackgroundColor(android.graphics.Color.TRANSPARENT)
    val hasDirectSearch = store == "Tesco" || startUrl.contains("/categories/")
    var searchAttempted = hasDirectSearch

    fun readVisiblePage(view: WebView) {
        view.evaluateJavascript("document.body ? document.body.innerText : ''") { encoded ->
            val pageText = runCatching { JSONTokener(encoded ?: "\"\"").nextValue() as? String }.getOrNull().orEmpty()
            if (pageText.isBlank()) onStatus("Waiting for the $store product listing…") else onPageText(pageText)
        }
    }

    webViewClient = object : WebViewClient() {
        override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
            super.onReceivedError(view, request, error)
            if (request?.isForMainFrame == true) {
                onStatus("Could not load the $store page. Try again or enter its listed price.")
                onPageText("")
            }
        }

        override fun onPageFinished(view: WebView, url: String) {
            super.onPageFinished(view, url)
            if (!searchAttempted) {
                searchAttempted = true
                val query = org.json.JSONObject.quote(itemName)
                val script = """
                    (function(q) {
                      const fields = Array.from(document.querySelectorAll('input'));
                      const input = fields.find(x => /search/i.test((x.placeholder || '') + ' ' + (x.getAttribute('aria-label') || '') + ' ' + (x.name || '')));
                      if (!input) return 'NO_SEARCH_FIELD';
                      input.focus();
                      const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
                      setter.call(input, q);
                      input.dispatchEvent(new Event('input', { bubbles: true }));
                      input.dispatchEvent(new Event('change', { bubbles: true }));
                      const button = Array.from(document.querySelectorAll('button,[role=button],input[type=submit]'))
                        .find(x => /search/i.test((x.innerText || '') + ' ' + (x.getAttribute('aria-label') || '') + ' ' + (x.value || '')));
                      if (button) button.click();
                      else if (input.form && input.form.requestSubmit) input.form.requestSubmit();
                      else input.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', keyCode: 13, which: 13, bubbles: true }));
                      return 'SEARCH_SUBMITTED';
                    })($query)
                """.trimIndent()
                view.evaluateJavascript(script) { result ->
                    val submission = runCatching { JSONTokener(result ?: "\"\"").nextValue() as? String }.getOrNull()
                    if (submission == "NO_SEARCH_FIELD") {
                        onStatus("Opening the $store catalogue…")
                        view.postDelayed({ readVisiblePage(view) }, 1400)
                    } else {
                        onStatus("Searching the $store website…")
                        view.postDelayed({ readVisiblePage(view) }, 1800)
                    }
                }
            } else {
                onStatus("Reading prices from $store…")
                view.postDelayed({ readVisiblePage(view) }, 1200)
            }
        }
    }
    loadUrl(startUrl)
}

private fun parseOnlinePriceOptions(pageText: String, query: String): List<OnlinePriceOption> {
    val lines = pageText.replace('\r', '\n').lineSequence().map { it.trim() }
        .filter { it.isNotBlank() }.toList()
    val inlinePrice = Regex("""^\s*[•*\-]?\s*(.{2,120}?),\s*€\s*(\d+[.,]\d{2})(?:\s.*)?$""")
    val standalonePrice = Regex("""^€\s*(\d+[.,]\d{2})$""")
    val queryWords = query.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+"))
        .filter { it.length >= 3 }
    val options = linkedMapOf<String, OnlinePriceOption>()

    lines.forEach { rawLine ->
        val line = rawLine.removePrefix("## ").removePrefix("### ").trim()
        val inline = inlinePrice.find(line)
        if (inline != null) {
            val name = inline.groupValues[1].trim().trimStart('*', '•', '-', '#').trim()
            val amount = inline.groupValues[2].replace(',', '.').toDoubleOrNull()
            if (amount != null && amount > 0.0 && name.isProductTitle()) {
                val option = OnlinePriceOption(name, amount)
                options["${name.lowercase(Locale.ROOT)}|$amount"] = option
            }
        }
    }
    if (options.isNotEmpty()) return options.values.take(10)

    lines.forEachIndexed { index, rawLine ->
        val line = rawLine.removePrefix("## ").removePrefix("### ").trim()
        val standalone = standalonePrice.matchEntire(line) ?: return@forEachIndexed
        val amount = standalone.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@forEachIndexed
        val title = (1..minOf(10, index)).asSequence()
            .map { lines[index - it].removePrefix("## ").removePrefix("### ").trim() }
            .firstOrNull { prior ->
                prior.isProductTitle() && (queryWords.isEmpty() || queryWords.any { prior.contains(it, ignoreCase = true) })
            } ?: return@forEachIndexed
        val option = OnlinePriceOption(title.trimStart('*', '•', '-', '#').trim(), amount)
        options["${title.lowercase(Locale.ROOT)}|$amount"] = option
    }
    return options.values.take(10)
}

private fun String.isProductTitle(): Boolean {
    val value = trim().lowercase(Locale.ROOT)
    val excluded = listOf("search results", "filters", "relevance", "quantity controls", "add to", "€", "showing ", "sort by")
    return value.length in 3..120 && excluded.none(value::startsWith) && !value.matches(Regex("[0-9., /]+"))
}
