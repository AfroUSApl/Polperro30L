# Polperro 30L

A simple Android remote for the Polperro L30 dehumidifier. It talks to the dehumidifier directly on your home network. No cloud account, no ads.

**[Download the newest version](../../releases/latest)** · [What's new](CHANGELOG.md)

| Home | Mode |
|---|---|
| ![Home screen, laid out like the front panel](docs/home.png) | ![Choosing a mode](docs/mode.png) |

*Screenshots show sample data.*

## What it does

- A Home screen laid out like the dehumidifier's own front panel
- Shows the humidity, temperature and air quality in the room
- Power, target humidity (30 to 80%), modes (Dehumidify, Dry clothes, Purify) and fan speed
- Display light, swing, UV and ion, mute and child lock
- Warns about a full or missing water tank, a filter that needs cleaning, and faults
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

The app talks to two places only: your dehumidifier, and GitHub to look for new versions. It sends no usage data. Your Wi-Fi password goes only to the dehumidifier during setup, and is not saved.

## Credits

The protocol was worked out by [gree-remote](https://github.com/tomikaa87/gree-remote). The dehumidifier's codes come from [ha-ewpe-local](https://github.com/mysteriousdev777/ha-ewpe-local) (MIT licence). The hotspot setup follows [gree-ac-local-control](https://github.com/LowCaffeine/gree-ac-local-control) (MIT licence).

Not affiliated with Polperro, Gree or EWPE.
