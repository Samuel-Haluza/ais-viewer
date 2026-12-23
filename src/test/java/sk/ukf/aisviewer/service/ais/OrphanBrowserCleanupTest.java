package sk.ukf.aisviewer.service.ais;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Namiesto chromedrivera sa sleduje neškodný proces „ping“. */
@EnabledOnOs(OS.WINDOWS)
class OrphanBrowserCleanupTest {

    @Test
    void killsProcessWhoseOwnerIsGone(@TempDir Path dir) throws Exception {
        // PowerShell spustí ping a hneď skončí → ping ostane bez rodiča (ako po Stop v IntelliJ)
        Process launcher = new ProcessBuilder("powershell", "-NoProfile", "-Command",
                "(Start-Process ping -ArgumentList '-n','120','127.0.0.1' -WindowStyle Hidden -PassThru).Id")
                .redirectErrorStream(true).start();
        String output = new String(launcher.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        assertTrue(launcher.waitFor(30, TimeUnit.SECONDS));
        long pid = Long.parseLong(output.lines().reduce((a, b) -> b).orElseThrow().trim());
        ProcessHandle orphan = ProcessHandle.of(pid).orElseThrow();
        try {
            Path registry = dir.resolve("procesy.txt");
            Files.writeString(registry, pid + ";" + orphan.info().startInstant().orElseThrow().toEpochMilli());

            assertEquals(1, new OrphanBrowserCleanup(registry, "ping").cleanUp());
            assertTrue(orphan.onExit().get(10, TimeUnit.SECONDS) != null);
            assertFalse(orphan.isAlive());
            assertFalse(Files.exists(registry), "zoznam sa po uprataní vyprázdni");
        } finally {
            orphan.destroyForcibly();
        }
    }

    @Test
    void keepsProcessOfRunningApplication(@TempDir Path dir) throws Exception {
        // ping spustený priamo testom má živého rodiča → patrí bežiacej aplikácii, nesmie sa zabiť
        Process own = new ProcessBuilder("ping", "-n", "120", "127.0.0.1").start();
        try {
            Path registry = dir.resolve("procesy.txt");
            OrphanBrowserCleanup cleanup = new OrphanBrowserCleanup(registry, "ping");
            cleanup.recordOwnProcesses();
            assertTrue(Files.readString(registry).startsWith(own.pid() + ";"));

            assertEquals(0, cleanup.cleanUp());
            assertTrue(own.isAlive());
            assertTrue(Files.readString(registry).startsWith(own.pid() + ";"), "záznam ostane na ďalší štart");
        } finally {
            own.destroyForcibly();
        }
    }

    @Test
    void ignoresFinishedAndReusedProcessIds(@TempDir Path dir) throws IOException {
        Path registry = dir.resolve("procesy.txt");
        long self = ProcessHandle.current().pid();
        // neexistujúci proces, nezmysel a PID tohto testu s iným časom spustenia (PID dostal iný proces)
        Files.writeString(registry, "999999999;1\nnezmysel\n" + self + ";1\n");

        assertEquals(0, new OrphanBrowserCleanup(registry, "java").cleanUp());
        assertTrue(ProcessHandle.current().isAlive());
        assertFalse(Files.exists(registry));
    }
}
