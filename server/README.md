# Schedule service

Runs the timer and schedules of the Polperro 30L app, so they work when the phone is away or off. It is one Python file without extra packages. It needs a computer that is always on, on the same network as the dehumidifier.

## TrueNAS SCALE

1. Make a folder and download the file. Change `apps_pool` to your pool, here and in the YAML.

```bash
sudo mkdir -p /mnt/apps_pool/polperro30l/data
sudo curl -fL -o /mnt/apps_pool/polperro30l/server.py https://raw.githubusercontent.com/AfroUSApl/Polperro30L/main/server/server.py
```

2. Open **Apps → Discover Apps → ⋮ → Install via YAML**, name it `polperro30l`, and paste [compose.yaml](compose.yaml). Set `TZ` to your time zone.

3. In the app, open **Settings → Schedules → Set up the schedule service**, type the server's address and tap **Save and test**. The app tells the service where the dehumidifier is.

Any other computer with Docker works too: put the paths you use in `compose.yaml` and run `docker compose up -d`.

## Good to know

- If the dehumidifier doesn't answer, it tries again every 30 seconds for 10 minutes. The app shows the result under **What happened**.
- An action more than 10 minutes late is skipped, for example after a power cut.
- There is no password: anyone on your home network can use it, just as they can already control the dehumidifier. Don't open port 8097 to the internet.
- Schedules are kept in `data/polperro30l.json`.
