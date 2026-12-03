# MioPet (Android app) - setup and build guide

MioPet is a cat and dog care app: manual logging, explainable alerts compared with your own pet's usual pattern,
Care Circle, Vet Visit Prep PDF, rule-based assistant, food stock, reminders, voice quick-log and emergency QR card.
It is **not a medical device** and does not diagnose.

Tech: Kotlin, Jetpack Compose, Firebase Authentication + Cloud Firestore (free Spark plan), WorkManager notifications.
All business rules live in `app/src/main/java/com/miopet/app/core` (pure Kotlin, 84 unit tests).

---------------------------------------------------------------------

## 1. Install Android Studio (free)

1. Download Android Studio from https://developer.android.com/studio and install it (Next, Next, Finish).
2. Open it once and let it download the SDK it asks for (this takes a while the first time).

## 2. Create the free Firebase project (one time, about 10 minutes)

The app needs Firebase for login and for storing pets/records. Without it the app shows a "Firebase setup needed" screen.

1. Go to https://console.firebase.google.com and sign in with a Google account.
2. **Add project** -> name it `MioPet` -> turn Google Analytics OFF -> Create.
3. On the project home click the **Android icon** (Add app).
   - Android package name: `com.miopet.app` (must be exactly this)
   - App nickname: MioPet. SHA-1 can stay empty. Click **Register app**.
4. Click **Download google-services.json**.
5. Copy that file into the project's **`app`** folder, so the path is
   `MioPetApp/app/google-services.json` (next to `app/build.gradle.kts`). Skip the rest of the Firebase wizard.
6. In the left menu: **Build -> Authentication -> Get started -> Sign-in method -> Email/Password -> Enable -> Save**.
7. **Build -> Firestore Database -> Create database** -> choose the location nearest to you (for Malaysia: `asia-southeast1`)
   -> **Start in production mode** -> Create.
8. Open the **Rules** tab of Firestore, delete everything, paste the full content of `firestore.rules` (in this folder), click **Publish**.

No Firestore indexes are needed. No credit card is needed for the free Spark plan.

> Do step 5 BEFORE building. The Google Services plugin only turns on if `app/google-services.json` exists.

## 3. Open the project and run it

1. Android Studio -> **File -> Open** -> select the `MioPetApp` folder -> OK -> "Trust Project".
2. Wait for **Gradle sync** to finish (bottom bar). First time can take 5 to 15 minutes and needs internet.
   If Android Studio suggests "Update Gradle / AGP", click **Don't remind me / Ignore** (the project is already set up).
3. Run on a real phone: Settings -> About phone -> tap "Build number" 7 times -> Developer options -> **USB debugging** ON,
   plug in the phone, accept the prompt, choose the phone at the top of Android Studio, press the green **Run** triangle.
   Or use an emulator: **Device Manager -> Create device -> Pixel 7 -> API 34 (with Google Play)**.

## 4. Make the APK to share with testers

1. Menu **Build -> Build Bundle(s) / APK(s) -> Build APK(s)**.
2. When finished, click **locate** in the popup. The file is
   `MioPetApp/app/build/outputs/apk/debug/app-debug.apk`.
3. Rename it `MioPet.apk` and send it by WhatsApp, Telegram or Google Drive.
4. Testers open the file on their Android phone and allow **Install unknown apps** for that app when Android asks.
   Android may show "Play Protect" - choose **Install anyway** (the app is just not on the Play Store).

The debug APK is fine for testing with friends and for the supervisor demo. For a signed release APK:
**Build -> Generate Signed App Bundle / APK -> APK -> Create new keystore** (keep the keystore and passwords safe) -> release.

## 5. First test (2 minutes)

1. Open the app -> Create account -> you land on Home.
2. **Profile -> Settings -> Load demo data**. You get Milo (dog) and Luna (cat) with 30 days of logs.
   Home then shows alerts, and Insights shows "Why am I seeing this?" with the numbers.
