#version 130
// Echte Vektoren aus SVG-Texturen (client/SvgVectorShader): rechnet Lage, Licht und Nebel genauso aus wie Minecrafts
// Pipeline ohne Shader, damit Bloecke und Items daneben gleich aussehen.

uniform int lighting;       // 1 = Items: zwei Lichter wie in RenderHelper
uniform int colorMaterial;  // 1 = die Farbe des Items gilt als Material
uniform int light0;
uniform int light1;
uniform int fogRadial;      // 1 = Nebel nach Entfernung (GL_NV_fog_distance), sonst nach Tiefe
uniform sampler2D shapes;   // wie in svg.frag
uniform vec4 sheet;
uniform int rowBits;

out vec4 tint;
out vec2 uv;
out vec2 uvLight;
out float fogAt;
// Ort in der SVG (0 bis 1). Schon hier ausgerechnet, weil die Stelle im Atlas (bis 16384 Texel) fuer Nahaufnahmen zu
// grob gerundet ist. Gilt nur, wenn alle Ecken dieselbe SVG gefunden haben - das prueft svg.frag. (Kein flat out: Das
// aendert, wie ein Viereck in Dreiecke zerfaellt, und damit Licht und Nebel.)
out vec2 inside;

vec4 texel(int i) {
    return texelFetch(shapes, ivec2(i & ((1 << rowBits) - 1), i >> rowBits), 0);
}

vec3 lit(int on, vec4 position, vec3 ambient, vec3 diffuse, vec3 normal) {
    return on == 0 ? vec3(0.0) : ambient + diffuse * max(dot(normal, normalize(position.xyz)), 0.0);
}

void main() {
    gl_Position = ftransform();
    vec4 eye = gl_ModelViewMatrix * gl_Vertex;
    fogAt = fogRadial == 1 ? length(eye.xyz) : abs(eye.z);
    uv = (gl_TextureMatrix[0] * gl_MultiTexCoord0).st;
    uvLight = (gl_TextureMatrix[1] * gl_MultiTexCoord1).st;
    if (sheet.w == 0.0) {
        inside = uv;    // ein Bild im Rahmen: die SVG fuellt ihre Textur ganz
    } else {
        vec2 at = uv * sheet.xy;
        ivec2 field = ivec2(at / sheet.z);
        int slot = field.y * int(sheet.w) + field.x;
        float svg = at.x >= 0.0 && at.y >= 0.0 && at.x < sheet.x && at.y < sheet.y ? texel(slot >> 2)[slot & 3] : 0.0;
        inside = vec2(0.0);
        if (svg > 0.0) {
            vec4 place = texel(int(svg));
            inside = (at - place.xy) * place.zw;
        }
    }
    vec4 color = gl_Color;
    if (lighting == 1) {
        vec3 normal = normalize(gl_NormalMatrix * gl_Normal);
        vec4 ambient = colorMaterial == 1 ? gl_Color : gl_FrontMaterial.ambient;
        vec4 diffuse = colorMaterial == 1 ? gl_Color : gl_FrontMaterial.diffuse;
        color.rgb = gl_FrontMaterial.emission.rgb + gl_LightModel.ambient.rgb * ambient.rgb
                + lit(light0, gl_LightSource[0].position, gl_LightSource[0].ambient.rgb * ambient.rgb,
                        gl_LightSource[0].diffuse.rgb * diffuse.rgb, normal)
                + lit(light1, gl_LightSource[1].position, gl_LightSource[1].ambient.rgb * ambient.rgb,
                        gl_LightSource[1].diffuse.rgb * diffuse.rgb, normal);
        color.a = diffuse.a;
    }
    tint = clamp(color, 0.0, 1.0);
}
