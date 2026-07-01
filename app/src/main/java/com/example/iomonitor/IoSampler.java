package com.example.iomonitor;

import android.os.SystemClock;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class IoSampler {
    private static final int SECTOR_BYTES = 512;

    private final File bridgeFile;
    private IoSnapshot previous;

    IoSampler(File filesDir) {
        this.bridgeFile = new File(filesDir, "io_snapshot.txt");
    }

    String formatForOverlay() {
        IoSnapshot old = previous;
        IoSnapshot now = sample();
        previous = now;
        if (old == null || now.elapsedMs <= old.elapsedMs) {
            return "IO Monitor\ncollecting...\n" + sources(now);
        }
        return formatDelta(old, now);
    }

    private IoSnapshot sample() {
        List<String> readable = new ArrayList<>();
        List<String> denied = new ArrayList<>();

        BridgeSnapshot bridge = readBridgeSnapshot(readable, denied);
        BlockStats blockStats = bridge.blockStats;
        Map<String, Long> vmstat = bridge.vmstat;
        if (!bridge.available) {
            blockStats = readBlockStats(readable, denied);
            vmstat = readKeyValueFile("/proc/vmstat", readable, denied);
        }
        Map<String, Long> meminfo = readKeyValueFile("/proc/meminfo", readable, denied);
        if (!bridge.available) {
            probeUnreadable("/proc/diskstats", denied);
            probeUnreadable("/proc/pressure/io", denied);
            probeUnreadable("/sys/fs/f2fs", denied);
        }

        return new IoSnapshot(
                SystemClock.elapsedRealtime(),
                blockStats.sectorsRead,
                blockStats.sectorsWritten,
                blockStats.ioBusyMs,
                blockStats.weightedIoMs,
                value(vmstat, "pgpgin"),
                value(vmstat, "pgpgout"),
                value(vmstat, "pswpin"),
                value(vmstat, "pswpout"),
                value(meminfo, "Dirty"),
                value(meminfo, "Writeback") + value(meminfo, "WritebackTmp"),
                value(meminfo, "MemAvailable"),
                join(readable),
                join(denied));
    }

    private BridgeSnapshot readBridgeSnapshot(List<String> readable, List<String> denied) {
        Map<String, Long> values = readKeyValueFile(bridgeFile.getAbsolutePath(), readable, denied);
        BridgeSnapshot snapshot = new BridgeSnapshot();
        long timestampMs = value(values, "time_ms");
        if (timestampMs <= 0 || System.currentTimeMillis() - timestampMs > 5000) {
            snapshot.available = false;
            return snapshot;
        }
        snapshot.available = true;
        snapshot.blockStats.sectorsRead = value(values, "sectors_read");
        snapshot.blockStats.sectorsWritten = value(values, "sectors_written");
        snapshot.blockStats.ioBusyMs = value(values, "io_busy_ms");
        snapshot.blockStats.weightedIoMs = value(values, "weighted_io_ms");
        snapshot.vmstat.put("pgpgin", value(values, "pgpgin"));
        snapshot.vmstat.put("pgpgout", value(values, "pgpgout"));
        snapshot.vmstat.put("pswpin", value(values, "pswpin"));
        snapshot.vmstat.put("pswpout", value(values, "pswpout"));
        return snapshot;
    }

    private String formatDelta(IoSnapshot old, IoSnapshot current) {
        double seconds = (current.elapsedMs - old.elapsedMs) / 1000.0;
        double readKb = delta(current.sectorsRead, old.sectorsRead) * SECTOR_BYTES / 1024.0 / seconds;
        double writeKb = delta(current.sectorsWritten, old.sectorsWritten) * SECTOR_BYTES / 1024.0 / seconds;
        double busyPct = clamp(delta(current.ioBusyMs, old.ioBusyMs) / (seconds * 10.0), 0.0, 999.0);
        double weightedPct = clamp(delta(current.weightedIoMs, old.weightedIoMs) / (seconds * 10.0), 0.0, 999.0);
        double pgInKb = delta(current.pgpginKb, old.pgpginKb) / seconds;
        double pgOutKb = delta(current.pgpgoutKb, old.pgpgoutKb) / seconds;
        double swapIn = delta(current.pswpinPages, old.pswpinPages) * 4.0 / seconds;
        double swapOut = delta(current.pswpoutPages, old.pswpoutPages) * 4.0 / seconds;

        String level = "OK";
        if (busyPct > 70 || current.writebackKb > 1024 || swapOut > 512 || writeKb > 4096) {
            level = "HIGH";
        } else if (busyPct > 30 || current.writebackKb > 0 || swapOut > 0 || writeKb > 1024) {
            level = "BUSY";
        }

        return String.format(Locale.US,
                "IO %s\nR %.0f KB/s  W %.0f KB/s\nbusy %.0f%%  wio %.0f%%\npg %.0f/%.0f KB/s  sw %.0f/%.0f KB/s\ndirty %d KB  wb %d KB\navail %d MB\n%s",
                level,
                readKb,
                writeKb,
                busyPct,
                weightedPct,
                pgInKb,
                pgOutKb,
                swapIn,
                swapOut,
                current.dirtyKb,
                current.writebackKb,
                current.memAvailableKb / 1024,
                sources(current));
    }

    private static BlockStats readBlockStats(List<String> readable, List<String> denied) {
        BlockStats total = new BlockStats();
        File[] files = new File("/sys/block").listFiles();
        if (files == null) {
            denied.add("/sys/block");
            return total;
        }
        for (File file : files) {
            String name = file.getName();
            if (!name.startsWith("mmcblk") && !name.startsWith("sd") && !name.startsWith("dm-")) {
                continue;
            }
            File stat = new File(file, "stat");
            try {
                String line = readFirstLine(stat.getAbsolutePath());
                if (line == null) {
                    continue;
                }
                String[] parts = line.trim().split("\\s+");
                if (parts.length < 11) {
                    continue;
                }
                total.sectorsRead += parse(parts[2]);
                total.sectorsWritten += parse(parts[6]);
                total.ioBusyMs += parse(parts[9]);
                total.weightedIoMs += parse(parts[10]);
                readable.add(stat.getAbsolutePath());
            } catch (IOException | SecurityException e) {
                denied.add(stat.getAbsolutePath());
            }
        }
        return total;
    }

    private static Map<String, Long> readKeyValueFile(String path, List<String> readable, List<String> denied) {
        Map<String, Long> values = new HashMap<>();
        try (BufferedReader reader = new BufferedReader(new FileReader(path))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.trim().split("\\s+");
                if (parts.length >= 2) {
                    values.put(parts[0].replace(":", ""), parse(parts[1]));
                }
            }
            readable.add(path);
        } catch (IOException | SecurityException e) {
            denied.add(path);
        }
        return values;
    }

    private static void probeUnreadable(String path, List<String> denied) {
        try {
            readFirstLine(path);
        } catch (IOException | SecurityException e) {
            denied.add(path);
        }
    }

    private static String readFirstLine(String path) throws IOException {
        try (BufferedReader reader = new BufferedReader(new FileReader(path))) {
            return reader.readLine();
        }
    }

    private static String sources(IoSnapshot snapshot) {
        return "src " + snapshot.readableSources + "\ndeny " + snapshot.deniedSources;
    }

    private static long value(Map<String, Long> values, String key) {
        Long value = values.get(key);
        return value == null ? 0 : value;
    }

    private static long parse(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static long delta(long current, long old) {
        return Math.max(0, current - old);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private String join(List<String> values) {
        if (values.isEmpty()) {
            return "-";
        }
        StringBuilder builder = new StringBuilder();
        for (String value : values) {
            if (builder.length() > 0) {
                builder.append(",");
            }
            builder.append(shorten(value));
        }
        return builder.toString();
    }

    private String shorten(String value) {
        return value.replace(bridgeFile.getAbsolutePath(), "bridge")
                .replace("/sys/block/", "")
                .replace("/stat", "")
                .replace("/proc/", "proc:")
                .replace("/sys/fs/", "sysfs:");
    }

    private static final class BlockStats {
        long sectorsRead;
        long sectorsWritten;
        long ioBusyMs;
        long weightedIoMs;
    }

    private static final class BridgeSnapshot {
        boolean available;
        final BlockStats blockStats = new BlockStats();
        final Map<String, Long> vmstat = new HashMap<>();
    }
}