3. Tap the green **+** to add a record, the microphone for voice, **Profile -> Reports** for charts and the Vet Visit Prep PDF.
4. **Profile -> Settings -> Remove demo data** when you are done.

Care Circle needs two accounts (two phones, or log out and register a second email). The invited person must register first.

## 6. Troubleshooting

| Problem | Fix |
|---|---|
| App opens on "Firebase setup needed" | `google-services.json` was missing when the app was built. Put it in `app/`, then **Build -> Clean Project** and run/build again. |
| "Email/Password sign-in is not enabled" | Step 2.6 (Authentication -> Sign-in method). |
| "Missing or insufficient permissions" message | Rules not published (step 2.8), or you are looking at someone else's pet. |
| Gradle sync fails | Check internet. File -> Settings -> Build Tools -> Gradle -> **Gradle JDK = jbr-17 (or 21)**. Then File -> Sync Project with Gradle Files. |
| "SDK location not found" | File -> Project Structure -> SDK Location, or let Android Studio install the SDK when it offers. |
| Any build error | Open the **Build** tab at the bottom, copy the red text, and send it back. It will be fixed. |
| Voice button says not available | The phone has no speech service. Use the "Or type a sentence" box on the same screen. |
| Reminders do not ring | Allow notifications for MioPet. On Xiaomi/Oppo/Vivo/Samsung also allow background/auto-start and remove battery restrictions. |

## 7. Notes for the report and the examiner

- Pet photos are stored on the phone only (no cloud storage), so they do not appear on a family member's phone.
- Reminders are local notifications (WorkManager). No push server is used, which keeps the project free.
- Rules are in `core/Rules.kt`; thresholds are constants in `Thresholds`. The "How MioPet decides" screen shows them to the user.
- The safety list (`core/SafetyData.kt`) carries a source and a `reviewedOn` date per item.
  **Re-check each item against its named source and update the date before final submission.**
- Unit tests: in Android Studio right-click `app/src/test` -> Run Tests (84 tests, they run on your computer, no phone needed).
- Firestore layout: `users/{uid}`, `pets/{petId}` with sub-collections `entries`, `reminders`, `doneLogs`, `state/foodStock`,
  plus `users/{uid}/alertStates`, `users/{uid}/chat` and top-level `supportMessages`.

## v1.1 additions: Gemini AI answers, voice notes, voice typing

### Turn on the AI answers (optional, free)
1. Open https://aistudio.google.com/apikey, sign in, click **Create API key**, copy it.
2. In the project root (the folder that contains `gradlew`) open or create `local.properties` and add one line:
   `GEMINI_API_KEY=PASTE_YOUR_KEY_HERE`
   (optional) `GEMINI_MODEL=gemini-3.5-flash-lite`
3. Android Studio: **File > Sync Project with Gradle Files**, then **Build > Clean Project**, then build the APK again.
Without a key the app works exactly as before (reviewed answers only).

How it answers: urgent words, your own records, app help and the reviewed food list are always answered locally.
Only questions with no reviewed answer go to Gemini, with a safety prompt (no diagnosis, no medicine or doses, see a vet when serious).
Limits: 40 AI answers per phone per day, one question every 2.5 seconds. The free tier is shared by everyone using the same key.
Privacy: on the free tier Google may use what is sent to improve its products. Only the question and the pet's basic details are sent.
Security note: the key is stored inside the APK and can be extracted by a determined person. Use a key from a project with no billing, never reuse a key that is billed, and delete the key in AI Studio if it leaks.

### Voice notes
Profile > Voice Notes (or the Add tab). Record up to 5 minutes, play back, Send (WhatsApp etc.), Delete.
Files are stored on the phone only, in the app's private folder (no cloud storage is used, so Care Circle members cannot hear them).

### Voice typing
A microphone button on the Assistant question box, the Note field, the quick-log sentence box and the Contact Us message box.
It uses the phone's own English speech recogniser and adds the text to the box.
