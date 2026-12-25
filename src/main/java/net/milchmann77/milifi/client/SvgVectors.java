package net.milchmann77.milifi.client;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;

import com.google.common.collect.MapMaker;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Echte Vektoren auf Bloecken und Items (seit 25.12.2026): Texturen, die als SVG vorliegen ({@link SvgTextures}),
 * zeichnet die Grafikkarte aus der Naehe nicht aus Pixeln, sondern aus den Formen der SVG - scharf, egal wie nah.
 * <p>
 * Im Atlas liegt wie immer eine Pixeltextur (Einstellung svgResolution). Sie gilt weiter in der Ferne - so klein, dass
 * man den Unterschied nicht saehe, dort flimmern Formen sonst - und ueberall, wo milifi nicht dazwischen kommt: bei
 * FarPlane Two, in Fenstern und Karten, bei Partikeln und bei Animationen. Und immer, wenn
 * <ul>
 * <li>ein Shaderpack an ist (OptiFine; auch "(intern)") oder Kantenglaettung/anisotroper Filter von OptiFine,</li>
 * <li>die Grafikkarte kein OpenGL 3.0 kann,</li>
 * <li>die SVG etwas enthaelt, das keine Form ist: eingebettete Bilder, weiche Masken, Filter, Mischfarben.</li>
 * </ul>
 * Ablauf: Nach jedem Aufbau des Block-Atlas werden aus den SVGs darin Vektordaten ({@link SvgVectorData}) und kommen auf
 * die Grafikkarte ({@link SvgVectorShader}). core/SvgVectorTransformer ruft beginTerrain/end um das Zeichnen jeder
 * Gelaende-Ebene auf und beginItem/end um das jedes Items. Ohne eine einzige SVG im Atlas geschieht dort nichts.
 */
@SideOnly(Side.CLIENT)
public final class SvgVectors {

    private static final Logger LOG = LogManager.getLogger("milifi");
    /** So viele fertige Vektordaten bleiben fuer das naechste Laden der Ressourcen (F3+T) gemerkt. */
    private static final int REMEMBERED = 2048;
    private static final int REPORTED = 10;

    private static final SvgVectorShader SHADER = new SvgVectorShader();
    private static final Map<String, SvgVectorData> BUILT =
            new LinkedHashMap<String, SvgVectorData>(64, 0.75F, true) {
                private static final long serialVersionUID = 1L;

                @Override
                protected boolean removeEldestEntry(Map.Entry<String, SvgVectorData> eldest) {
                    return size() > REMEMBERED;
                }
            };

    /** Mindestens eine SVG liegt als Vektordaten auf der Grafikkarte. */
    private static boolean ready;
    private static boolean failed;
    private static int atlas;
    private static Map<TextureAtlasSprite, SvgVectorData> sprites = Collections.emptyMap();
    /** Welche Modelle eine dieser Texturen benutzen (nach Objekt; vergessene Modelle fallen heraus). */
    private static Map<IBakedModel, Boolean> models = new MapMaker().weakKeys().makeMap();
    private static boolean on;

    private SvgVectors() {
    }

