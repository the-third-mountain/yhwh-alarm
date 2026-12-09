# Ten Is Time

Open **YHWH Alarm** from the Android launcher. Inside, Ten Is Time is stuck on
ten. Choose an hour base and a minute base. For example, `10` in base 5 and
`10` in base 17 mean **05:17**. Choose
literal zero for midnight or an exact hour. Alarms repeat daily in local time.
Tap an alarm to edit or delete it, or use its switch to turn it on or off.
An alarm for a local time skipped by daylight saving returns the next day.
When the clock repeats an hour, the alarm uses the first occurrence.

Open the clock menu for **World clock**, **Stopwatch**, **Timer**, and Settings.

**World clock** shows an offline world map and city times. Each `10` uses
its own base for that hour or minute, with literal 0 and 1 where a valid base
cannot express the value as ten. The ordinary local time is on each city card.

**Stopwatch** tracks elapsed time and laps. **Timer** counts down from a
duration chosen as ten in a base. Both keep an ordinary time readout beneath
the changing base. Timer completion uses its own Android notification.

Turn on **Settings → Elarm** for the sound of sheer silence. Confirm the
warning to silence the app and suspend alarm delivery. Turn Elarm back off to
resume your enabled alarms.

Set **Settings → Mo Sleep** to pick a snooze duration or turn snooze off.
The default is 10 minutes. Tap **Mo Sleep** on the ringing screen or in the
alarm notification to snooze that occurrence.

Allow notifications to see, snooze, and dismiss alarms from Android's notification
shade and to hear from YHWH when you correct his math. If Android asks for
precise alarm access, allow it to schedule the alarm. Android controls
lock-screen presentation through its full-screen notification setting.
Alarm audio stops after five minutes if nobody dismisses it.
After Android force-stops the app, open it again to restore scheduling.
See [Android's exact alarm documentation](https://developer.android.com/develop/background-work/services/alarms).

Under **Settings → Appearance**, **שדי · Ember** is the default and **שי · Cloud**
is the cooler palette. The alarm list keeps normal times alongside their bases.

With notifications allowed, YHWH sometimes mumbles about seed before the next
enabled alarm, during local nighttime. With every alarm off, he sends “Abe.
It’s ten. Time to spread that seed.” around 10 a.m. and 10 p.m. Elarm also
silences these messages. **Settings → YHWH messages** opens their Android
notification channel. Android can defer delivery while the phone is idle.

## Build and install

Run `make build` with JDK 21 and Android SDK platform 36. On NixOS,
the supplied `shell.nix` can provide both. Run `make check` for the tests.
Use `make install` to install the APK to `~/.local/share` and add the
`yhwh-alarm` command to `~/.local/bin`. `make device` installs the debug
APK on an adb-connected Android 8.0 or newer device. Use `make uninstall`
to remove the host command and its APK.

Run `make apk-publish` (or `make publish-apk`) to build and publish the debug
APK to the YHWH Android download page. Authenticate Wrangler to the site's
Cloudflare account first. The target uses sibling `yhwh` and `the-third-mountain`
checkouts or clones them into `src/`. Set `APK_PUBLISHER_SOURCE` to use another
`yhwh` checkout. Publish with the same Android debug signing key so
existing dogfood installs can update in place.
