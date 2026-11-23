package com.xbutfly.ky317k.getbackres.template;

import com.xbutfly.ky317k.getbackres.params.ParamSet;
import com.xbutfly.ky317k.getbackres.params.GuiProgram;
import com.xbutfly.ky317k.getbackres.params.AnimationSpec;
import com.xbutfly.ky317k.getbackres.params.Vec2;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * 模板渲染。模板本体放在 mod 的 assets 里，参数以宏块形式替换占位符。
 * 模板可读、可 diff，出问题时能分清是模板错还是参数错。
 */
public final class TemplateRenderer {

    private static final String TEMPLATE_PATH = "/assets/getbackres/shaders/core/position_tex_color.vsh";
    private static final String PLACEHOLDER = "%%GBR_PARAMS%%";

    /** 当前模板采用 gl_VertexID；后端与版本适配需要独立验证，不能仅替换此常量。 */
    private static final String VERTEX_ID_26_3 = "gl_VertexIndex";

    private static volatile String template;

    private TemplateRenderer() {
    }

    public static String render(ParamSet params, boolean enable, boolean debugVisual) {
        return render(GuiProgram.staticProgram(params), enable, debugVisual);
    }

    public static String render(GuiProgram program, boolean enable, boolean debugVisual) {
        String macros = program.params().macroBlock(enable, debugVisual, VERTEX_ID_26_3);
        return template().replace(PLACEHOLDER, macros)
                .replace("%%GBR_ANIMATION_GLOBALS%%", program.animation() == null ? "" : GLOBALS)
                .replace("%%GBR_EXT_DECL%%", declarations(program))
                .replace("%%GBR_EXTRA_MOVES%%", moves(program))
                .replace("%%GBR_MARKER_RULES%%", rules(program));
    }

    private static final String GLOBALS = """
        layout(std140) uniform Globals {
            ivec3 CameraBlockPos;
            float GlintAlpha;
            vec3 CameraOffset;
            float GameTime;
            vec2 ScreenSize;
            int MenuBlurRadius;
            int UseRgss;
        };
        """;

    private static String declarations(GuiProgram program) {
        AnimationSpec a=program.animation();
        if(a==null)return "";
        int steps=a.pingPong()?Math.max(1,a.frames()*2-2):a.frames();
        return "// getbackres grid animation/1\nconst vec2 GBR_EXT_OFFSETS["+program.offsets().size()+"]=vec2["+program.offsets().size()+"]("
                +String.join(",",program.offsets().stream().map(Vec2::glsl).toList())+");\n"
                +"bool gbr_atlasFits(vec2 dimensions){ return all(lessThanEqual("+a.origin().glsl()+"*dimensions+"
                +a.framePixels().glsl()+"*vec2("+Math.min(a.columns(),a.frames())+","+a.rows()+"),dimensions)); }\n"
                +"vec2 gbr_frameUV(vec2 corner,vec2 dimensions){\n"
                +"float progress=mod(GameTime*24000.0,"+ParamSet.num(a.interval()*steps)+")/"+ParamSet.num(a.interval())+";\n"
                +"int frame=int(floor(progress));\n"
                +(a.frames()==1?"frame=0;\n":a.pingPong()?"if(frame>="+a.frames()+")frame="+steps+"-frame;\n":"")
                +"frame=clamp(frame,0,"+(a.frames()-1)+");\n"
                +"ivec2 cell=ivec2(frame%"+a.columns()+",frame/"+a.columns()+");\n"
                +"return "+a.origin().glsl()+"+(vec2(cell)+corner)*"+a.framePixels().glsl()+"/dimensions;\n}\n";
    }

    private static String moves(GuiProgram program) {
        StringBuilder code=new StringBuilder();
        for(var move:program.moves())code.append("if(gbr_posCheck(Position,screen,").append(move.offset().glsl())
                .append(',').append(ParamSet.num(move.size())).append("))pos.xy+=")
                .append(ParamSet.num(move.scale())).append("*c-").append(move.subtract().glsl()).append(";\n");
        return code.toString();
    }

    private static String rules(GuiProgram program) {
        if(program.animation()==null)return """
            if (marker.r == 1.0) {
                pos.xy += (c - 0.5) * 2.0 * GBR_EXPAND;
                uv = c * GBR_UV_SCALE;
            }
            pos.xy += GBR_OFFSETS[int(clamp(marker.g, 0.0, 3.0))];
            """;
        AnimationSpec a=program.animation();
        String guard="marker.r=="+a.red()+".0 && marker.b=="+a.blue()+".0";
        StringBuilder code=new StringBuilder("bool animatedMarker=("+guard+");\nif(!animatedMarker || gbr_atlasFits(texSize)){\n");
        for(var rule:program.rules())code.append("if(marker.r==").append(rule.red()).append(".0){pos.xy+=(c-.5)*2.0*")
                .append(rule.expand().glsl()).append(";uv=c*").append(rule.uvScale().glsl()).append(";}\n");
        code.append("if(marker.g>=0.0 && marker.g<").append(program.offsets().size()).append(".0)pos.xy+=GBR_EXT_OFFSETS[int(marker.g)];\n")
                .append("if(animatedMarker)uv=gbr_frameUV(c,texSize);\n}\n");
        return code.toString();
    }

    private static String template() {
        String cached = template;
        if (cached != null) {
            return cached;
        }
        synchronized (TemplateRenderer.class) {
            if (template == null) {
                template = loadTemplate();
            }
            return template;
        }
    }

    private static String loadTemplate() {
        try (InputStream in = TemplateRenderer.class.getResourceAsStream(TEMPLATE_PATH)) {
            if (in == null) {
                throw new IllegalStateException("模板资源缺失：" + TEMPLATE_PATH);
            }
            ByteArrayOutputStream buffer = new ByteArrayOutputStream(4096);
            byte[] chunk = new byte[4096];
            int read;
            while ((read = in.read(chunk)) > 0) {
                buffer.write(chunk, 0, read);
            }
            String text = buffer.toString(StandardCharsets.UTF_8);
            if (!text.contains(PLACEHOLDER)) {
                throw new IllegalStateException("模板缺少参数占位符：" + PLACEHOLDER);
            }
            return text;
        } catch (IOException e) {
            throw new IllegalStateException("读取模板失败：" + TEMPLATE_PATH, e);
        }
    }
}
