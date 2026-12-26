# BitChord Dev · LyricFlow

This unofficial GPLv3 fork changes the Android phone player and playback service.
See the [license](../LICENSE), [V1 release](https://github.com/luckeylakshay/BitChord/releases/tag/v1.12-floating.1)
and [V2 source](https://github.com/luckeylakshay/BitChord/tree/v1.12-floating.2).
Use the commit linked by Actions to reproduce a particular checkpoint.

## Update in place

Install **BitChord-Floating.apk** from the LyricFlow release on Android 8 or newer.
Leave BitChord Dev installed. Back up irreplaceable playlists first. Allow
installation from the browser if Android asks, choose **Update**, then revoke
the browser's installation permission. If asked to uninstall, cancel and
check the installed package and signer. The production application stays separate.

V1 and V2 share `com.dev.bitchord`. The version code increases from V2 code 49 to LyricFlow code 50.
The release workflow checks the SHA-256 of the certificate against the V1 release
and verifies the package, version code, signature and non-debuggable build.
Keep the existing FLOATING_DEV_KEY Actions secret. Changing it prevents upgrades.
Existing account data, playback preferences and playlists stay in the same
sandbox. Only floating preferences are migrated. Verify them on your phone.

## LyricFlow on Galaxy F17 5G

Long-press the Now Playing window icon to open Floating Studio. Select
Appearance → Style. Focus removes headers. Apple Music Glass emphasizes
three lines. Expanded Player adds the real media-session seek control and
time labels. Ambient Island is optional. A double tap expands or restores.
For song progress on other cards choose Playback controls → Interactive
progress → All except compact. Unknown durations disable the seek bar.

For Infinity-U use Calibration → Detached. Try Bottom for a low pill, Free
for dragging, or Notch aligned for horizontal alignment below the safe area.
Repeat for landscape. Placement is constrained to Android's usable region.
This does not customize Samsung Now Bar or require a specific One UI release.

Choose Album Glass to use the player palette. Manual background colors take
precedence. Select Auto beside custom colors to restore theme behavior.
Battery Saver uses available cached colors. The first uncached cover can fall
back to the base material. The Studio sample is illustrative. Actual photos,
blur, system insets and Android text scaling vary by device.

Enable Playback controls → Lyrics timeline in expanded player, then Browse
lyrics. The list holds its place until Return to current. Tap timeline lines
to seek is a separate opt-in. Drag the panel outside the bar or timeline.

### F17 checks for this release

- Record Android and One UI versions from Settings → About phone → Software
  information. Check the update prompt, saved playlists, login and preferences.
- Take a screenshot on Home and in ordinary non-secure apps with Soft Glass,
  Solid and Enhanced native blur. Verify unrelated secure surfaces retain
  their protections. The overlay no longer requests secure capture exclusion.
- Compare the same album in Now Playing and Album Glass. Reset manual colors.
  Skip rapidly, repeat with cached covers in Battery Saver and test offline.
- Test a very narrow card, large font and long English and Hindi lines. Check
  corners, glyphs and scrolling after rapid pinch and drag. Test snapping.
- Scrub in both directions and cancel with a second finger. Pause, resume,
  change speed and switch tracks mid-scrub. Verify live streams disable seeking.
  Browse history, return to current, then test opt-in timestamp seeks.
- Verify the Infinity-U, time, 5G, battery, notifications and privacy indicators
  remain clear on opaque and edge-to-edge apps, in fullscreen and after rotation.
  Repeat the general acceptance checklist below for all three profiles.

### Changes from V2

Both hosts used the same secure flag. It was removed only for the lyrics
window. V2 used an independent one-pixel tint blended at 23 percent. The new
code shares the player seed cache and palette builder. Differences can remain
when Now Playing uses supplied key colors or another image URL. The panel
now reserves corner and player space during measurement. Window updates
remain frame-coalesced. The seek UI reads the existing player at one-second
intervals while shown and playing. It cancels pending callbacks on detach.
Lyrics still use the independent boundary schedule. No device performance
numbers have been collected. Per-form positions, progress rings, edge docking
and direct preview resizing are deferred. Width is shared by size class.

## Controls

- Play a song and tap the inset-window button by the Now Playing favorite and
  menu controls. Grant BitChord Dev display-over-other-apps access and return.
- **Long-press that button** for settings or search BitChord settings for
  **Floating lyrics**. Preview text is fictional. No overlay permission is
  required to edit. Swipe the category row to find Calibration and Presets.
- Drag the panel to place it freely. Pinch to resize the window. Text wraps
  and the window grows to fit. Scroll exceptionally long verses vertically.
  Drag near the upper edge to move a scrollable panel.
- Tap for settings, mode and close controls. Hold for size, opacity, style,
  movement lock and a one-minute snooze. Double-tap to expand or minimize.
  Configure gestures individually. A horizontal fling can skip if enabled.
- Choose the Ambient Island preset for tap-to-cycle. In Calibration switch
  between portrait and landscape to adjust each layout. Camera alignment
  uses the reported cutout center below the protected status area. Free mode
  uses manual horizontal and vertical percentages.
- Use **Balanced** first. Battery Saver disables artwork and motion. Enhanced
  Visuals allows native blur if selected and available. Karaoke uses provider
  word start times. Without those the current line stays highlighted.
- Add **Floating lyrics** from Android's Quick Settings editor. The tile toggles
  the overlay or restores input in touch-through mode. The player button also
  restores input. Android may block touches beneath overlays.
- Original lyrics are the default. Optional second lines use BitChord's existing
  Google translation or romanization integration, which can send lyrics to that
  provider. The translation language follows BitChord settings or device locale.
  These lines use original line boundaries only. Preset files cannot enable this
  network feature, automatic activation, touch-through or lock-screen display.
- Lock screen uses the current media subtitle. Android controls media-card
  layout, artwork, and notification visibility. Privacy mode suppresses lyrics
  while locked. The media subtitle may also be visible to Bluetooth controllers.
  Car mode retains the artist. No separate alert channel or lock-screen activity
  was added. The original optional BitChord lock-screen player is independent.

## Performance audit

| Configuration | Observed source behavior |
| --- | --- |
| Upstream | PlaybackService woke twice a second while playing and searched lines from the end. PlayerConnection has a separate foreground progress reporter. |
| V1 disabled | The installed dev debug APK lacked the release R8 pass. No overlay drawing while disabled. The service retained the periodic scan, song conversion and metadata construction. |
| V1 enabled | The panel repeated the search, checked synchronization, queried permission and computed placement on every tick. Window updates were already guarded against identical geometry. Actual text changes were already gated. |
| V2 | Dev release uses R8 and resource shrinking. One cancellable service deadline follows actual media position and playback speed. Binary lookup handles seeks. Only word-timed modes schedule word boundaries. New items invalidate pending lyrics. Display-off suspends deadlines and wake triggers immediate refresh. |

The UI's transport progress flow remains independent. No evidence from source
alone establishes whole-app recomposition, GC pauses, thermal throttling,
audio underruns, GPU saturation or a memory leak. Existing artwork effects and
provider latency remain possible contributors. The new panel uses a bounded
six-cover cache, Coil background decoding, frame-coalesced positioning and
gesture-end persistence. No additional audio engine or polling service runs.

The synthetic lookup test compares indexed reads at the beginning of 1,024
lines against the original backwards search. It is an algorithm check, not
an Android frame-rate benchmark. Actual UI, battery and audio results require
a device.

## Device acceptance checklist

1. Before updating record device model, OS version, refresh rate, app version
   and a baseline. After updating verify logins, local library, playlists,
   V1 text size, opacity, compact state and position. Check production still opens.
2. Repeat the same scroll, search, Now Playing and album-art transitions with
   the overlay off, then on. Repeat with each profile. Listen for dropouts.
3. Seek both directions, switch tracks rapidly, crossfade, change playback
   speed, adjust lyric offset and switch providers. Check empty, plain,
   embedded, instrumental, line-timed and word-timed files and offline playback.
4. Test very long lines, Hindi, CJK, RTL, mixed emoji, large system fonts and
   display scaling. Verify scrolling reveals all text and short lines recover.
5. Drag, snap, lock, pinch repeatedly and rotate mid-gesture. Try both navigation
   modes. Inspect saved portrait and landscape dimensions after restarting.
6. Test every style and all three island states. Check center and side cameras,
   notches, status icons, notifications, privacy indicators and shade access.
   Test opaque status bars, edge-to-edge apps, fullscreen video, gaming and
   keyboard visibility. Check landscape hide, subtitle and pill options.
7. Compare soft, solid and native blur on Android 12+ with system blur enabled
   and disabled. Check fallback on older devices and during system battery saver.
8. Change text colors, tint, opacity, timing, controls and artwork. Save, copy,
   rename, delete and restore presets. Export and reimport a JSON file.
   Reject malformed, oversized and unknown settings. Check optional second lines.
9. Pause from the headset and notification. Test keep-on-pause, privacy,
   lock/unlock, screen wake, Bluetooth and Android Auto. Confirm the floating
   window disappears when locked. Check playback controls remain functional.
10. Test the tile and touch-through recovery, revoke overlay access during play,
    regrant it, repeatedly toggle and close the overlay, stop the service and
    reopen the app. No duplicate windows or stale lines should remain.
11. Compare battery use over equal-length sessions at fixed brightness, volume,
    network and track selection. Test a screen-off session separately.

### Optional profiling with an existing ADB installation

Use a trusted computer with USB debugging authorized. No SDK was installed
locally for this project. Run each scenario three times, with the same album
and warmed cache. Use different filenames for each run.

```powershell
adb shell dumpsys gfxinfo com.dev.bitchord reset
# Repeat one minute of scrolling, opening albums, and using Now Playing.
adb shell dumpsys gfxinfo com.dev.bitchord framestats > v2-balanced-frames.txt
adb shell dumpsys meminfo com.dev.bitchord > v2-balanced-memory.txt
adb shell dumpsys batterystats com.dev.bitchord > v2-balanced-battery.txt
```

Compare janky frame percentage, median and 95th percentile frame times and
total PSS across identical runs. For causal evidence record an Android System
Tracing trace during lag and inspect main thread, RenderThread, GC and audio
scheduling in Perfetto. Keep traces local unless reviewed for private information.

## Boundaries and rollback

WindowManager cannot reliably identify another app's layout, keyboard or
fullscreen state. Fullscreen behavior follows the overlay's insets when
reported. No foreground monitoring, usage access, accessibility, root or
capture is used. Secure apps and OEM policies may suppress the overlay.
The preview uses sample geometry. Real system blur and physical camera placement
require device checks. The overlay follows phone playback, not remote Cast
clocks. Official Last.fm and authenticated add-on credentials are unavailable.

For a reversible fallback turn floating lyrics off, disable automatic activation
and use Battery Saver. Android usually blocks installing version 49 over 50.
For a data-preserving rollback, rebuild the V2 code from commit b0cc060 with a
higher version code than the installed build and the same signer. Verify
that any data written by the newer build is compatible before installing.
Do not blindly downgrade or uninstall. Uninstalling clears app data. Only use
the older release after a verified backup and if you accept losing local state.
