package com.example.iomonitor;

final class IoSnapshot {
    final long elapsedMs;
    final long sectorsRead;
    final long sectorsWritten;
    final long ioBusyMs;
    final long weightedIoMs;
    final long pgpginKb;
    final long pgpgoutKb;
    final long pswpinPages;
    final long pswpoutPages;
    final long dirtyKb;
    final long writebackKb;
    final long memAvailableKb;
    final String readableSources;
    final String deniedSources;

    IoSnapshot(
            long elapsedMs,
            long sectorsRead,
            long sectorsWritten,
            long ioBusyMs,
            long weightedIoMs,
            long pgpginKb,
            long pgpgoutKb,
            long pswpinPages,
            long pswpoutPages,
            long dirtyKb,
            long writebackKb,
            long memAvailableKb,
            String readableSources,
            String deniedSources) {
        this.elapsedMs = elapsedMs;
        this.sectorsRead = sectorsRead;
        this.sectorsWritten = sectorsWritten;
        this.ioBusyMs = ioBusyMs;
        this.weightedIoMs = weightedIoMs;
        this.pgpginKb = pgpginKb;
        this.pgpgoutKb = pgpgoutKb;
        this.pswpinPages = pswpinPages;
        this.pswpoutPages = pswpoutPages;
        this.dirtyKb = dirtyKb;
        this.writebackKb = writebackKb;
        this.memAvailableKb = memAvailableKb;
        this.readableSources = readableSources;
        this.deniedSources = deniedSources;
    }

    static IoSnapshot empty(String deniedSources) {
        return new IoSnapshot(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, "", deniedSources);
    }
}
