# SunNet setup (free)

SunNet is Sun Client's account system: Google sign-in, Sun Client usernames, online status, friends and parties.
Every account gets a permanent 10-character Sun ID; people add friends and invite to parties by username or ID.
A username can change once every two weeks (the rules enforce it). Only signed-in accounts can party up.

**Updating:** when `sunnet.rules.json` changes (it did for Sun IDs), paste it into **Realtime Database → Rules**
again and **Publish**, or new accounts can't get their ID.
It runs on a free Firebase project (Spark plan, no card needed). About 10 minutes, once.

## 1. Create the Firebase project
1. Go to https://console.firebase.google.com and click **Add project**. Any name (e.g. `sun-client`). Analytics can stay off.
2. **Build → Realtime Database → Create database.** Pick a location, start in **locked mode**.
3. Open the **Rules** tab, paste the contents of [`sunnet.rules.json`](sunnet.rules.json), **Publish**.
4. **Build → Authentication → Get started → Sign-in method → Google → Enable → Save.**
5. **Project settings (gear) → General → Your apps → Web app (</>)**, register it (no hosting). From the config it shows, copy `apiKey` and `databaseURL`.

## 2. Google sign-in for a desktop app
1. Open https://console.cloud.google.com/apis/credentials for the same project (Firebase created it).
2. **Create credentials → OAuth client ID → Application type: Desktop app**, name it `Sun Client`.
3. Copy the **Client ID** and **Client secret** (for desktop apps the secret isn't secret; it's fine to ship).
4. If asked, configure the OAuth consent screen: External, app name Sun Client, your email. While it's in *Testing*, add each player's Google account under **Test users** (fine for a small beta).

## 3. Tell Sun Client
Create `~/Library/Application Support/SunClient/sunnet.properties`:

```
apiKey=AIza...
databaseUrl=https://your-project-default-rtdb.firebaseio.com
googleClientId=1234-abc.apps.googleusercontent.com
googleClientSecret=GOCSPX-...
```

Restart the launcher, open **Friends**, and click **Continue with Google**. Every player uses the same file (send it to your friends).

## Testing without Firebase
`java tools/sunnet-test/SunNetTestServer.java 9123` runs a local stand-in. Point `sunnet.properties` at it:

```
apiKey=test
databaseUrl=http://127.0.0.1:9123/db
authUrl=http://127.0.0.1:9123/auth
tokenUrl=http://127.0.0.1:9123/token
```

The Friends page then offers a developer sign-in with any email. Data lives in memory only.
