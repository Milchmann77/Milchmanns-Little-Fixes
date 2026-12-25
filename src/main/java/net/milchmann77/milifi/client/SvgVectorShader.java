package net.milchmann77.milifi.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ContextCapabilities;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;
import org.lwjgl.opengl.NVFogDistance;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Die Grafikkarten-Seite der echten Vektoren: eine Textur mit den Daten aller SVGs ({@link SvgVectorData}) und das
 * Shader-Programm, das sie zeichnet (assets/milifi/shaders/svg.vert und svg.frag). Kennt Minecraft nicht;
 * {@link SvgVectors} sagt, wann was gezeichnet wird.
 * <p>
 * Die Datentextur faengt mit einem Verzeichnis an: Der Atlas ist in Felder geteilt, so gross, dass jede SVG aus ganzen
 * Feldern besteht; je Feld eine Zahl, vier je Texel - wo die Daten der SVG anfangen, 0 = dort liegt keine. Danach kommen
 * die SVGs hintereinander.
 * <p>
 * Das Programm ersetzt, solange es an ist, Minecrafts Zeichnen ohne Shader ganz und rechnet darum auch Licht, Lichtkarte
 * und Nebel genauso; welche davon gerade an sind, fragt {@link #begin} OpenGL.
 */
@SideOnly(Side.CLIENT)
final class SvgVectorShader {

    private static final Logger LOG = LogManager.getLogger("milifi");
    private static final String PATH = "/assets/milifi/shaders/";
    /** Hoch genug, dass weder Minecraft (0 bis 2) noch andere Mods sie benutzen. */
    private static final int UNIT = 12;
    private static final int ROW_BITS = 12;
    private static final int ROW = 1 << ROW_BITS;
    /** Hoechstens so viele Zeilen (4096 = 256 MB im Grafikspeicher waere zu viel). */
    private static final int MAX_ROWS = 1024;
    /** Moegliche Kanten der Felder im Verzeichnis: so klein wie noetig, solange es nicht zu gross wird. */
    private static final int[] FIELDS = {4, 8, 16};

    /** Eine SVG und ihr Platz im Atlas in Texeln. */
    static final class Place {
        final SvgVectorData shapes;
        final int x;
        final int y;
        final int width;
        final int height;

        Place(SvgVectorData shapes, int x, int y, int width, int height) {
            this.shapes = shapes;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }
    }

    private int texture;
    private int program;
    private boolean broken;
    private boolean fogDistance;

    private int uLighting;
    private int uColorMaterial;
    private int uLight0;
    private int uLight1;
    private int uFogRadial;
    private int uUseLightmap;
    private int uFogMode;
    /** Zuletzt gesetzte Werte, damit nur Aenderungen zur Grafikkarte gehen. */
    private final int[] last = new int[7];

    /** Kann diese Grafikkarte das? Texturen mit Kommazahlen und ganze Zahlen im Shader gibt es ab OpenGL 3.0. */
    static boolean supported() {
        ContextCapabilities caps = GLContext.getCapabilities();
        return caps.OpenGL30 && GL11.glGetInteger(GL20.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS) > UNIT
                && GL11.glGetInteger(GL11.GL_MAX_TEXTURE_SIZE) >= ROW;
    }

    /**
     * Laedt die Vektordaten auf die Grafikkarte und baut beim ersten Mal das Programm. Was nicht passt, faellt heraus.
     *
     * @return wie viele SVGs jetzt als Vektoren gezeichnet werden
     */
    int upload(int atlasWidth, int atlasHeight, List<Place> places) {
        delete();
        if (broken) {
            return 0;
        }
        int limit = MAX_ROWS * ROW;
        List<Place> fitting = new ArrayList<Place>();
        int field = 0;
        int columns = 0;
        int texels = 0;
        for (int smallest : FIELDS) {
            fitting.clear();
            field = 0;
            for (Place p : places) {
                if ((p.x | p.y | p.width | p.height) % smallest == 0 && p.width > 0 && p.height > 0) {
                    fitting.add(p);
                    field = gcd(gcd(gcd(gcd(field, p.x), p.y), p.width), p.height);
                }
            }
            if (fitting.isEmpty()) {
                return 0;
            }
            columns = (atlasWidth + field - 1) / field;
            texels = (columns * ((atlasHeight + field - 1) / field) + 3) / 4;
            if (texels <= limit / 4) {
                break;
            }
        }
        List<Place> taken = new ArrayList<Place>();
        List<Integer> starts = new ArrayList<Integer>();
        for (Place p : fitting) {
            if (texels + p.shapes.texels() <= limit) {
                taken.add(p);
                starts.add(Integer.valueOf(texels));
                texels += p.shapes.texels();
            }
        }
        if (taken.isEmpty() || !link()) {
            return 0;
        }
        int rows = (texels + ROW - 1) / ROW;
        FloatBuffer data = BufferUtils.createFloatBuffer(rows * ROW * 4);
        for (int i = 0; i < taken.size(); i++) {
            Place p = taken.get(i);
            int start = starts.get(i).intValue();
            for (int y = p.y / field; y < (p.y + p.height) / field; y++) {
                for (int x = p.x / field; x < (p.x + p.width) / field; x++) {
                    data.put(y * columns + x, start);
                }
            }
            data.position(start * 4);
            data.put(p.shapes.data);
            data.put(start * 4, p.x);
            data.put(start * 4 + 1, p.y);
            data.put(start * 4 + 2, 1.0F / p.width);
            data.put(start * 4 + 3, 1.0F / p.height);
        }
        data.clear();
        texture = GL11.glGenTextures();
        int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        // Minecraft und Mods lassen beim Hochladen manchmal eine Zeilenlaenge stehen
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA32F, ROW, rows, 0, GL11.GL_RGBA, GL11.GL_FLOAT, data);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, bound);

        int current = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        GL20.glUseProgram(program);
        GL20.glUniform4f(uniform("sheet"), atlasWidth, atlasHeight, field, columns);
        GL20.glUseProgram(current);
        LOG.info("SVG-Vektoren: {} SVGs auf der Grafikkarte ({} KB)", taken.size(), rows * ROW * 16 / 1024);
        return taken.size();
    }

    private static int gcd(int a, int b) {
        while (b != 0) {
            int rest = a % b;
            a = b;
            b = rest;
        }
        return a;
    }

    void delete() {
        if (texture != 0) {
            GL11.glDeleteTextures(texture);
            texture = 0;
        }
    }

    // ------------------------------------------------------------------
    // Zeichnen
    // ------------------------------------------------------------------

    /**
     * Schaltet das Programm ein, mit Licht und Nebel, wie OpenGL sie gerade eingestellt hat. false = laeuft schon ein
     * anderes Shader-Programm (dann zeichnet das mit der Textur weiter) oder ist atlas nicht die aktuelle Textur.
     */
    boolean begin(int atlas) {
        if (texture == 0 || program == 0 || GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) != 0) {
            return false;
        }
        int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        if (unit != GL13.GL_TEXTURE0) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
        }
        boolean right = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D) == atlas;
        boolean light = false;
        if (right) {
            GL13.glActiveTexture(GL13.GL_TEXTURE1);
            light = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + UNIT);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        }
        GL13.glActiveTexture(unit);
        if (!right) {
            return false;
        }
        GL20.glUseProgram(program);
        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        set(0, uLighting, lighting ? 1 : 0);
        if (lighting) {
            set(1, uColorMaterial, GL11.glIsEnabled(GL11.GL_COLOR_MATERIAL) ? 1 : 0);
            set(2, uLight0, GL11.glIsEnabled(GL11.GL_LIGHT0) ? 1 : 0);
            set(3, uLight1, GL11.glIsEnabled(GL11.GL_LIGHT1) ? 1 : 0);
        }
        set(4, uUseLightmap, light ? 1 : 0);
        int fog = 0;
        if (GL11.glIsEnabled(GL11.GL_FOG)) {
            int mode = GL11.glGetInteger(GL11.GL_FOG_MODE);
            fog = mode == GL11.GL_LINEAR ? 1 : mode == GL11.GL_EXP ? 2 : 3;
            set(5, uFogRadial, fogDistance && GL11.glGetInteger(NVFogDistance.GL_FOG_DISTANCE_MODE_NV)
                    == NVFogDistance.GL_EYE_RADIAL_NV ? 1 : 0);
        }
        set(6, uFogMode, fog);
        return true;
    }

    void end() {
        GL20.glUseProgram(0);
    }

    private void set(int slot, int uniform, int value) {
        if (last[slot] != value) {
            last[slot] = value;
            GL20.glUniform1i(uniform, value);
        }
    }

    // ------------------------------------------------------------------
    // Programm
    // ------------------------------------------------------------------

    private boolean link() {
        if (program != 0) {
            return true;
        }
        int vertex = 0;
        int fragment = 0;
        int linked = 0;
        try {
            vertex = compile(GL20.GL_VERTEX_SHADER, "svg.vert");
            fragment = compile(GL20.GL_FRAGMENT_SHADER, "svg.frag");
            linked = GL20.glCreateProgram();
            GL20.glAttachShader(linked, vertex);
            GL20.glAttachShader(linked, fragment);
            GL20.glLinkProgram(linked);
            if (GL20.glGetProgrami(linked, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                throw new IOException("Verbinden: " + GL20.glGetProgramInfoLog(linked, 4096));
            }
            program = linked;
            linked = 0;
            fogDistance = GLContext.getCapabilities().GL_NV_fog_distance;
            int current = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
            GL20.glUseProgram(program);
            GL20.glUniform1i(uniform("atlas"), 0);
            GL20.glUniform1i(uniform("lightmap"), 1);
            GL20.glUniform1i(uniform("shapes"), UNIT);
            GL20.glUniform1i(uniform("rowBits"), ROW_BITS);
            uLighting = uniform("lighting");
            uColorMaterial = uniform("colorMaterial");
            uLight0 = uniform("light0");
            uLight1 = uniform("light1");
            uFogRadial = uniform("fogRadial");
            uUseLightmap = uniform("useLightmap");
            uFogMode = uniform("fogMode");
            GL20.glUseProgram(current);
            return true;
        } catch (IOException e) {
            broken = true;
            LOG.warn("SVG-Vektoren: Der Shader laesst sich nicht bauen - SVGs bleiben Texturen. {}", e.getMessage());
            return false;
        } finally {
            if (vertex != 0) {
                GL20.glDeleteShader(vertex);
            }
            if (fragment != 0) {
                GL20.glDeleteShader(fragment);
            }
            if (linked != 0) {
                GL20.glDeleteProgram(linked);
            }
        }
    }

    private int uniform(String name) {
        return GL20.glGetUniformLocation(program, name);
    }

    private static int compile(int type, String file) throws IOException {
        String source;
        try (InputStream in = SvgVectorShader.class.getResourceAsStream(PATH + file)) {
            if (in == null) {
                throw new IOException(PATH + file + " fehlt in milifi");
            }
            source = new String(SvgTextures.readAll(in), StandardCharsets.UTF_8);
        }
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetShaderInfoLog(shader, 4096);
            GL20.glDeleteShader(shader);
            throw new IOException(file + ": " + log);
        }
        return shader;
    }
}
