# SunNet server

Friends, status, looks, parties, party chat and party games for Sun Client. Java 21, Netty, PostgreSQL.

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
./gradlew test                                      # real PostgreSQL (downloaded once) + a stand-in for Mojang
./gradlew loadTest -Pplayers=1000 -Pseconds=20      # the server in its own process with 512 MB
./gradlew installDist                               # build/install/sunnet-server
```

Settings are environment variables: `SUNNET_HOST`, `SUNNET_PORT`, `SUNNET_DB_URL`, `SUNNET_DB_USER`, `SUNNET_DB_PASSWORD`,
`SUNNET_MAX_ONLINE`, `SUNNET_MAX_QUEUE`, `SUNNET_MAX_PER_ADDRESS`. It listens on 127.0.0.1: an HTTPS proxy goes in front.
`/health` is for anyone, `/metrics` only answers on the same machine.

## Protocol (`/v1/ws`, JSON text messages)
1. Client: `{"t":"hello"}`. Server: `queue` with your place while it's full, then `challenge` with a `serverId`.
2. Client tells Mojang it joins that `serverId` (`POST /session/minecraft/join`, with its own token), then sends
   `{"t":"auth","name":"..."}`. The token never comes here. Later: `{"t":"auth","session":"..."}` (30 days).
3. Server: `state` = everything (me, friends, requests, blocked, invites, party, chat, session). After that only changes:
   `me`, `friend`, `friend.gone`, `request`, `request.gone`, `blocked`, `unblocked`, `invite`, `invite.gone`, `party`,
   `chat`, `game`, `game.state`, `bye`.

Requests with an `id` get `{"re":id,"ok":true}` or `{"re":id,"ok":false,"error":"text for the player"}`:
`presence` `status` `look.set` `look.get` `friend.add/accept/decline/remove` `block` `unblock` `snooze`
`party.invite/accept/decline/leave/kick/promote/chat` `game.start` `signout` `account.delete`.
`game.state` (`{"s":{...}}`, up to 1 KB, 12 a second) has no answer and goes straight to the rest of the party.

## What is kept
Minecraft ID and name, Sun ID, status, look, friends, requests, blocks, hashed sessions. Parties, chat and games are only in
memory: a restart ends them.
