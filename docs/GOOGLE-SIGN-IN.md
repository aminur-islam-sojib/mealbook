# Google sign-in setup

MealBook signs people in with their Google account. The app gets an **ID
token** from Google, and from Phase 1 the server checks that token with
Google and opens a session. For that, Google needs to know our app. You do
this once, in a free Google Cloud project, the same kind of steps as
DayBook's Drive setup.

You make **two OAuth clients** in one project:

| Client | What it is for | Where its ID goes |
| --- | --- | --- |
| **Android** | Tells Google that the app `app.mealbook`, signed with a given key, may ask for sign-in | Nowhere: Google matches the package name and key itself |
| **Web application** | The "audience" of the ID token: the server checks tokens were made for this ID | `android/local.properties` (app) and later the server's `.env` |

You never copy a password or secret into the app. The web client has a
secret, but MealBook doesn't need it: leave it in the console.

## 1. Make the project and consent screen

1. Open https://console.cloud.google.com and make a new project called
   `MealBook`.
2. Go to **Google Auth Platform** (in older consoles: *APIs & Services →
   OAuth consent screen*) and set it up:
   - App name `MealBook`, your support email.
   - Audience: **External**.
   - Leave it in **Testing** for now, and add your own Gmail and the beta
     testers' Gmails as **test users**. (We publish it before the
     February beta.)
   - Scopes: none extra. Sign-in only uses `openid`, `email` and
     `profile`, which need no review.

## 2. The Android client (debug key)

1. **Clients → Create client → Android.**
2. Package name: `app.mealbook`
3. SHA-1 certificate fingerprint of the **shared debug key**, which is
   committed in `android/app/debug.keystore`:

   ```
   5E:3A:FA:E3:0C:1E:4D:99:7F:6F:CE:8D:14:03:3F:A3:32:BC:A9:EA
   ```

   This is the standard Android debug key (password `android`), not a
   secret. Every debug and Phase 0 build, yours and Claude's, is signed
   with it, so they all match this one client. To see it yourself:

   ```bash
   keytool -list -v -keystore android/app/debug.keystore -storepass android
   ```

4. Create.

Later (Phase 7, before the Play Store) we add **two more Android clients**
with the same package name: one for your release key's SHA-1 and one for
the **Play App Signing** key's SHA-1 (Play Console → App integrity). The
release key itself never goes in the repo.

## 3. The web client

1. **Clients → Create client → Web application**, name `MealBook server`.
2. No redirect URIs or origins are needed.
3. Create, then copy its **client ID**. It looks like
   `123456789012-abc123def456.apps.googleusercontent.com`.

## 4. Put the web client ID in the app

In `android/local.properties` (next to `settings.gradle.kts`; Android Studio
makes this file, and it is never committed), add:

```properties
mealbook.googleWebClientId=123456789012-abc123def456.apps.googleusercontent.com
```

Build again. The client ID isn't secret, but keeping it out of the repo
lets each machine point at its own project.

Send me the **client ID** (not the secret) in the chat when you reply, so
my cloud builds can use it too.

## 5. Try it (spike S1)

Open MealBook → **S1 · Google sign-in → Sign in with Google**. The phone
shows its Google accounts; pick one. The screen then shows your name,
email, the ID token's length and how long it took.

| What you see | What it means |
| --- | --- |
| "No sign-in client ID yet" | `local.properties` has no `mealbook.googleWebClientId`, or the app wasn't rebuilt |
| "No Google account on this phone, or the client ID does not match" | Usually the Android client's package name or SHA-1 doesn't match the APK, or your Gmail isn't a test user yet. Changes in the console can take a few minutes. |
| `TYPE_UNKNOWN` / developer error | Same as above, most often the SHA-1 |
| "Sign-in was cancelled" | You closed the account sheet |

## 6. Server (Phase 1)

The server gets the same web client ID in its `.env`:

```
GOOGLE_WEB_CLIENT_ID=123456789012-abc123def456.apps.googleusercontent.com
```

It checks every ID token's signature, audience and expiry with
`google-auth-library` before it opens a session.
