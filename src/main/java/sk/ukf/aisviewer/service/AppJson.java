package sk.ukf.aisviewer.service;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

/** Spoločné nastavenie Gson a načítanie JSON súborov, ktoré sú súčasťou aplikácie (resources). */
public final class AppJson {
    /** Kompaktný JSON – na čítanie katalógov a informačných listov. */
    public static final Gson PLAIN = new GsonBuilder().create();
    /** Čitateľne odsadený JSON – na súbory, ktoré aplikácia ukladá (cache, plán, katalóg z nástroja). */
    public static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().create();

    private AppJson() {
    }

    /** Je súbor s touto absolútnou cestou (napr. „/study-plans/ai22b-fulltime.json“) v aplikácii? */
    static boolean resourceExists(String resource) {
        return AppJson.class.getResource(resource) != null;
    }

    /**
     * Načíta JSON z resources v UTF-8. Ak súbor chýba alebo sa nedá prečítať,
     * vyhodí IllegalStateException so správou {@code errorPrefix + resource}.
     */
    static <T> T readResource(String resource, Class<T> type, String errorPrefix) {
        InputStream stream = AppJson.class.getResourceAsStream(resource);
        if (stream == null) throw new IllegalStateException(errorPrefix + resource);
        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return PLAIN.fromJson(reader, type);
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException(errorPrefix + resource, e);
        }
    }
}
