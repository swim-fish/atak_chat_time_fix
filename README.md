# Chat Time Fix (ATAK plugin)

Finds GeoChat messages whose time lies in the future and removes them.

## Why

`ChatDatabase.getHistory` orders a conversation by
`CASE WHEN receiveTime IS NULL THEN sentTime ELSE receiveTime END DESC`.
A message stored with a future time (for example from a device whose clock
runs ahead, relayed by a plugin that keeps the sender's time) stays the newest
line of its conversation. Later messages appear above it, and the Messages
list keeps showing it as the latest message, until the clock catches up.

GeoChat received through TAK Server is not affected: ATAK stores its local
receive time in `receiveTime`.

The chat database (`/sdcard/atak/Databases/ChatDb2.sqlite`) is encrypted, so
the rows cannot be edited from outside ATAK. This plugin uses the public
`ChatDatabase` API instead.

## Use

Open **Chat Time Fix** from the ATAK tool menu.

- **Scan** lists messages whose sort time is more than 5 minutes after now.
- **Delete listed** removes exactly those messages after a confirmation
  (`ChatDatabase.removeChatMessage`). Reopen the conversation to refresh it.
- **Add test message** writes a message dated +1 day into All Chat Rooms, to
  reproduce the problem on a test device.

Deleting a message in ATAK does not delete any copy kept by another app (for
example the Meshtastic app); such an app may deliver it again.

## Build

Copy the paths into `local.properties` (not tracked):

```
sdk.dir=C:/path/to/Android/Sdk
takdev.plugin=C:/path/to/ATAK-CIV-5.8.0.12-SDK/atak-gradle-takdev.jar
sdk.path=C:/path/to/ATAK-CIV-5.8.0.12-SDK
```

```
./gradlew testCivDebugUnitTest assembleCivDebug
```

The plugin compiles against the 5.8 SDK and declares `ATAK_VERSION` 5.6.0, so
ATAK 5.6 and later load it. Override with `-PatakVersion=5.8.0`.

## Tested

ATAK-CIV 5.7.0.15 developer build on an x86_64 emulator (API 36): the test
message reproduced the stuck conversation, Scan found it, and Delete restored
the normal order. Not yet tested on a release ATAK build, which needs a
signed plugin.
