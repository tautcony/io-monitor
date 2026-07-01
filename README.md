# IO Monitor

Small Android floating-window monitor for checking whether the device is in an I/O pressure period after boot.

## Verified on Leaf5 through adb shell

Readable:

- `/proc/vmstat`: page in/out, swap in/out, dirty/writeback counters.
- `/proc/meminfo`: `MemAvailable`, `Dirty`, `Writeback`.
- `/proc/mounts`: confirms `/data` is `f2fs`.
- `/sys/block/mmcblk0/stat` and `/sys/block/mmcblk1/stat`: block-device read/write sectors and I/O busy time.

Denied on this device:

- `/proc/diskstats`
- `/proc/pressure/io`
- `/sys/fs/f2fs/*`

An ordinary app UID is stricter than `adb shell` on this build. Verified through `run-as com.example.iomonitor`:

- readable: `/proc/meminfo`, `/proc/mounts`
- denied: `/proc/vmstat`, `/sys/block/*/stat`, `/proc/diskstats`, `/proc/pressure/io`, `/sys/fs/f2fs/*`

So full I/O fields require ADB bridge mode below.

## Overlay fields

- `R/W KB/s`: block-device read/write throughput estimated from `/sys/block/*/stat`.
- `busy`: block-device I/O busy percentage from field 10 in `/sys/block/*/stat`.
- `wio`: weighted I/O time percentage from field 11 in `/sys/block/*/stat`.
- `pg`: kernel page-in/page-out rate from `/proc/vmstat`.
- `sw`: swap-in/swap-out rate from `/proc/vmstat`.
- `dirty/wb`: dirty and writeback memory from `/proc/meminfo`.
- `avail`: available memory from `/proc/meminfo`.

## ADB bridge mode

On Leaf5, an ordinary app UID cannot read `/proc/vmstat` or `/sys/block/*/stat`; SELinux denies them as `untrusted_app`.

For full I/O numbers while debugging over USB, run:

```bash
tools/start-adb-io-bridge.sh
```

The script starts a background `adb shell` sampler. It reads privileged counters as `shell`, then writes the snapshot into the app private directory through `run-as com.example.iomonitor`:

```text
/data/user/0/com.example.iomonitor/files/io_snapshot.txt
```

The APK reads this bridge file first. If the file is stale or missing, it falls back to app-readable sources only. The script also writes a best-effort debug copy to `/sdcard/Android/data/com.example.iomonitor/files/io_snapshot.txt`, but the APK does not depend on that copy.

## Build

Open this directory in Android Studio and build `app`.

The current machine does not have a working Android SDK/Gradle CLI, so the project has not been locally packaged here.

## GitHub Actions

This repository includes `.github/workflows/android.yml`.

Push `io-monitor-apk` as the repository root, then run the `Android APK` workflow. The debug APK is uploaded as the `io-monitor-debug-apk` artifact.
