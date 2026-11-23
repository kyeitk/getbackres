package com.xbutfly.ky317k.getbackres.params;

/** Adapt only the known legacy pass-through color fragment; unknown fragment logic is retained. */
public final class FragmentCompat {
    private static final String LEGACY = """
        uniform sampler2D Sampler0;
        in vec2 texCoord0;
        in vec4 vertexColor;
        out vec4 fragColor;
        void main(){
            vec4 color=texture(Sampler0,texCoord0)*vertexColor;
            if(color.a==0){discard;}
            fragColor=color*ColorModulator;
        }
        """;
    public static final String MODERN = """
        #version 330
        #extension GL_ARB_separate_shader_objects : require
        layout(std140) uniform DynamicTransforms {
            mat4 ModelViewMat;
            mat4 TextureMat;
            vec4 ColorModulator;
            vec3 ModelOffset;
        };
        uniform sampler2D Sampler0;
        layout(location = 0) in vec2 texCoord0;
        layout(location = 1) in vec4 vertexColor;
        layout(location = 0) out vec4 fragColor;
        void main(){
            vec4 color=texture(Sampler0,texCoord0)*vertexColor;
            if(color.a==0.0){discard;}
            fragColor=color*ColorModulator;
        }
        """;
    private FragmentCompat() {}
    public static String adapt(String raw) {
        if(raw==null||raw.length()>262144)throw new IllegalArgumentException("Fragment source too large");
        String source=raw.replace("\uFEFF","").replace("\r\n","\n").replace('\r','\n');
        source=ParamExtractor.stripComments(source);
        if(!source.matches("(?s)\\s*#version\\s+150\\b.*"))return null;
        source=source.replaceFirst("(?m)^\\s*#version\\s+150\\s*$","");
        var imports=java.util.regex.Pattern.compile("(?m)^\\s*#moj_import\\s+<(?:minecraft:)?dynamictransforms\\.glsl>\\s*$").matcher(source);
        if(imports.results().count()!=1)return null;
        source=imports.replaceAll("");
        return canonical(source).equals(canonical(LEGACY))?MODERN:null;
    }
    private static String canonical(String source) {
        return source.replaceAll("\\b0\\.0+\\b","0").replaceAll("\\s+","");
    }
}
