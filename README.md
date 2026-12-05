# Basket — Android grocery planner

Basket is a native Android app for planning a grocery shop, recording receipts and keeping a master list of grocery prices.

## Open and run

1. Install Android Studio and its Android SDK.
2. Open this `basket-android` folder in Android Studio.
3. Let Gradle sync and install Android SDK Platform 36 if prompted.
4. Start an emulator or connect an Android phone with USB debugging enabled, then press **Run**.

The project uses JDK 17 or newer, Android Gradle Plugin 9.4.1, Gradle 9.6.0, Kotlin 2.4.21 and Jetpack Compose. Android Studio includes a suitable JDK. The first sync downloads Gradle and the app libraries.

To build a debug APK from the project folder on Windows:

```powershell
.\gradlew.bat assembleDebug
```

The APK is created at `app/build/outputs/apk/debug/app-debug.apk`.

## Build the APK on GitHub

The repository includes a GitHub Actions workflow at `.github/workflows/android.yml`. It builds a debug APK whenever you push to `main`, open a pull request, or manually start the workflow. The APK is saved as a GitHub Actions artifact for 30 days.

1. Push this project to a GitHub repository using the steps below.
2. Open the repository on GitHub and select the **Actions** tab. If GitHub asks, choose **I understand my workflows, go ahead and enable them**.
3. Open **Build Android app**. To build immediately without making a new commit, choose **Run workflow**, select `main`, and confirm. A push to `main` starts a build automatically.
4. Open the latest run and wait for the green check mark.
5. On the run summary page, download the `basket-debug-apk` artifact. Extract the downloaded ZIP to get `app-debug.apk`.

The APK is a debug build for installing and trying the app. It is not a signed release for Google Play.

## What it does

- Starts with the attached Dunnes Stores Swan Centre receipt: 20 purchase lines, €4.00 saver deal, €10.00 voucher and €45.04 paid. The date is blank because it is not visible on the receipt.
- Builds a master grocery list from saved bills, remembering the latest price and purchase count.
- Lets you add groceries, adjust quantities, mark items picked up, set a budget and see a planned total.
- Scans a receipt photo with on-device text recognition. Review or correct the detected text before saving; receipt layouts can make OCR imperfect.
- Offers Garden, Berry, Ocean and Night palettes, plus an option to add a named theme with a chosen accent colour.
- Opens store-focused web searches for Dunnes, Tesco, Lidl, SuperValu and Aldi. Enter the price you find to save it for that store. Prices are not automatically read from retailer sites, and some listings depend on branch, stock or loyalty offers.

Receipts, list items, prices and themes are stored locally on the phone using app preferences. Receipt OCR is processed on the device. Price searches open in the browser.

## Add the project to GitHub

### Option A: GitHub website

1. Sign in to [GitHub](https://github.com) and choose **New repository**.
2. Name it `basket-android`; choose Public or Private.
3. Leave **Add a README**, **.gitignore** and **license** unchecked because the project already contains its README and `.gitignore`.
4. Create the repository.
5. On the new repository page, choose **Add file → Upload files**.
6. Open this `basket-android` folder in File Explorer, select its contents (including the `app`, `gradle` folders and the Gradle files), and drag them into GitHub’s upload area. Do not upload the parent `outputs` folder.
7. Enter a commit message such as `Add Basket Android app`, then choose **Commit changes**.

### Option B: Git command line

Create an empty repository on GitHub first, then open PowerShell in this folder and run:

```powershell
git init -b main
git add .
git commit -m "Add Basket Android app"
git remote add origin https://github.com/YOUR-USERNAME/basket-android.git
git push -u origin main
```

Replace `YOUR-USERNAME` with your GitHub username. If Git asks you to sign in, complete the browser sign-in prompt.
