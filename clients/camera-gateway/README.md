# H5.13.2.2 Gateway

Windows writable-file flush repair; camera/FTPS field testing remains required. Earlier notes below are historical.

---

# LensDrop H5.13 Camera FTPS Gateway — engineering pilot

Use a **dedicated Windows computer** reachable by camera over the isolated event LAN. The Hostinger Node application does not run an FTP server. Cameras use implicit FTPS (camera must support it); this gateway verifies username/password, isolates each photographer's FTP root, retains original inbound JPEG files, and uploads to the associated photographer's event over HTTPS using existing 1 MiB resumable cloud protocol.

## Install / configuration

1. On Windows 11, install Node 22, extract this folder and run `npm install` in this folder. Requires internet for the pinned `ftp-srv` 4.6.3 dependency (not shipped here).
2. Choose a **private** data directory and copy `camera-gateway.example.json` to `camera-gateway.json` (never commit this file). Set LAN IP in `pasv_address`, bind and firewall ports (control 2990, passive 31000-31015); do not expose these ports to the public Internet.
3. Create a trusted TLS certificate/key with the camera's supported certificate mode. Use its full private paths. FTPS (implicit) is mandatory by default.
4. In LensDrop Admin, select the **existing photographer identity** and create an upload-only Camera Gateway token for that photographer using `POST /v1/devices/{photographer-device-id}/camera-gateway-tokens` (Admin authorization). Copy its one-time **delegated gateway token** into a secure terminal environment on the Windows machine. Do not use the Master Admin Key or the Android phone's existing token.
5. Supply `LENSDROP_CAMERA_GATEWAY_CONFIG` with the private JSON path; set `LENSDROP_CAMERA_PASSWORD`, `LENSDROP_GATEWAY_DEVICE_TOKEN`, `LENSDROP_GATEWAY_DEVICE_ID`, `LENSDROP_GATEWAY_EVENT_ID`, `LENSDROP_GATEWAY_CLOUD_URL` in your terminal, then run `node tools/account.cjs add camera01`. Clear those environment values after. The camera sees only the dedicated `camera01` username/password, **never** the cloud token.
6. Start via `node server.cjs`. Set the camera's FTP protocol to implicit FTPS (where supported), host LAN IP, TCP port, passive mode, username and password. Shoot a fresh JPEG. In LensDrop Admin or Android open Camera Inbox. It must remain private until explicit assignment and publishing.

For cameras with **only plain FTP**, the default configuration rejects it. On an isolated, physically protected LAN only, the operator can explicitly set `transport: "ftp"` and `LENSDROP_EXPLICIT_INSECURE_FTP_LAN=I_ACCEPT_PLAINTEXT_LAN_RISK` (never port forward). FTP sends credentials and photos in plaintext; prefer the manufacturer's Android transfer app and Watch Folder if secure isolation cannot be guaranteed.

## Safety and limitations

- Configure unique camera filenames. Some FTP clients can overwrite an already uploaded name in the server's drop folder; configure counter reset/overwrite behavior accordingly. Originals remain on the camera; gateway files are **not** deleted automatically.
- Source files must be JPEG, stable for at least 7 seconds and at most 64 MiB. The gateway has a durable `jobs/` record, per-event upload identity, stable `seen/` checkpoint and immutable `spool/` copy per photographer/event/content digest; retry jobs survive a restart. Cloud receipts are verified before `uploaded` is recorded. Test camera manufacturer FTPS interoperability and Windows firewalls on site.
- Back up `data_dir`, account configuration, certificate/key and the Hostinger private data directory before upgrades. Files may contain guest photos and camera credentials. Set NTFS ACLs restricting access to the service account and Administrators.
- Events and photographer scopes are fixed per account. Gateway does not assign new files to a personal/group QR, does not publish to gallery/slideshow, and never deletes source originals on cloud receipt.
- The gateway requires **separate Windows Node service**; no FTPS integration was hardware-tested or verified on Hostinger. `camera-gateway.json` contains cloud device tokens in plaintext protected by host ACLs and must never be uploaded to GitHub.
