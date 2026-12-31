# Polperro 30L

A simple Android remote for the Polperro L30 dehumidifier. It talks to the dehumidifier directly on your home network. No cloud account, no ads.

**[Download the newest version](../../releases/latest)** · [What's new](CHANGELOG.md)

| Home | Standby | Mode | Schedules |
|---|---|---|---|
| ![Home screen, laid out like the front panel](docs/home.png) | ![Only the power button stays lit](docs/standby.png) | ![Choosing a mode](docs/mode.png) | ![Two schedules](docs/schedules.png) |

![On a tablet lying down, with the buttons in one row](docs/tablet.png)

*Screenshots show sample data.*

## What it does

- A Home screen laid out like the dehumidifier's own front panel
- Shows the humidity, temperature and air quality in the room
- Power, target humidity (30 to 80%), modes (Dehumidify, Dry clothes, Purify) and fan speed
- Display light, swing, UV and ion, mute and child lock
- Warns about a full or missing water tank, a filter that needs cleaning, and faults, with notifications
- Seven Home screen widgets:
  - **1x1:** Power, or Humidity
  - **2x1:** Humidity and power, or Target humidity with − and +
  - **3x1:** Humidity and power
  - **4x1:** Humidity, the three modes and power
  - **4x2:** Control panel with humidity, power, modes and target

  <img src="docs/widgets.png" width="380" alt="The seven widgets">

- Timer: turns off or on after 1 to 24 hours. The phone does it, no server needed
- Optional schedules by day and time, run by a [small service](server/README.md) on a home server such as TrueNAS
- **More apps** on the About page: install or update my other apps, ChargeLog, Watch9 and Vacuum
- Light and dark theme, and updates from here on GitHub

## What you need

- A Polperro L30. If it is not on your Wi-Fi yet, **Settings → Dehumidifier → Connect it to my Wi-Fi** does that through the dehumidifier's own hotspot. This part is new and not yet tested on a real unit
- A phone or tablet with Android 6 or newer on the same home network. On old Androids, Android System WebView must be version 88 or newer

Tested on:

| Device | Android |
|---|---|
| Samsung Galaxy Note 20 Ultra | 13 |
| Samsung Galaxy Tab A9 | 16 |
| Lenovo Yoga Tab 3 (YT3-X50F) | 6.0.1, with WebView 95 |

It supports the Gree module that reports model **13805**. Other dehumidifiers that use EWPE Smart may have other modes, so the app does not control them.

## Good to know

- **Keep the dehumidifier's internet access.** Newer Gree modules may stop answering on the home network when they can't reach their own cloud. The app itself never uses that cloud.
- Give the dehumidifier a fixed address in your router (a static DHCP lease).
- Away from home, use a VPN into your home network.
- Mute also silences the dehumidifier's own full tank alarm.

## If something goes wrong

The same answers are in the app, in **Settings → Help**.

<details><summary>Play Protect says "App scan recommended"</summary>

This is normal. This app comes from GitHub, not the Play Store, so each new version is a file Google hasn't seen before.

Tap **Scan app** and wait for the result. You can also open **More details** and choose **Install without scanning**.

</details>

<details><summary>An update takes long or gets stuck</summary>

The app downloads and checks the file, then Android installs it. That can take half a minute.

- Look for a question from Android or Play Protect and answer it.
- If Android does nothing for 25 seconds, the app tries once more by itself.
- If that doesn't help, **Try again** appears. If you have just answered a question, wait a minute first.

</details>

<details><summary>It gets stuck every time, on a rooted phone</summary>

Play Protect may be trying to ask you something, but its window closes before you see it. This happened on a phone with Magisk and the **zygisk-detach** module.

What helped there: in Magisk's DenyList, untick everything under **Google Play Store**, update the Play Store and your Zygisk module, then restart. Leave Play Protect on.

</details>

<details><summary>Android won't let the app install updates</summary>

Open Android's settings for this app and turn on **Install unknown apps** or **Allow from this source**. Then check for updates again.

</details>

<details><summary>The app can't reach the dehumidifier</summary>

- The phone must be on your home Wi-Fi, not mobile data or a guest network.
- Check that the dehumidifier is plugged in.
- Its address may have changed: **Settings → Dehumidifier → Find my dehumidifier**. A fixed address in your router prevents this.
- Don't block its internet access. Its Wi-Fi module may stop answering at home when it can't reach its maker's cloud.

</details>

<details><summary>I have a new router or Wi-Fi password</summary>

Go to **Settings → Dehumidifier → Connect it to my Wi-Fi** and follow the steps. Only 2.4 GHz networks work. If it doesn't work, the EWPE Smart app can do this step too.

</details>

<details><summary>It says my model isn't supported</summary>

The app controls only the Gree model number **13805**. Other dehumidifiers have different modes, and a wrong command could set something you didn't choose.

</details>

<details><summary>The buttons are faded and don't work</summary>

The dehumidifier is in standby. Turn it on with the power button. With a full tank, only the power button, child lock, WiFi and Timer work.

</details>

<details><summary>I don't get a notification when the tank is full</summary>

- Check **Settings → Notifications** and send a test.
- The app looks about every 15 minutes, and only at home on Wi-Fi. Android can delay it while the phone sleeps.
- Set the app's battery use to **Unrestricted** in Android's settings.
- **Mute** also silences the dehumidifier's own alarm.

</details>

<details><summary>Can I use it on an old tablet?</summary>

Yes, from Android 6. **Android System WebView** must be version 88 or newer; you can update it in the Play Store.

If the tablet's browser can't open GitHub, its certificates are too old. Download the APK on a computer and install it with ADB. The app brings its own certificates, so it can update itself afterwards.

```
adb install -r Polperro30L.apk
```

For a control panel that is always visible, turn on **Settings → Screen → Keep screen on**.

</details>

<details><summary>How do I add a widget?</summary>

Hold a finger on an empty place on your Home screen, tap **Widgets** and find **Polperro 30L**. There are seven, from 1x1 to 4x2, and you can resize them.

The values are refreshed about every 15 minutes. They turn grey when they are older than 45 minutes. Tap the power button then to get a new reading.

The mode and target buttons work while the dehumidifier is on and the tank is in place.

</details>

<details><summary>Child lock doesn't react</summary>

Hold it for 5 seconds, until it shows ON or OFF. A short tap does nothing, so it can't happen by accident.

</details>

<details><summary>Can I turn WiFi off?</summary>

Not from the app: it needs Wi-Fi to reach the dehumidifier. The WiFi button shows ON while it is connected. Tap it again to open the connection page.

</details>

<details><summary>How do I set the humidity?</summary>

Tap **Humidity** once to see the target, and again to add 5%. After 80% comes 30%, like on the panel. It is sent when you stop tapping.

</details>

<details><summary>Can I choose only UV or only Ion?</summary>

Only on the dehumidifier's own panel. Over Wi-Fi it accepts both on or both off. When you choose one on the panel, it reports just "on", so the app then lights both.

</details>

<details><summary>Target and fan can't be changed</summary>

**Dry clothes** always aims for 50% with the high fan. **Purify** has no target. Choose **Dehumidify** to set them yourself.

</details>

<details><summary>How does the timer work?</summary>

Tap **Timer** once to see the hours, and again to add one: 01 to 24, and then 00, which means off. It is set 3 seconds after your last tap. Then the button counts down.

It turns the dehumidifier off when it is on, and on when it is off.

Your **phone** sends the command, because the dehumidifier doesn't run timers sent over Wi-Fi. The phone must be on and on your home Wi-Fi at that time. If it isn't, the app keeps trying for an hour and tells you. The app can be closed, but not with **Force stop**.

Android may show an alarm clock icon while a timer is set. The dehumidifier's own panel **keeps showing 00**. Its timer is a separate one, and the app can't see it.

</details>

<details><summary>Do I need a home server?</summary>

No. It is only for **schedules** on set days and times, so they work when your phone is away.

</details>

## Privacy

The app talks to your dehumidifier, to GitHub to look for new versions, and to your own schedule service if you set one up. It has no ads, accounts or tracking. Your Wi-Fi password goes only to the dehumidifier during setup, and is not saved.

| What | When | What is sent |
|---|---|---|
| Update check | Automatically, to GitHub. You can turn it off | Nothing about you |
| Usage stats | Only if you tap **Yes, count me**, asked once | App version, Android version and phone model, once after installing and once after each update, through Google Forms. For example `update, 0.4, Android 13, samsung SM-N9860` |
| More apps | Only when you open **Settings → About** | Nothing about you. It downloads the version number of my other apps from GitHub, and an app if you tap Install |
| Report | Only when you press **Send** in **Settings → Log and report** | The app's log, phone model, Android version, the dehumidifier's model and values, and what you write, through Google Forms. Network addresses and device numbers are taken out. You can read it first |

Change your answer about usage stats any time in **Settings → About**.

## Credits

The protocol was worked out by [gree-remote](https://github.com/tomikaa87/gree-remote). The dehumidifier's codes come from [ha-ewpe-local](https://github.com/mysteriousdev777/ha-ewpe-local) (MIT licence). The hotspot setup follows [gree-ac-local-control](https://github.com/LowCaffeine/gree-ac-local-control) (MIT licence).

Not affiliated with Polperro, Gree or EWPE.
