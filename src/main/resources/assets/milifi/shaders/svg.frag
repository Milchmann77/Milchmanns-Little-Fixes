#version 130
// Echte Vektoren aus SVG-Texturen. Gehoert ein Bildpunkt zu einer SVG, rechnet der Shader aus, welche Formen ihn zu
// welchem Anteil bedecken; sonst nimmt er die Textur aus dem Atlas wie Minecraft. Wo eine SVG so klein erscheint, dass
// ein Bildpunkt ueber den Rand ihrer Zellen hinausragt, geht sie fliessend in die Textur ueber (die hat Mipmaps).
// Aufbau der Daten: client/SvgVectorData, Verzeichnis und Lage im Atlas: client/SvgVectorShader.

uniform sampler2D atlas;
uniform sampler2D lightmap;
uniform sampler2D shapes;   // RGBA32F: erst das Verzeichnis, dann die SVGs hintereinander
uniform vec4 sheet;         // Atlas-Breite und -Hoehe in Texeln, Kante eines Felds im Verzeichnis, Felder je Zeile;
                            // bei einem Bild im Rahmen 1, 1, 2, 0: dann ist es immer das erste Feld
uniform int rowBits;        // log2 der Texel je Zeile von shapes
uniform int useLightmap;
uniform int fogMode;        // 0 aus, 1 linear, 2 exp, 3 exp2

in vec4 tint;
in vec2 uv;
in vec2 uvLight;
in float fogAt;
in vec2 inside;

vec4 texel(int i) {
    return texelFetch(shapes, ivec2(i & ((1 << rowBits) - 1), i >> rowBits), 0);
}

// Flaeche unter der Rampe, die von 0 (links vom Bildpunkt) bis 1 (rechts davon) steigt
float ramp(float x) {
    float c = clamp(x, 0.0, 1.0);
    return 0.5 * c * c + max(x - 1.0, 0.0);
}

// Beitrag der Kante a-b zur Flaeche im Bildpunkt (ein Quadrat der Kante 1 um den Nullpunkt)
float edge(vec2 a, vec2 b) {
    float y0 = clamp(a.y, -0.5, 0.5);
    float y1 = clamp(b.y, -0.5, 0.5);
    float high = y1 - y0;
    if (high == 0.0) {
        return 0.0;
    }
    float slope = (b.x - a.x) / (b.y - a.y);
    float x0 = a.x + (y0 - a.y) * slope + 0.5;
    float x1 = a.x + (y1 - a.y) * slope + 0.5;
    float wide = x1 - x0;
    return high * (abs(wide) < 1.0e-3 ? clamp(0.5 * (x0 + x1), 0.0, 1.0) : (ramp(x1) - ramp(x0)) / wide);
}

// Wo der Bogen a + 2 t p + t t q (nur die Hoehe) auf seinem steigenden (up = 1) oder fallenden Teil die Hoehe y erreicht
float when(float a, float p, float q, float up, float y) {
    float root = up * sqrt(max(p * p - q * (a - y), 0.0));
    // beide Formen sind dieselbe Loesung; genommen wird die, in der sich nichts wegkuerzt
    return p * up >= 0.0 ? (y - a) / (p + root) : (root - p) / q;
}

