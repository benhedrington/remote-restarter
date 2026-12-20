# Remote Restarter

**Is your Google TV or onn remote randomly disconnecting? Does it flash a red light and stop working until you
unplug the box?** This is a small app that fixes that without the unplugging. When a paired remote drops and
doesn't come back, it restarts the TV's Bluetooth for you and brings the remote back. I built it for my own onn 4K
Plus, whose remote kept doing exactly this.

It needs no internet access, has no dependencies, and asks for one permission, `BLUETOOTH_CONNECT`. It restarts
the symptom. It does not find out why the remote's link drops.

Works on Google TV and Android TV boxes whose Bluetooth restart is allowed (see "Why it targets SDK 32"). Tested
on one onn 4K Plus so far.

## How it works

1. A paired Bluetooth link drops (`ACL_DISCONNECTED`), or the TV boots: the app schedules one check 3 minutes
   later. A burst of drops makes one check.
2. At the check it looks for an input device whose name contains a paired device's name (paired "Onn-Remote",
   input device "Onn-Remote Keyboard"). If one is there, it does nothing.
3. If none is, and it has not restarted Bluetooth in the last 30 minutes, it calls `BluetoothAdapter.disable()`,
   waits for the adapter to be off, calls `enable()`, and a minute later logs whether a remote came back.

It does nothing when Bluetooth was switched off by the user, when nothing is paired, or when it lacks the
permission. A remote that is only asleep also looks disconnected, hence the 30 minute limit.

The app has one screen: status, a "Restart Bluetooth now" button, and the log, newest first. It is automatic, so
you do not need to open it.

## Install

The ready-made APK is `remote-restarter.apk` in this repo. No computer needed:

1. On the TV, install **Downloader** from the Play Store.
2. In Downloader, type the code **4116892** and press Go. (Or enter the full address
   `https://raw.githubusercontent.com/benhedrington/remote-restarter/main/remote-restarter.apk`.)
3. When Android asks, allow Downloader to install unknown apps (this applies to Downloader only), then install.
4. Open **Remote Restarter** from your apps row and press **Allow** on the Bluetooth permission prompt.

Open it once: an app that has never been started receives no Bluetooth events. After that it runs by itself,
starts at boot, and you never need to open it again except to read the log.

With a computer and ADB instead:

```
adb install -r remote-restarter.apk
adb shell pm grant app.remoterestarter android.permission.BLUETOOTH_CONNECT   # skips the on-screen prompt
adb shell am start -n app.remoterestarter/.MainActivity
```

Remove it with `adb uninstall app.remoterestarter`, or from the TV's Settings > Apps. Installing an update cancels
the app's pending check, so open the app once afterwards.

## Build it yourself

Needs JDK 17 and the Android SDK (platform `android-34`, build-tools `34.0.0`). No Gradle.

```
export JAVA_HOME=/path/to/jdk17 ANDROID_HOME=/path/to/android-sdk    # or edit the defaults at the top of build.sh
./build.sh                                                           # writes build/remote-restarter.apk
```

The first build creates a signing key at `~/.local/share/remoterestarter/debug.keystore` (override with
`KEYSTORE=`). An APK signed with a different key cannot update an installed copy, so uninstall first if you switch.

## The log

Every drop, check, restart and the result a minute later is logged with a timestamp. Read it on the TV's status
screen, or:

```
adb pull /sdcard/Android/data/app.remoterestarter/files/restarter.log
```

The file keeps its newest 300 lines when it passes 64 KB. A good automatic run looks like: "a Bluetooth link
dropped", then 3 minutes later "check: no remote connected, restarting Bluetooth", then "on again", then "after
restart: remote connected = true".

## Why it targets SDK 32

From Android 13, `BluetoothAdapter.enable()` and `disable()` always fail for apps that target API 33 or newer
([API reference](https://developer.android.com/reference/android/bluetooth/BluetoothAdapter)). Apps that target
API 32 or lower can still call them with `BLUETOOTH_CONNECT` granted. It works on Android 14 this way. A later
Android could drop that exemption.

## Troubleshooting

- **Log says "disable() refused" or "no BLUETOOTH_CONNECT permission":** grant the permission with the `pm grant`
  line above.
- **Nothing is ever logged:** open the app once. An app that has never been started receives no broadcasts.
- **The remote drops and the log shows no "link dropped" line:** your box may not deliver `ACL_DISCONNECTED` to a
  background app. Open an issue with the box model and Android version.

## Tested on, and limits

- One onn 4K Plus on Android 14 with two remotes (the stock onn remote and a Chromecast-style one). Not tried on
  other boxes, and not on Fire TV.
- If the only devices paired are headphones or a soundbar, there is no remote input device, so the app sees "no
  remote" and will restart Bluetooth every 30 minutes, which briefly drops the audio. Unpair them or do not
  install the app on a box like that.

## Licence

MIT. See `LICENSE`.
