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

1. **Clear future messages** lists every message whose sort time is more
   than 5 minutes after now. Nothing is selected or removed yet.
2. Pick messages with their check boxes, or use **Select all**, then press
   **Remove selected (n)**. Each row also has its own **Remove** button.
3. A confirmation lists the messages that will be removed. Only **OK**
   removes them (`ChatDatabase.removeChatMessage`); **Cancel** keeps them.
   Reopen the conversation to refresh it.
4. After a removal the first button reads **Rescan**. Press it to scan again,
   for example after more future messages arrive.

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

Release builds (`assembleCivRelease`) are signed only when `local.properties`
sets `releaseStoreFile`, `releaseStorePassword`, `releaseKeyAlias` and
`releaseKeyPassword`; otherwise the APK is unsigned.

## Release

Releases go through the TAK Third Party Pipeline, which builds, scans and
signs the plugin. See [docs/release/tpp-runbook.md](docs/release/tpp-runbook.md)
and [CHANGELOG.md](CHANGELOG.md).

## Tested

ATAK-CIV 5.7.0.15 developer build on an x86_64 emulator (API 36). Messages
dated +1 day were added to All Chat Rooms with an earlier test-only build.
They reproduced the stuck conversation. Removing one with its own button,
cancelling a two-message selection, and removing the rest with Select all
each worked; a new scan then found none, and the conversation order was
normal again. Not yet tested on a release ATAK build, which needs a signed
plugin.

Icon state, same emulator: white with no future messages; after a message
was sent with the emulator clock set one day ahead and ATAK restarted, the
wrench turned yellow; after removing that message in the pane it turned
white again. With the button showing **Rescan**, another message was sent
with the clock one day ahead; **Rescan** listed it and turned the wrench
yellow, and removing it turned the wrench white.

Release build 1.0.0 (`assembleCivRelease`, R8, re-signed with a debug key for
the emulator): the wrench was yellow at start with a future message; Select
all and removal turned it white and showed **Rescan**.

## Icon

`art/ic_chat_time_fix.svg` is the source of the plugin icon: a chat bubble
(message) with a wrench (fix). The `ic_launcher.png` files under
`app/src/main/res/drawable-*dpi/` are rendered from it, for example:

```
magick -background none -density 288 art/ic_chat_time_fix.svg -resize 48x48 -strip PNG32:app/src/main/res/drawable-mdpi/ic_launcher.png
```

The tool menu uses `drawable/ic_tool.xml`, a layer list of
`ic_tool_base.png` (the whole icon in white, from
`art/ic_chat_time_fix_base.svg`) and `ic_tool_overlay.png` (the yellow
wrench, from `art/ic_chat_time_fix_overlay.svg`). ATAK's `NavButtonDrawable`
tints only layer 0 with the user's icon color and draws the other layers as
they are.

The plugin uses this to show state:

- **White**: no future messages. Layer 1 has alpha 0, so the icon is all
  menu color.
- **Yellow wrench**: at least one future message. Layer 1 has alpha 255.

The plugin checks once when it starts and again after every scan or removal
in the pane. It does not watch the chat database: `ChatDatabaseListener` is
not public, so a message that arrives later shows only after the next scan
or ATAK restart. The check reads only the newest row of each conversation,
because `getHistory` sorts by the same effective time.