// Teil des Bogens von t0 bis t1, der nur steigt oder nur faellt: innerhalb des Bildpunkts so gut wie gerade
float half_arc(vec2 a, vec2 p, vec2 q, float t0, float t1) {
    float y0 = a.y + t0 * (2.0 * p.y + t0 * q.y);
    float y1 = a.y + t1 * (2.0 * p.y + t1 * q.y);
    if (t0 >= t1 || max(y0, y1) <= -0.5 || min(y0, y1) >= 0.5) {
        return 0.0;
    }
    float up = y1 >= y0 ? 1.0 : -1.0;
    if (abs(y0) > 0.5) {
        t0 = clamp(when(a.y, p.y, q.y, up, sign(y0) * 0.5), t0, t1);
    }
    if (abs(y1) > 0.5) {
        t1 = clamp(when(a.y, p.y, q.y, up, sign(y1) * 0.5), t0, t1);
    }
    vec2 from = a + t0 * (2.0 * p + t0 * q);
    vec2 to = a + t1 * (2.0 * p + t1 * q);
    float way = to.x - from.x;
    if (abs(way) > 1.0 && (p.x + t0 * q.x) * (p.x + t1 * q.x) > 0.0) {
        // Ein flacher Bogen laeuft weit neben dem Bildpunkt weiter: links davon zaehlt er nicht, rechts davon seine
        // volle Hoehe, und nur ueber dem Bildpunkt selbst kommt es auf seinen Verlauf an.
        if (max(from.x, to.x) <= -0.5) {
            return 0.0;
        }
        if (min(from.x, to.x) >= 0.5) {
            return to.y - from.y;
        }
        float along = sign(way);
        vec2 enter = from;
        vec2 leave = to;
        if (abs(from.x) > 0.5) {
            float t = clamp(when(a.x, p.x, q.x, along, sign(from.x) * 0.5), t0, t1);
            enter = a + t * (2.0 * p + t * q);
        }
        if (abs(to.x) > 0.5) {
            float t = clamp(when(a.x, p.x, q.x, along, sign(to.x) * 0.5), t0, t1);
            leave = a + t * (2.0 * p + t * q);
        }
        return edge(enter, leave) + (from.x > 0.5 ? enter.y - from.y : 0.0) + (to.x > 0.5 ? to.y - leave.y : 0.0);
    }
    // ein Punkt dazwischen, damit auch kleine runde Formen ihre Flaeche behalten
    float t = 0.5 * (t0 + t1);
    vec2 middle = a + t * (2.0 * p + t * q);
    return edge(from, middle) + edge(middle, to);
}

// Beitrag des quadratischen Bogens a-b-c
float arc(vec2 a, vec2 b, vec2 c) {
    if (min(a.y, min(b.y, c.y)) >= 0.5 || max(a.y, max(b.y, c.y)) <= -0.5 || max(a.x, max(b.x, c.x)) <= -0.5) {
        return 0.0;
    }
    vec2 p = b - a;
    vec2 q = a - 2.0 * b + c;
    float turn = q.y == 0.0 ? 0.0 : clamp(-p.y / q.y, 0.0, 1.0);
    return half_arc(a, p, q, 0.0, turn) + half_arc(a, p, q, turn, 1.0);
}

vec4 gradient(int at, vec2 p) {
    vec4 a = texel(at);
    vec4 b = texel(at + 1);
    vec2 q = vec2(dot(a.xyz, vec3(p, 1.0)), dot(b.xyz, vec3(p, 1.0)));
    int kind = int(a.w);
    float t = q.x;
    if ((kind & 1) == 1) {
        vec2 focus = texel(at + 2).xy;
        vec2 d = q - focus;
        float c = 1.0 - dot(focus, focus);
        float h = dot(focus, d);
        t = (h + sqrt(max(h * h + c * dot(d, d), 0.0))) / c;
    }
    if ((kind & 2) == 2) {
        t = fract(t);
    } else if ((kind & 4) == 4) {
        t = 1.0 - abs(1.0 - mod(t, 2.0));
    }
    float place = clamp(t, 0.0, 1.0) * 255.0;
    float below = floor(place);
    return mix(texel(at + 3 + int(below)), texel(at + 3 + int(min(below + 1.0, 255.0))), place - below);
}

