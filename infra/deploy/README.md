# Cloud deployment

One small Ubuntu VM on **Azure for Students** (B2ats_v2: 2 vCPUs, 1 GB memory, in the 12-month free VM services, or the next small size the subscription allows) runs everything with Docker Compose:

| Container | What |
|---|---|
| `caddy` | HTTPS on ports 80 and 443. Gets and renews a Let's Encrypt certificate for the VM's Azure DNS name by itself, and passes WebSocket (`/ws`) through |
| `server` | The Spring Boot jar with the `prod` profile (`server/src/main/resources/application-prod.yml`), heap limited to 320 MB |
| `db` | PostgreSQL 17 with small memory settings. Data stays in a Docker volume |

The VM also gets 2 GB of swap. The jar is built on a developer PC and uploaded, so the VM never runs Gradle.

## Deploy (Windows)

From the project folder (or the review folder):

```powershell
powershell -ExecutionPolicy Bypass -File tools\deploy\azure-deploy.ps1
```

It checks first and is safe to run again:

1. Installs the Azure CLI with winget if missing, checks the OpenSSH client and JDK 21, creates an SSH key (`%USERPROFILE%\.ssh\campus-hangout-azure`).
2. Signs in to Azure (browser), picks the Azure for Students subscription, creates the resource group `campus-hangout-rg` and the VM `campus-hangout-vm` with a DNS name such as `campus-hangout-1a2b3c.koreacentral.cloudapp.azure.com`. Student subscriptions allow only some regions, so it tries Korea Central first and then others.
3. Builds `server` with `gradlew bootJar`, uploads the jar and the files in this folder to `/opt/campus-hangout`.
4. Runs `deploy.sh` on the VM. On the first run it writes `.env` with random secrets (database password, JWT secret). They exist only on the VM.
   If `%LOCALAPPDATA%\CampusHangout\firebase-service-account.json` exists (or `-FirebaseKey <path>` is given), it is uploaded too and push notifications are turned on; see [push notifications](../../docs/guides/push-notifications.md). Without it everything else works.
5. Checks `https://<name>/api/v1/ping` from the PC.

What was created is saved in `%LOCALAPPDATA%\CampusHangout\azure.json`.

| Action | Command (add to the line above) |
|---|---|
| Redeploy after new commits | (no option) |
| Status and URL | `-Action status` |
| Server and Caddy logs | `-Action logs` |
| Terminal on the VM | `-Action ssh` |
| Stop the VM to save credit (data stays) | `-Action stop`, later `-Action start` |
| Make an account admin (after the admin feature is merged) | `-Action make-admin -AdminEmail someone@cau.ac.kr` |
| Review student IDs by an admin instead of approving them right away | `-AutoApprove false` |
| Use a Firebase key from another place (push notifications) | `-FirebaseKey C:\path\to\key.json` |
| Delete everything (asks first, cannot be undone) | `-Action remove` |

## After deploying

```powershell
# Demo students, hangouts, chats, friends and waiting Knocks
powershell -ExecutionPolicy Bypass -File tools\dev\demo-data.ps1 -BaseUrl https://<name>
# The app for this server: builds the APK, copies it to Downloads, installs it on connected phones and emulators
powershell -ExecutionPolicy Bypass -File tools\dev\android-apk.ps1
```

## Region and size

Azure for Students allows each subscription only some regions, and a region can be out of a size. Before creating the VM, `azure-deploy.ps1` reads:

- the allowed regions from the policy "Allowed resource deployment regions" (Azure portal > Policy > Assignments), when the subscription shows it,
- the sizes each region offers to the subscription (`az vm list-skus`) and the vCPU quota left (`az vm list-usage`).

It then asks Azure to check each size first (`az vm create --validate`, which creates nothing and prints Azure's reasons) and creates the VM with the first one accepted, in this order: `Standard_B2ats_v2`, `Standard_B2ts_v2` and `Standard_B1s` (Azure's 12-month free VM sizes), then `Standard_B2als_v2`, `Standard_B1ms`, `Standard_B2s` and `Standard_B2s_v2` (paid from the credit). Each refusal is printed with its code: `RequestDisallowedByAzure` means the region is not allowed, `SkuNotAvailable` means the region is out of that size, `QuotaExceeded` means the vCPU quota is used up. A reason about the settings themselves (the same in every region) stops the script right away. To choose yourself: `-Location <region>` and `-Size <size>`.

## Cost

On Azure for Students: the B2ats_v2, B2ts_v2 and B1s VM sizes and a 64 GB premium disk are in the 12 month free services; the public IPv4 address is a few dollars a month from the US$100 credit. Another size, when none of those was possible, is paid from the credit; `-Action status` shows the size in use. Stop the VM when it is not needed (`-Action stop`).

## Files

| File | Where it runs |
|---|---|
| `cloud-init.yaml` | First boot of the VM: Docker, swap, `/opt/campus-hangout` |
| `compose.yml`, `Caddyfile`, `Dockerfile` | `/opt/campus-hangout` on the VM |
| `deploy.sh` | On the VM, started by `azure-deploy.ps1`: writes `.env` once, starts the stack, waits for the server |
