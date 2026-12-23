# Hermes
Notifies for expiring insurance, inspection, vignette or obligations for your car.


# Clone
```shell
git clone git@github.com:hsiliev/hermes.git
```

# Install
Use the `scripts/install-ubuntu.sh` script to install the app as a systemd service.

Use the `scripts/update.sh` script to update the app.

## Configuration
- HTTP port: defaults to 8080. You can change it by setting an environment variable in `/etc/hermes/hermes.env` (created by the installer):
  ```shell
  SERVER_PORT=9090
  ```

- Other settings (mail credentials, JVM options, Spring profile) can also be set in `/etc/hermes/hermes.env`.
- Mail password can be changed by regenerating the app password as described in [Google's documentation](https://support.google.com/accounts/answer/185833?hl=en).

   
## Apply changes   
Restart the service after changing settings:
```shell
sudo systemctl restart hermes.service
```

# Debug
```shell
# create data dir in the repo root
mkdir data
# copy productive db
scp root@your-server:/opt/hermes/data/hermes.mv.db data/hermes.mv.db
```

