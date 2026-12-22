# BooDroid

**English** | [日本語](README.ja.md)

BooDroid is a player app for Android that plays videos, music and photos from a media server on your home LAN.

It was originally developed as a client for [BooTube](https://github.com/toyota-m2k/ytplayer) (a server that shares videos obtained from YouTube), and it also works as a client for [DukeBox](https://github.com/toyota-m2k/boo-dukebox) (a server that serves media files stored on your PC), which uses the same protocol.

Some of the ways you can use it:

- **As a photo frame that also plays videos** — continuous playback (slideshow) shows your photos and videos one after another.
- **As a portable music player** — background playback lets you listen with the screen off or while using other apps.
- **Away from home** — offline mode saves your favorite songs and videos on the device so you can play them outside your home.
- **To make wallpapers** — capture the screen during playback and save it as an image or set it as your wallpaper.

## Features

### Playback

- **Videos, music and photos** — plays the playlist served by the server in order. Photos advance automatically at the interval you set (slideshow).
- **Continuous / loop playback** — after the last item, playback returns to the top of the list (can be turned off in the settings).
- **Background playback** — playback continues when you leave the app or the device goes to sleep. You can control it from the notification, and headset buttons (play / stop / next / previous) are supported.
- **Picture-in-picture (PiP)** — keep watching in a small window while using other apps.
- **Fullscreen, pinch to zoom, rotation**
- **Chapters** — when the server provides chapter information, you can jump between chapters, and sections marked to be skipped are skipped.
- **Resume** — for each server, BooDroid remembers the last item and position and resumes from there next time.

### Working with servers

- **Server discovery** — finds servers on the LAN by mDNS (`_booapi._tcp`). A discovered server is followed even when its IP address changes.
- **Pairing by QR code** — register a server by scanning the QR code shown by the server app.
- **HTTPS** — connects to servers with a self-signed certificate by checking the certificate fingerprint.
- **Filtering the list** — narrow the playlist by rating, mark and category (on servers that support them).
- **Editing rating, mark and category** — change them for the item being played and send the change to the server (on servers that support it).
- **What's new** — when items are added on the server, the list is updated automatically and the new items are shown.
- **Sending a YouTube URL to BooTube** — choose BooDroid from "Share" in the YouTube app to send the URL to BooTube and ask it to download the video.
- **Syncing the selected item** — match the item selected in the BooTube window and the item playing in BooDroid, in either direction.

### Offline mode

- **Downloading to the device** — save the items you choose on the device and play them where the server cannot be reached.
- **Audio only (Prefer Audio)** — when the server can extract audio (BooTube), save only the audio of a video to use less storage.
- **Choosing what to play** — pick which of the downloaded items to play.

### Screen capture

- **Snapshot** — capture the video or photo being shown.
- **Save as an image** — save the captured image as a JPEG file.
- **Set as wallpaper** — rotate, zoom and position the image, then set it as the home screen or lock screen wallpaper.
- You can also send an image from another app to BooDroid with "Share" and set it as wallpaper.

### Others

- Light / dark mode, color themes and contrast
- Blocking screen capture (Secure Mode)

## Supported servers

| Server | Description | Default ports (HTTP / HTTPS) |
| --- | --- | --- |
| [DukeBox](https://github.com/toyota-m2k/boo-dukebox) | Server for Windows that serves videos, music and photos stored on your PC | 3030 / 3031 |
| [BooTube](https://github.com/toyota-m2k/ytplayer) | Server for Windows that shares videos obtained from YouTube (experimental) | 3500 / 3501 |

The available features depend on the server. BooDroid asks the server what it supports when it connects, and does not show buttons and items for features that cannot be used.

## Players for other platforms

| App | Platform | Description |
| --- | --- | --- |
| [ButlerDeck](https://github.com/toyota-m2k/boo-win) | Windows | Player for Windows, with simple editing of the media files to be served |
| [BooTauri2](https://github.com/toyota-m2k/boo-tauri2) | Windows / Mac / iOS / Android | Cross-platform player (experimental) |

## Requirements

- Android 8.0 (API 26) or later
- A connection to the same LAN as the server (DukeBox or BooTube). Not needed when playing in offline mode.

## Installation

Download the latest APK (`boodroid-x.y.z.apk`) from [Releases](https://github.com/toyota-m2k/boodroid/releases) and install it on your device. BooDroid is not distributed on Google Play.

To install it, you need to allow your browser or file manager to install unknown apps.

## Usage

### Registering a server

1. Tap the server list button to open the **Hosts** dialog. While no server is registered, the refresh button opens it too.
2. Add a server in one of these ways.
   - **Discover** — tap the add button, then tap **Discover**. Servers found on the LAN are listed; choose one to register it.
   - **QR code** — tap the QR code button and scan the pairing QR code shown by the server app.
   - **Enter the address** — tap the add button, enter `host name or IP address:port` in **Address** and a display name in **Name**. Check **Use HTTPS** to connect by HTTPS.
3. Choose the server to connect to in the list and close the dialog. The playlist is loaded.

> [!NOTE]
> If you omit the port number, BooDroid uses BooTube's defaults (HTTP: 3500 / HTTPS: 3501). When you enter the address of a DukeBox server by hand, include the port number, as in `192.168.0.10:3030`.

On Android 17 or later, BooDroid asks for permission to access devices on the local network the first time it starts. Allow it; it is needed to connect to the server.

### Filtering the list

In the **Hosts** dialog you can narrow the playlist with the following conditions, when the server supports them. The conditions are remembered for each server.

| Item | Description |
| --- | --- |
| **Source** | **All** / **Listed** (items shown in the server's window) / **Selected** (items selected in the server's window) |
| **Rating** | Only items with the given rating or higher |
| **Mark** | Only items with the given marks (star / flag / heart) |
| **Category** | Only items in the given category |

### Playing

- Tap an item in the list to start playing from it. When it ends, playback moves on to the next item.
- Tap the player to play / pause.
- Pinch to zoom. Double-tap to return to the original size.
- The control panel under the player lets you move to the previous / next item, jump between chapters, seek, change the volume, rotate, go fullscreen, enter PiP, take a snapshot and so on.
- Tap the refresh button to load the list from the server again.

Tap the item being played once more in the list to open a dialog for that item, where you can do the following (only the items the server supports are shown).

- Change its **Rating / Mark / Category**
- **Sync Item Selection** — match the item selected in the server's window and the item playing in BooDroid
- **Offline** — download the item for offline playback, or delete it

### Using it like a photo frame

A photo is replaced by the next item after the interval you set. A video plays to the end before moving on, so you can leave a list of mixed photos and videos running.

Set the following in the **Preferences** dialog, opened from the settings button.

| Item | Description | Default |
| --- | --- | --- |
| **Show movie title on the screen** | Shows the name of the item being played on the screen | Off |
| **Loop Playback** | Returns to the top of the list after the last item | On |
| **Slide Interval (sec.)** | How long each photo is shown, in seconds | 5 |

While in fullscreen, the screen does not turn off automatically.

### Using it like a music player

After you start playback, it continues when you go to the home screen or turn the screen off. A notification is shown during playback and you can control playback from it. Headset buttons also work for play / stop / next / previous.

To quit the app, press the back button while the player is shown and confirm.

### Using offline mode

Before you go out, download the items you want to take with you while connected to your home LAN.

1. Tap the offline button to open the offline mode dialog.
2. Select the items to take from **Source Videos** (items on the server) and tap **Add** to add them to **Offline Videos** (items to download). The total size and playing time are shown, so choose with the free space of your device in mind.
3. If audio is all you need, check **Prefer Audio** (shown only when the server can extract audio).
4. Check **Offline Mode** and tap the done button. The download starts, and BooDroid switches to offline mode when it finishes.

In offline mode, BooDroid does not connect to the server and plays the downloaded items.

- Tap the select button to choose which of the downloaded items to play (**Enable Filter**).
- Tap the online button and uncheck **Offline Mode** to go back online.

Downloaded files are stored in the app's private storage and are not visible to other apps. They are deleted when you uninstall BooDroid.

### Capturing the screen

1. Tap the snapshot button on the control panel. Playback pauses and a screen for editing the captured image opens.
2. If needed, rotate the image, or pinch to zoom and move it, to adjust the visible area.
3. Tap the OK button and choose what to do with it.
   - **Save As** — saves it as a JPEG file. A screen for choosing the destination opens.
   - **Lock Screen** / **Home Screen** — sets it as the lock screen or home screen wallpaper. You can choose both. With **Set Crop Hint** checked, the image is not cropped and the visible area is passed to the wallpaper as a hint.

### Blocking screen capture (Secure Mode)

Long-press the player to open the **Secure Mode** dialog. With **Disallow Capture**, BooDroid's screen no longer appears in Android screenshots and screen recordings, and its content is hidden on the recent apps screen.

> [!NOTE]
> While connected to a server that requires password authentication, Secure Mode is turned on automatically to protect the content, and snapshot, PiP and offline mode cannot be used.

## Permissions

| Permission | Used for |
| --- | --- |
| Network / local network access | Connecting to the server, discovering servers by mDNS |
| Foreground service (media playback) | Background playback |
| Camera | Scanning the pairing QR code (only while scanning) |
| Set wallpaper | Setting a captured image as wallpaper |

## Building

### Prerequisites

- Android Studio (a version that supports Android Gradle Plugin 9.5)
- JDK 21
- Android SDK Platform 37

### Steps

1. Clone the repository.

   ```
   git clone https://github.com/toyota-m2k/boodroid.git
   ```

2. Prepare a keystore for signing and add the following two lines to `local.properties`. The key alias must be `key0`, and the key password must be the same as the keystore password.

   ```properties
   key_store_path=C\:\\path\\to\\your.keystore
   key_password=your-password
   ```

   > [!NOTE]
   > These settings are used for debug builds too. Without them, Gradle fails at configuration time.

3. Open the project in Android Studio and build it. To build from the command line:

   ```
   gradlew assembleRelease
   ```

Some of the dependencies are downloaded from [JitPack](https://jitpack.io).

## Project structure

```
app/src/main/java/io/github/toyota32k/boodroid/
├── MainActivity.kt                 Main screen (player and playlist)
├── WallpaperActivity.kt            Editing a captured image, saving it, setting wallpaper
├── PlayerNotificationService.kt    Foreground service for background playback
├── auth/                           Password authentication
├── data/                           Settings, server information, playlist, mDNS discovery, networking
├── dialog/                         Dialogs
├── offline/                        Offline mode (download management, Room database)
├── view/                           Views such as the playlist
└── viewmodel/                      ViewModels
```

## Main libraries

- [android-media-player](https://github.com/toyota-m2k/android-media-player) — the player and its control panel
- [android-dialog](https://github.com/toyota-m2k/android-dialog) / [android-binding](https://github.com/toyota-m2k/android-binding) / [android-utilities](https://github.com/toyota-m2k/android-utilities) / [android-viewex](https://github.com/toyota-m2k/android-viewex) / [android-themes](https://github.com/toyota-m2k/android-themes) / [android-logger](https://github.com/toyota-m2k/android-logger)
- [AndroidX Media3 (ExoPlayer)](https://developer.android.com/media/media3)
- [OkHttp](https://square.github.io/okhttp/)
- [Room](https://developer.android.com/training/data-storage/room)
- [ZXing Android Embedded](https://github.com/journeyapps/zxing-android-embedded) — QR code scanning

## License

BooDroid is released under the [Apache License 2.0](LICENSE).