    // ------------------------------------------------------------------
    // Laden
    // ------------------------------------------------------------------

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onStitchPre(TextureStitchEvent.Pre event) {
        SvgTextures.atlasBegins(GL11.glGetInteger(GL11.GL_MAX_TEXTURE_SIZE));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onStitchPost(TextureStitchEvent.Post event) {
        Map<ResourceLocation, SvgTextures.Sprite> svgs = SvgTextures.atlasEnds();
        TextureMap map = event.getMap();
        if (map != Minecraft.getMinecraft().getTextureMapBlocks()) {
            return;
        }
        ready = false;
        sprites = Collections.emptyMap();
        models = new MapMaker().weakKeys().makeMap();
        SHADER.delete();
        if (svgs.isEmpty() || !Milchmann77ConfigHandler.svgTextures || !Milchmann77ConfigHandler.svgVectors) {
            return;
        }
        try {
            load(map, svgs);
        } catch (VirtualMachineError e) {
            throw e;
        } catch (Exception | Error e) {
            LOG.warn("SVG-Vektoren: nicht geladen - SVGs bleiben Texturen.", e);
        }
    }

    private static void load(TextureMap map, Map<ResourceLocation, SvgTextures.Sprite> svgs) {
        if (!SvgVectorShader.supported()) {
            LOG.info("SVG-Vektoren: Die Grafikkarte kann kein OpenGL 3.0 - SVGs bleiben Texturen.");
            return;
        }
        long start = System.nanoTime();
        List<SvgVectorShader.Place> places = new ArrayList<SvgVectorShader.Place>();
        Map<TextureAtlasSprite, SvgVectorData> found = new IdentityHashMap<TextureAtlasSprite, SvgVectorData>();
        int refused = 0;
        for (Map.Entry<ResourceLocation, SvgTextures.Sprite> entry : svgs.entrySet()) {
            ResourceLocation file = entry.getKey();
            SvgTextures.Sprite svg = entry.getValue();
            TextureAtlasSprite sprite = sprite(map, file);
            // Animationen wechseln ihr Bild im Atlas, eigene Lader setzen es zusammen - da gilt nur die Textur.
            if (sprite == null || sprite.hasAnimationMetadata() || svg.width != svg.height
                    || sprite.getIconWidth() != svg.width || sprite.getIconHeight() != svg.height
                    || sprite.hasCustomLoader(Minecraft.getMinecraft().getResourceManager(), file)) {
                continue;
            }
            String key = svg.digest + svg.width;
            SvgVectorData shapes = BUILT.get(key);
            if (shapes == null) {
                try {
                    shapes = SvgVectorData.build(svg.svg, svg.width);
                } catch (VirtualMachineError e) {
                    throw e;
                } catch (Exception | Error e) {
                    if (++refused <= REPORTED) {
                        LOG.info("SVG-Vektoren: {} bleibt eine Textur ({}).", file, e.getMessage() != null
                                ? e.getMessage() : e.toString());
                    }
                    continue;
                }
                BUILT.put(key, shapes);
            }
            places.add(new SvgVectorShader.Place(shapes, sprite.getOriginX(), sprite.getOriginY(), svg.width,
                    svg.height));
            found.put(sprite, shapes);
        }
        if (places.isEmpty()) {
            return;
        }
        atlas = map.getGlTextureId();
        GlStateManager.bindTexture(atlas);
        int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        if (width > 0 && height > 0 && SHADER.upload(width, height, places) > 0) {
            sprites = found;
            ready = true;
            LOG.info("SVG-Vektoren: {} Texturen in {} ms vorbereitet{}.", places.size(),
                    (System.nanoTime() - start) / 1000000L, refused > 0 ? ", " + refused + " bleiben Texturen" : "");
        }
    }

    /** Der Sprite zu textures/ordner/name.png - er heisst ordner/name. */
    private static TextureAtlasSprite sprite(TextureMap map, ResourceLocation file) {
        String path = file.getResourcePath();
        if (!path.startsWith("textures/") || !path.endsWith(".png")) {
            return null;
        }
        return map.getTextureExtry(new ResourceLocation(file.getResourceDomain(), path.substring(9, path.length() - 4))
                .toString());
    }

    /** Die Formen dieses Sprites, wenn er als Vektoren gezeichnet wird; sonst null. */
    static SvgVectorData shapes(TextureAtlasSprite sprite) {
        return sprites.get(sprite);
    }

    // ------------------------------------------------------------------
    // Zeichnen (core/SvgVectorTransformer) - darf nie werfen
    // ------------------------------------------------------------------

    /** Vor dem Zeichnen einer Gelaende-Ebene. */
    public static void beginTerrain() {
        if (ready && !failed) {
            begin();
        }
    }

    /** Vor dem Zeichnen eines Items. */
    public static void beginItem(IBakedModel model) {
        if (ready && !failed && uses(model)) {
            begin();
        }
    }

    /** Nach dem Zeichnen: Minecraft zeichnet wieder ohne Shader. */
    public static void end() {
        if (on) {
            on = false;
            SHADER.end();
        }
    }

    private static void begin() {
        if (on || !Milchmann77ConfigHandler.svgVectors || !Milchmann77ConfigHandler.svgTextures) {
            return;
        }
        try {
            if (!OptiFine.busy()) {
                on = SHADER.begin(atlas);
            }
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            LOG.warn("SVG-Vektoren: abgeschaltet nach einem Fehler - SVGs bleiben Texturen.", e);
        }
    }

    private static boolean uses(IBakedModel model) {
        if (model == null) {
            return false;
        }
        Boolean known = models.get(model);
        if (known == null) {
            known = Boolean.valueOf(search(model));
            models.put(model, known);
        }
        return known.booleanValue();
    }

    private static boolean search(IBakedModel model) {
        try {
            if (model.isBuiltInRenderer()) {
                return false;
            }
            for (int i = 0; i <= EnumFacing.VALUES.length; i++) {
                EnumFacing side = i < EnumFacing.VALUES.length ? EnumFacing.VALUES[i] : null;
                for (BakedQuad quad : model.getQuads((IBlockState) null, side, 0L)) {
                    if (sprites.containsKey(quad.getSprite())) {
                        return true;
                    }
                }
            }
        } catch (RuntimeException e) {
            // Ein Modell, das so nicht gefragt werden will: dann eben die Textur.
        }
        return false;
    }

    /** OptiFines Shader und "Multitexture" (Kantenglaettung, anisotroper Filter) zeichnen das Gelaende auf eigene Art. */
    private static final class OptiFine {
        private static final Method SHADERS = method("isShaders");
        private static final Method MULTI = method("isMultiTexture");

        private static Method method(String name) {
            try {
                Method m = Class.forName("Config").getMethod(name);
                return m.getReturnType() == boolean.class ? m : null;
            } catch (ReflectiveOperationException | LinkageError e) {
                return null;
            }
        }

        static boolean shaders() {
            return yes(SHADERS);
        }

        static boolean busy() {
            return shaders() || yes(MULTI);
        }

        private static boolean yes(Method m) {
            try {
                return m != null && ((Boolean) m.invoke(null)).booleanValue();
            } catch (ReflectiveOperationException e) {
                return true;
            }
        }
    }

    /** Zeichnet gerade ein Shaderpack (OptiFine) die Welt? Dann hat milifis Programm dort nichts verloren. */
    static boolean shaderPack() {
        return OptiFine.shaders();
    }

    /** Fuer Tests: alle Sprites, die gerade als Vektoren gezeichnet werden. */
    static Set<TextureAtlasSprite> drawn() {
        return sprites.keySet();
    }
}
