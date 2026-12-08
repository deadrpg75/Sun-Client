# SunNet setup (free)

SunNet is Sun Client's account system: Microsoft sign-in (the same account you play Minecraft with), Sun Client
usernames, online status, friends, parties and party minigames. Every account gets a permanent 10-character Sun ID;
people add friends and invite to parties by Minecraft name, Sun Client username or Sun ID. A username can change once
every two weeks (the rules enforce it). Only signed-in accounts can party up. There is no Google sign-in any more.

**Updating:** when `sunnet.rules.json` changes (it did for party minigames: the `games` node), paste it into
**Realtime Database → Rules** again and **Publish**, or party games can't share positions.
It runs on a free Firebase project (Spark plan, no card needed). About 10 minutes, once.

## 1. Create the Firebase project
1. Go to https://console.firebase.google.com and click **Add project**. Any name (e.g. `sun-client`). Analytics can stay off.
2. **Build → Realtime Database → Create database.** Pick a location, start in **locked mode**.
3. Open the **Rules** tab, paste the contents of [`sunnet.rules.json`](sunnet.rules.json), **Publish**.
4. **Project settings (gear) → General → Your apps → Web app (</>)**, register it (no hosting). From the config it shows, copy `apiKey` and `databaseURL`.

## 2. Microsoft sign-in
The launcher already signs you in with Microsoft (device code). It asks for an OpenID token too and hands it to
Firebase, so Firebase has to accept tokens from the Sun Client Azure app:

1. In the Azure portal (https://portal.azure.com → App registrations → **Sun Client**, client ID
   `46e2b16a-f4f2-4fb8-9f09-ef3498b349c7`) open **Certificates & secrets → New client secret** and copy its value.
2. Firebase: **Build → Authentication → Get started → Sign-in method → Add new provider → Microsoft → Enable.**
   Application ID = the client ID above, Application secret = the secret from step 1. Save.
3. Back in Azure, **Authentication → Add a platform → Web**, redirect URI = the one Firebase shows on the Microsoft
   provider page (`https://<project>.firebaseapp.com/__/auth/handler`). Firebase needs it registered even though
   Sun Client signs in with an ID token and never uses the redirect.

If Firebase refuses the token (`INVALID_IDP_RESPONSE`), use an OpenID Connect provider instead: **Add new provider →
OpenID Connect**, name `microsoft`, client ID as above, issuer `https://login.microsoftonline.com/9188040d-6c67-4c5b-b112-36a304b66dad/v2.0`
(personal Microsoft accounts), then add `msProvider=oidc.microsoft` to `sunnet.properties`.

## 3. Tell Sun Client
Create `~/Library/Application Support/SunClient/sunnet.properties` (Windows: `%APPDATA%\SunClient\sunnet.properties`):

```
apiKey=AIza...
databaseUrl=https://your-project-default-rtdb.firebaseio.com
```

Restart the launcher. Signing in with Microsoft (Settings → Account) signs you in to SunNet too; the Friends page
shows "Continue as <name>" if you were signed in before. Every player uses the same file (send it to your friends).
Accounts made with Google before are not carried over: everyone signs in again with Microsoft and picks a username.

## Party commands and games
- In game, `/sunparty <Minecraft name, username or Sun ID>` invites someone; `/sunparty` alone lists your party.
- Minigames (G) → **Party Games**: Ghost Glide and Prism Party. The party leader starts each round with Space;
  everyone plays on their own computer with the same seed and sees the others as ghosts at `games/<partyId>`.

## Testing without Firebase
`java tools/sunnet-test/SunNetTestServer.java 9123` runs a local stand-in. Point `sunnet.properties` at it:

```
apiKey=test
databaseUrl=http://127.0.0.1:9123/db
authUrl=http://127.0.0.1:9123/auth
tokenUrl=http://127.0.0.1:9123/token
```

The Friends page then offers a developer sign-in with any email. Data lives in memory only.
