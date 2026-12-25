import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Liest alle IV-Pack-JSONs mit Gson (lenient, wie IV) und schreibt sie als JSON-Zeilen. */
public class PackDump {
    public static void main(String[] args) throws Exception {
        File mods = new File(args[0]);
        PrintStream out = new PrintStream(new FileOutputStream(args[1]), false, "UTF-8");
        Gson gson = new GsonBuilder().disableHtmlEscaping().create();
        int ok = 0, bad = 0;
        File[] files = mods.listFiles();
        Arrays.sort(files);
        for (File f : files) {
            String n = f.getName();
            if (!n.endsWith(".jar") && !n.endsWith(".zip")) continue;
            ZipFile z;
            try { z = new ZipFile(f); } catch (Exception e) { continue; }
            boolean pack = false;
            for (Enumeration<? extends ZipEntry> en = z.entries(); en.hasMoreElements();) {
                if (en.nextElement().getName().endsWith("packdefinition.json")) { pack = true; break; }
            }
            if (!pack) { z.close(); continue; }
            for (Enumeration<? extends ZipEntry> en = z.entries(); en.hasMoreElements();) {
                ZipEntry e = en.nextElement();
                String name = e.getName();
                if (!name.startsWith("assets/") || !name.contains("/jsondefs/") || !name.endsWith(".json")) continue;
                JsonObject line = new JsonObject();
                line.addProperty("jar", n);
                line.addProperty("entry", name);
                try (Reader r = new InputStreamReader(z.getInputStream(e), StandardCharsets.UTF_8)) {
                    JsonReader jr = new JsonReader(r);
                    jr.setLenient(true);
                    JsonElement el = new JsonParser().parse(jr);
                    line.add("d", el);
                    ok++;
                } catch (Exception ex) {
                    line.addProperty("error", String.valueOf(ex.getMessage()));
                    bad++;
                }
                out.println(gson.toJson(line));
            }
            z.close();
        }
        out.close();
        System.out.println("ok=" + ok + " fehler=" + bad);
    }
}
