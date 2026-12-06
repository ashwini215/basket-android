# Basket — Android grocery planner

Basket is a native Android app for logging grocery bills, building a reusable grocery list, and keeping a separate saved price for each store.

## Start with an empty basket

The app starts with no sample bills, groceries, shopping items, prices, or budget. If an older version of Basket is already installed with the bundled demonstration receipt, the app clears that demo data once when it opens. After that, bills and items you add are kept on your phone.

## Add a grocery bill

1. Tap **Add bill**.
2. Choose the purchase date from the calendar and enter the amount paid.
3. Optionally upload a photo of the bill. Basket reads the image on the phone, tries to identify the store and total, and extracts item names and prices where it can.
4. Review the store, amount, and scanned text. Correct anything that was misread, then save.

Saving a bill records the date and paid amount. Recognized item prices update the reusable grocery list and the price history for that bill’s store. You can save a bill total even when the photo has no readable item lines.

## Use store-specific prices

Choose Dunnes Stores, Tesco, Lidl, SuperValu, or Aldi from the store menu at the top. The shopping list and estimate use prices saved for that selected store only. Prices from another store are never substituted. Items with no saved price are marked unknown and are left out of the known-price subtotal.

Use **Check list prices online** or the search icon beside a grocery to open a store-focused web search. Enter the listing price you find and save it. The price is then remembered for that store and used in future estimates. Retailer listings are not automatically imported; prices may vary by branch, stock, and loyalty offers.

## Themes and local data

Use the palette button in the top bar to switch among Garden, Berry, Ocean, and Night. Choose **Add a theme** to name a theme and set its accent colour. Bills, grocery lists, store prices, and themes are stored locally on the phone. Receipt text recognition also runs locally.

## Build the APK on GitHub

The project includes `.github/workflows/android.yml`. GitHub Actions builds a debug APK on pushes to `main`, pull requests, or when started manually. To upload the project using GitHub’s website, no Windows Git installation is required:

1. Create an empty repository on GitHub.
2. Open the repository and choose **Add file → Upload files**.
3. Extract the project ZIP first. Upload the contents of the `basket-android` folder to the repository root, including `app`, `gradle`, and the Gradle files.
4. Add `.github/workflows/android.yml` at that exact path if the upload page does not include hidden `.github` folders.
5. Commit the uploaded files to the `main` branch.
6. Open **Actions**, select **Build Android app**, then choose **Run workflow** if a build has not started automatically.
7. Open the latest successful run and download the `basket-debug-apk` artifact. Extract its ZIP to get `app-debug.apk`.

The artifact is a debug APK for trying on a device; it is not a Play Store release build.

## Build locally on Windows

Open PowerShell in this project folder and run:

```powershell
.\gradlew.bat assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The project targets Android SDK 36 and uses JDK 17 or newer. Android Studio can install the SDK and JDK during setup.