// Farbe der SVG im Bildpunkt um p (0 bis 1 von oben links); dx und dy: so weit reicht er
vec4 vectors(int svg, int grid, vec2 p, vec2 dx, vec2 dy) {
    ivec2 cell = ivec2(clamp(floor(p * float(grid)), vec2(0.0), vec2(float(grid) - 1.0)));
    vec4 entry = texel(svg + 2 + cell.y * grid + cell.x);
    if (entry.z > 0.5) {
        if (entry.z > 1.5) {
            return vec4(0.0);
        }
        return vec4(floor(entry.x / 65536.0), mod(floor(entry.x / 256.0), 256.0), mod(entry.x, 256.0),
                entry.y * 255.0) / 255.0;
    }
    float det = dx.x * dy.y - dx.y * dy.x;
    mat2 toPixels = mat2(dy.y, -dx.y, -dy.x, dx.x) / det;
    int at = svg + int(entry.x);
    vec4 sum = vec4(0.0);
    for (int i = int(entry.y); i > 0; i--) {
        vec4 form = texel(at++);
        int lines = int(form.z);
        int arcs = int(form.w) >> 1;
        float cover = 1.0;
        if (lines + arcs > 0) {
            float area = 0.0;
            for (; lines > 0; lines--) {
                vec4 e = texel(at++);
                area += edge(toPixels * (e.xy - p), toPixels * (e.zw - p));
            }
            for (; arcs > 0; arcs--) {
                vec4 e = texel(at++);
                area += arc(toPixels * (e.xy - p), toPixels * (e.zw - p), toPixels * (texel(at++).xy - p));
            }
            cover = min(abs(area), 1.0);
            if (cover < 0.001) {
                continue;
            }
        }
        vec4 color;
        if ((int(form.w) & 1) == 1) {
            color = gradient(svg + int(form.x), p);
        } else {
            color = vec4(vec3(floor(form.x / 65536.0), mod(floor(form.x / 256.0), 256.0), mod(form.x, 256.0)) / 255.0,
                    1.0);
        }
        float alpha = color.a * form.y * cover;
        sum = sum * (1.0 - alpha) + vec4(color.rgb * alpha, alpha);
    }
    return sum.a > 0.0 ? vec4(sum.rgb / sum.a, sum.a) : vec4(0.0);
}

void main() {
    vec4 color = texture2D(atlas, uv);
    vec2 at = uv * sheet.xy;
    vec2 dx = dFdx(inside);
    vec2 dy = dFdy(inside);
    vec2 atDx = dFdx(at);
    vec2 atDy = dFdy(at);
    ivec2 field = ivec2(at / sheet.z);
    int slot = field.y * int(sheet.w) + field.x;
    int svg = int(texel(slot >> 2)[slot & 3]);
    if (svg > 0) {
        vec4 place = texel(svg);        // Ecke oben links in Texeln, 1 / Breite, 1 / Hoehe
        vec4 cells = texel(svg + 1);    // Zellen je Kante, Rand
        vec2 p = (at - place.xy) * place.zw;
        if (all(lessThan(abs(inside - p), vec2(0.004)))) {
            p = inside;
        } else {
            // eine Ecke lag genau auf der Grenze zum Nachbarn: dann eben aus der Stelle im Atlas
            dx = atDx * place.zw;
            dy = atDy * place.zw;
        }
        float wide = max(length(dx), length(dy));
        if (abs(dx.x * dy.y - dx.y * dy.x) <= 1.0e-6 * wide * wide) {
            // Raender von Items: quer zur Kante aendert sich der Ort in der SVG nicht - dann gilt ein Bildpunkt ringsum
            wide = max(wide, 1.0e-6);
            dx = vec2(wide, 0.0);
            dy = vec2(0.0, wide);
        }
        vec2 reach = 0.5 * (abs(dx) + abs(dy));
        float far = clamp(max(reach.x, reach.y) / cells.y * 3.0 - 2.0, 0.0, 1.0);
        if (far < 1.0) {
            // am Rand der Textur nach innen gerueckt: dahinter ist nichts, auch kein durchsichtiger Saum
            color = mix(vectors(svg, int(cells.x), clamp(p, reach, 1.0 - reach), dx, dy), color, far);
        }
    }
    color *= tint;
    if (useLightmap == 1) {
        color *= texture2D(lightmap, uvLight);
    }
    if (fogMode > 0) {
        float f = fogMode == 1 ? (gl_Fog.end - fogAt) * gl_Fog.scale
                : fogMode == 2 ? exp(-gl_Fog.density * fogAt)
                : exp(-gl_Fog.density * gl_Fog.density * fogAt * fogAt);
        color.rgb = mix(gl_Fog.color.rgb, color.rgb, clamp(f, 0.0, 1.0));
    }
    gl_FragColor = color;
}
