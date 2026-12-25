# Floating lyrics for BitChord Dev

This GPLv3 fork changes the Android phone player and playback service. The original
[license](../LICENSE) applies. The [feature branch](https://github.com/luckeylakshay/BitChord/tree/feature/floating-lyrics)
contains the corresponding source. For the precise revision, open the commit linked
from the Actions run that produced your APK.

## Install and use

1. Download the **BitChord-Floating** artifact from the successful feature build.
   Extract it. Compare the APK's SHA-256 with SHA256SUMS.
2. Open the universal APK on Android 8 or later. If prompted, allow installation
   from your file manager for this install and turn that permission off afterward.
   BitChord Dev uses `com.dev.bitchord` and has separate data from production.
3. Play a song and tap the small inset-window icon beside the Now Playing menu
   or favorite button. Select BitChord Dev in Android's display-over-other-apps
   settings and enable access. Return to the player. Start playback if paused.
4. Switch to another app. Tap the same icon or the overlay close control to
   dismiss the lyrics. Playback continues. Enabling is per playback service
   session. Android can hide overlays on sensitive screens.
5. Drag the heading or lyrics to move the panel. Tap **Aa** to reveal text
   size and background opacity controls. Tap **−** for one line or **↕** for
   three. The panel saves position, mode, text size and opacity on this device.

## Physical phone checks

- Confirm production BitChord still opens and has its original library.
- Deny overlay access, then grant it. Revoke it again during playback.
  No crash or persistent window should result.
- Check a known synced track, embedded LRC, an instrumental and a plain-text-only
  track. Compare the line to the in-app lyrics and adjust the timing offset.
- Seek in both directions, skip rapidly on a slow connection and repeat a song.
  Old lyrics must disappear. Check transitions with crossfade enabled.
- Pause and resume from the notification and headset. Lock and unlock the phone.
  Confirm no floating lyrics appear over the keyguard.
- Toggle repeatedly, rotate, switch apps and stop the playback service.
  Check for duplicate windows, lost controls or audio interruptions.
- Drag to each edge, change font and opacity, switch modes and close with ×.
  Reopen and confirm the panel retained your choices.
- Install another build from the same branch over this one. Check that settings
  survive and the package signature matches.

## Build maintenance

The fork workflow uses a standard GitHub-hosted Linux runner and the existing
dev debug variant. Keep the fork's FLOATING_DEV_KEY Actions secret unchanged.
Its private key is not in the source or artifacts. Losing it prevents in-place
updates with this signing identity. Do not use the official updater for this
fork. Official Last.fm credentials and the official add-on authentication
service are not configured. Cast receivers and Wear OS do not host the overlay.
