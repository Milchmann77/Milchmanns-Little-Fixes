package net.milchmann77.milifi.compat.cc;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;

import dan200.computercraft.api.filesystem.IMount;
import dan200.computercraft.api.lua.IComputerSystem;
import dan200.computercraft.api.lua.ILuaAPI;
import dan200.computercraft.api.lua.ILuaContext;

/**
 * Lua-Programme, die milifi jedem Computer mitgibt: die Textverarbeitung
 * "word" samt Hilfeseite.
 *
 * ComputerCraft liest sein ROM nur aus der eigenen Jar und aus
 * Ressourcenpaketen, nicht aus anderen Mods. Deshalb haengt milifi die Dateien
 * beim Start jedes Computers selbst ins ROM ein - als einzelne, schreibgeschuetzte
 * Dateien unter rom/programs und rom/help. Damit findet die Shell "word" wie
 * jedes eingebaute Programm, und "help word" zeigt die Hilfe. Beim Herunterfahren
 * nimmt ComputerCraft die Dateien von selbst wieder heraus.
 *
 * Liegt an der Stelle schon eine Datei (etwa aus einem Ressourcenpaket), bleibt
 * es bei der.
 */
final class RomPrograms implements ILuaAPI {

    /** Ort im Computer -> Datei in milifis Jar. */
    static final String[][] FILES = {
        { "rom/programs/word.lua", "/assets/milifi/computercraft/programs/word.lua" },
        { "rom/help/word.txt", "/assets/milifi/computercraft/help/word.txt" },
    };

    private static final Map<String, byte[]> CACHE = new HashMap<String, byte[]>();

    private final IComputerSystem computer;

    RomPrograms(IComputerSystem computer) {
        this.computer = computer;
    }

    @Override
    public String[] getNames() {
        return new String[0];   // keine globale Tabelle - es geht nur ums Einhaengen
    }

    @Nonnull
    @Override
    public String[] getMethodNames() {
        return new String[0];
    }

    @Nullable
    @Override
    public Object[] callMethod(@Nonnull ILuaContext context, int method, @Nonnull Object[] arguments) {
        return null;
    }

    @Override
    public void startup() {
        for (String[] file : FILES) {
            byte[] data = load(file[1]);
            if (data == null) {
                continue;
            }
            try {
                computer.mount(file[0], new FileMount(data), "rom");
            } catch (RuntimeException e) {
                LogManager.getLogger("milifi").warn("ComputerCraft: {} laesst sich nicht einhaengen.", file[0], e);
            }
        }
    }

    /** Die Datei aus der Jar, einmal gelesen. */
    @Nullable
    static byte[] load(String resource) {
        synchronized (CACHE) {
            if (CACHE.containsKey(resource)) {
                return CACHE.get(resource);
            }
            byte[] data = null;
            InputStream in = RomPrograms.class.getResourceAsStream(resource);
            if (in != null) {
                try {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    int n;
                    while ((n = in.read(buffer)) > 0) {
                        out.write(buffer, 0, n);
                    }
                    data = out.toByteArray();
                } catch (IOException e) {
                    LogManager.getLogger("milifi").warn("ComputerCraft: {} laesst sich nicht lesen.", resource, e);
                } finally {
                    try {
                        in.close();
                    } catch (IOException e) {
                        // gelesen ist gelesen
                    }
                }
            }
            CACHE.put(resource, data);
            return data;
        }
    }

    /** Eine einzelne Datei; eingehaengt wird sie unter ihrem eigenen Namen. */
    static final class FileMount implements IMount {

        private final byte[] data;

        FileMount(byte[] data) {
            this.data = data;
        }

        @Override
        public boolean exists(@Nonnull String path) {
            return path.isEmpty();
        }

        @Override
        public boolean isDirectory(@Nonnull String path) {
            return false;
        }

        @Override
        public void list(@Nonnull String path, @Nonnull List<String> contents) throws IOException {
            throw new FileNotFoundException("/" + path + ": Not a directory");
        }

        @Override
        public long getSize(@Nonnull String path) throws IOException {
            check(path);
            return data.length;
        }

        @Nonnull
        @Override
        public InputStream openForRead(@Nonnull String path) throws IOException {
            check(path);
            return new ByteArrayInputStream(data);
        }

        private static void check(String path) throws IOException {
            if (!path.isEmpty()) {
                throw new FileNotFoundException("/" + path + ": No such file");
            }
        }
    }
}
