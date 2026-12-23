package sk.ukf.aisviewer.service.ais;

import sk.ukf.aisviewer.AppLog;
import sk.ukf.aisviewer.service.AppStorage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Upratuje prehliadače, ktoré ostali bežať po natvrdo ukončenej aplikácii
 * (tlačidlo Stop v IntelliJ, Správca úloh). Pri takom ukončení Java nestihne nič zavrieť,
 * preto si aplikácia zapisuje spustené procesy chromedriver a pri ďalšom štarte ukončí tie,
 * ktorých aplikácia už nebeží.
 *
 * <p>Ukončí sa len proces, ktorý: (1) má stále rovnaké PID aj čas spustenia ako pri zápise,
 * (2) je naozaj chromedriver a (3) nemá živého rodiča – iná bežiaca inštancia aplikácie
 * tak o svoj prehliadač nepríde.
 */
public final class OrphanBrowserCleanup {
    private static final Logger LOG = AppLog.get(OrphanBrowserCleanup.class);
    private static final OrphanBrowserCleanup APP = new OrphanBrowserCleanup(
            AppStorage.file("spustene-prehliadace.txt"), "chromedriver");

    private final Path registry;
    private final String processName;

    OrphanBrowserCleanup(Path registry, String processName) {
        this.registry = registry;
        this.processName = processName.toLowerCase(Locale.ROOT);
    }

    public static OrphanBrowserCleanup forApp() {
        return APP;
    }

    /** Zapíše procesy chromedriver, ktoré spustila táto aplikácia (sú jej priamymi potomkami). */
    synchronized void recordOwnProcesses() {
        Set<String> entries = read();
        ProcessHandle.current().children().filter(this::isWatchedProcess).map(OrphanBrowserCleanup::entry)
                .flatMap(Optional::stream).forEach(entries::add);
        write(entries);
    }

    /** Ukončí zapísané procesy, po ktorých aplikácia už nebeží. Vráti počet ukončených. */
    public synchronized int cleanUp() {
        Set<String> keep = new LinkedHashSet<>();
        int killed = 0;
        for (String line : read()) {
            String[] parts = line.split(";");
            if (parts.length != 2) continue;
            long pid;
            long started;
            try {
                pid = Long.parseLong(parts[0].trim());
                started = Long.parseLong(parts[1].trim());
            } catch (NumberFormatException e) {
                continue;
            }
            Optional<ProcessHandle> process = ProcessHandle.of(pid).filter(ProcessHandle::isAlive);
            if (process.isEmpty()) continue; // už skončil
            ProcessHandle handle = process.get();
            if (!startedAt(handle, started) || !isWatchedProcess(handle)) continue; // PID patrí inému procesu
            if (ownerAlive(handle)) {
                keep.add(line); // patrí inej bežiacej inštancii aplikácie
                continue;
            }
            handle.descendants().forEach(ProcessHandle::destroyForcibly);
            handle.destroyForcibly();
            killed++;
            LOG.info("Ukončený prehliadač, ktorý ostal po predchádzajúcom spustení (PID " + pid + ").");
        }
        write(keep);
        return killed;
    }

    private boolean isWatchedProcess(ProcessHandle process) {
        return process.info().command()
                .map(command -> Path.of(command).getFileName().toString().toLowerCase(Locale.ROOT))
                .filter(name -> name.equals(processName) || name.equals(processName + ".exe"))
                .isPresent();
    }

    /** Rodič beží a nie je to iný proces, ktorý len dostal PID mŕtveho rodiča (spustil sa neskôr). */
    private static boolean ownerAlive(ProcessHandle process) {
        Instant childStart = process.info().startInstant().orElse(null);
        return process.parent()
                .filter(ProcessHandle::isAlive)
                .filter(parent -> childStart == null || parent.info().startInstant()
                        .map(parentStart -> !parentStart.isAfter(childStart)).orElse(true))
                .isPresent();
    }

    private static boolean startedAt(ProcessHandle process, long epochMillis) {
        return process.info().startInstant().map(start -> start.toEpochMilli() == epochMillis).orElse(false);
    }

    private static Optional<String> entry(ProcessHandle process) {
        return process.info().startInstant().map(start -> process.pid() + ";" + start.toEpochMilli());
    }

    private Set<String> read() {
        Set<String> entries = new LinkedHashSet<>();
        if (!Files.isRegularFile(registry)) return entries;
        try {
            Files.readAllLines(registry, StandardCharsets.UTF_8).stream()
                    .map(String::trim).filter(line -> !line.isEmpty()).forEach(entries::add);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Zoznam spustených prehliadačov sa nepodarilo prečítať.", e);
        }
        return entries;
    }

    private void write(Set<String> entries) {
        try {
            if (entries.isEmpty()) {
                Files.deleteIfExists(registry);
            } else {
                AppStorage.writeAtomically(registry, String.join(System.lineSeparator(), entries));
            }
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Zoznam spustených prehliadačov sa nepodarilo uložiť.", e);
        }
    }
}
