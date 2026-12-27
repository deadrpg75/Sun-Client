# Privacy policy

Last updated: 27 December 2026

This covers the Sun Client launcher, the Sun Client mods and the Sun Client website.

- Sun Client has no ads, analytics or usage tracking.
- It connects to other services to download the game, sign you in and run the features below.
- Every service you connect to can see your IP address, and handles it under its own privacy policy.

## Stored on your computer
Everything is in Sun Client's data folder (`%APPDATA%\SunClient` on Windows,
`~/Library/Application Support/SunClient` on macOS):

- your instances, worlds, settings and logs
- play time and the servers you joined, for the statistics on Home
- your sign-in tokens, in `accounts.json`. Sun Client never sees your Microsoft password. Signing out in
  Settings → Account removes that account.

Recordings and screenshots stay on your computer unless you upload one yourself.

## Needed to install and play
| Service | What is sent | When |
|---|---|---|
| Microsoft, Xbox Live and Minecraft services | your sign-in and its tokens | signing in and playing |
| Mojang | requests for game files; Minecraft names, to find skins | installing, and when a skin is shown |
| Forge, Fabric, Legacy Fabric, Maven Central | requests for mod loader files | installing |
| Eclipse Adoptium, Azul | requests for Java | if a needed Java version is missing |
| GitHub | requests for the newest version and its files | when the launcher starts, and for updates |

A Minecraft server you join gets what the game normally sends it, such as your name and account ID. Showing a
server's status in the launcher also connects to that server.

## Optional features
| Feature | What is sent | How to avoid it |
|---|---|---|
| Browse and mod updates | searches and checksums of your mod files to Modrinth; searches to CurseForge if you set it up | don't use Browse; turn off Settings → Keep mods up to date |
| Skybeat lyrics | the song's title, artist, album and length to LRCLIB | turn off Lyrics in Skybeat, or Skybeat itself |
| Song covers | the song's title and artist to Apple's iTunes Search, or a request for the cover to the player's own service | turn off Skybeat and the Music HUD |
| Tier Tagger | the account IDs of players near you to MCTiers, SubTiers or PvPTiers | off unless you turn it on |
| Screenshot Uploader | the screenshot to Imgur | only works after you enter your own Imgur client ID |

Skybeat is on by default in Minecraft 1.8.9. "Move to the beat" measures the sound level on your computer. The sound is
not recorded, saved or sent.

## SunNet: friends and parties
SunNet is optional and runs on Google Firebase. It is used only if it is set up and you sign in with Microsoft. It
stores:

- your Firebase account, made from your Microsoft sign-in, which can include your email address and name
- your Minecraft name, Sun Client username and Sun ID
- your friends, friend requests, party invites and parties
- your chosen skin, cape and other cosmetics
- your status, when you were last seen, whether you are in game and **the address of the server you are on**
- positions in party minigames while you play them

**Other signed-in SunNet users can read your names, Sun ID, cosmetics and status, including the server address.** Your
friends list, requests and invites are not open to them. To stop sharing, sign out on the Friends page. Signing out sets
your status to offline but does not delete what is stored.

## Deleting SunNet data
Open an [issue](https://github.com/deadrpg75/Sun-Client/issues) that says you want your SunNet data deleted and gives
your Sun ID. Issues are public, so don't include an email address or anything else private.

## Website
The website is hosted by GitHub Pages and loads code from jsDelivr. If you type a Minecraft name to see its skin, the name
goes to mc-heads.net, or to minotar.net if that fails. The names you enter and your sound choice are saved only in your
browser.

## Changes
Changes to this policy are made in this file, so its history on GitHub shows every version.
