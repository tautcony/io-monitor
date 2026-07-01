#!/usr/bin/env bash
set -euo pipefail

PACKAGE="com.example.iomonitor"
REMOTE_SCRIPT="/data/local/tmp/io-monitor-bridge.sh"

adb shell "cat > '${REMOTE_SCRIPT}'" <<'EOF'
#!/system/bin/sh
PACKAGE="com.example.iomonitor"
DEBUG_OUT="/sdcard/Android/data/${PACKAGE}/files/io_snapshot.txt"
TMP="/data/local/tmp/io-monitor-snapshot.tmp"

sum_block_stats() {
  SR=0
  SW=0
  BUSY=0
  WIO=0
  for f in /sys/block/mmcblk*/stat /sys/block/sd*/stat; do
    [ -r "$f" ] || continue
    set -- $(cat "$f")
    SR=$((SR + $3))
    SW=$((SW + $7))
    BUSY=$((BUSY + $10))
    WIO=$((WIO + $11))
  done
}

vm_value() {
  awk -v key="$1" '$1 == key { print $2; found=1; exit } END { if (!found) print 0 }' /proc/vmstat
}

while true; do
  sum_block_stats
  {
    echo "time_ms $(date +%s)000"
    echo "sectors_read ${SR}"
    echo "sectors_written ${SW}"
    echo "io_busy_ms ${BUSY}"
    echo "weighted_io_ms ${WIO}"
    echo "pgpgin $(vm_value pgpgin)"
    echo "pgpgout $(vm_value pgpgout)"
    echo "pswpin $(vm_value pswpin)"
    echo "pswpout $(vm_value pswpout)"
  } > "$TMP"
  run-as "$PACKAGE" sh -c "mkdir -p files && cat > files/io_snapshot.txt" < "$TMP"
  mkdir -p "/sdcard/Android/data/${PACKAGE}/files" >/dev/null 2>&1 || true
  cp "$TMP" "$DEBUG_OUT" >/dev/null 2>&1 || true
  sleep 1
done
EOF

adb shell "chmod 755 '${REMOTE_SCRIPT}'"
adb shell "if [ -f /data/local/tmp/io-monitor-bridge.pid ]; then kill \$(cat /data/local/tmp/io-monitor-bridge.pid) >/dev/null 2>&1 || true; fi"
adb shell "setsid sh -c 'echo \$\$ > /data/local/tmp/io-monitor-bridge.pid; exec sh \"${REMOTE_SCRIPT}\"' >/dev/null 2>&1 &"

echo "Started adb I/O bridge. Snapshot:"
sleep 2
adb shell "run-as '${PACKAGE}' sh -c 'cat files/io_snapshot.txt'"
