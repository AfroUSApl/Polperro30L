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
- Home screen widget with the humidity and a power button
- Timer and schedules, run by a [small service](server/README.md) on a home server such as TrueNAS
- **More apps** on the About page: install or update my other apps, ChargeLog, Watch9 and S5 Vacuum
- Light and dark theme, and updates from here on GitHub

## What you need

- A Polperro L30. If it is not on your Wi-Fi yet, **Settings → Dehumidifier → Connect it to my Wi-Fi** does that through the dehumidifier's own hotspot. This part is new and not yet tested on a real unit
- A phone with Android 8 or newer on the same home network

It supports the Gree module that reports model **13805**. Other dehumidifiers that use EWPE Smart may have other modes, so the app does not control them.

## Good to know

- **Keep the dehumidifier's internet access.** Newer Gree modules may stop answering on the home network when they can't reach their own cloud. The app itself never uses that cloud.
- Give the dehumidifier a fixed address in your router (a static DHCP lease).
- Away from home, use a VPN into your home network.
- Mute also silences the dehumidifier's own full tank alarm.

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
