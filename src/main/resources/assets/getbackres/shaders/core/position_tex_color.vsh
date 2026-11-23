#version 330
#extension GL_ARB_separate_shader_objects : require

// ============================================================================
// getbackres 模板：Minecraft 26.3 的 position_tex_color.vsh 等价实现
// 由 mod 在运行时注入，参数块替换下面那行占位符。
//
// 注意：26.3 的 position_tex_color 属于启动期必需着色器，官方源码里明确写了
// 不能用 #moj_import（"Can't moj_import in things used during startup"）。
// 所以 DynamicTransforms 与 Projection 两个 uniform 块必须在此内联声明，
// 不能改成 import，否则启动阶段会缺定义。
// ============================================================================

%%GBR_PARAMS%%

// GuiRendererMixin removes the shared buffer's quad phase without changing vertex addresses.
#define GBR_DRAW_LOCAL_QUADS 1

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    mat4 TextureMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
};

layout(std140) uniform Projection {
    mat4 ProjMat;
};

%%GBR_ANIMATION_GLOBALS%%

uniform sampler2D Sampler0;

layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec4 Color;

layout(location = 0) out vec2 texCoord0;
layout(location = 1) out vec4 vertexColor;

const vec2 GBR_CORNERS[4] = vec2[4](GBR_C0, GBR_C1, GBR_C2, GBR_C3);
const vec2 GBR_OFFSETS[4] = vec2[4](GBR_O0, GBR_O1, GBR_O2, GBR_O3);

%%GBR_EXT_DECL%%

vec2 gbr_corner() {
    return GBR_CORNERS[GBR_VID % 4];
}

bool gbr_posCheck(vec3 position, vec2 screen, vec2 offset, float size) {
    vec2 c = gbr_corner();
    return (abs((round(screen.x / 2.0) + offset.x + size * c.x) - position.x) <= GBR_MARGIN)
        && (abs((round(screen.y / 2.0) + offset.y + size * c.y) - position.y) <= GBR_MARGIN);
}

void main() {
    vec2 c = gbr_corner();
    vec3 pos = Position;
    vec2 uv = UV0;

#if GBR_ENABLE == 1
    // 取色：用 texelFetch 精确读取纹素，偏移量以纹素为单位量化。
    // 原实现用 texCoord0 - 0.00001 * corner，在放大后的贴图上不足千分之三像素，
    // 采样点会落在纹素边界上取到混合色，导致标记色误判。
    vec2 texSize = vec2(textureSize(Sampler0, 0));
    vec2 texel = floor(UV0 * texSize) - c;
    ivec2 samplePos = ivec2(clamp(texel, vec2(0.0), texSize - 1.0));
    vec4 marker = round(texelFetch(Sampler0, samplePos, 0) * 255.0);

    if (marker.a != 255.0) {
        vec2 screen = 2.0 / vec2(ProjMat[0][0], -ProjMat[1][1]);

        if (marker == vec4(0.0)) {
            if (gbr_posCheck(Position, screen, GBR_S0, GBR_SLOT_SIZE)
             || gbr_posCheck(Position, screen, GBR_S1, GBR_SLOT_SIZE)
             || gbr_posCheck(Position, screen, GBR_S2, GBR_SLOT_SIZE)
             || gbr_posCheck(Position, screen, GBR_S3, GBR_SLOT_SIZE)) {
                pos.z -= GBR_Z_SHIFT;
            }
            %%GBR_EXTRA_MOVES%%
        } else if (marker.a == 1.0) {
            %%GBR_MARKER_RULES%%
        }
    }
#endif

    texCoord0 = uv;
    vertexColor = Color;

#if GBR_DEBUG_VIS == 1
    // 诊断通道：把四个角的顶点序号画成不同亮度，用来确认 gl_VertexIndex % 4 的相位。
    vertexColor = vec4(float(GBR_VID % 4) / 3.0, 0.0, 0.0, 1.0);
#endif

    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
}
