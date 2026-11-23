package com.xbutfly.ky317k.getbackres.params;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Recognize a bounded maino grid-animation dialect; never copy pack code into GPU source. */
public final class ProgramExtractor {
    private static final String N = "[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?[fF]?";
    private static final String PAIR = "vec2\\s*\\(\\s*("+N+")\\s*,\\s*("+N+")\\s*\\)";
    private static final Pattern ANIMATION = Pattern.compile("\\bif\\s*\\(\\s*color\\.b\\s*==\\s*([0-9]+)\\s*&&\\s*color\\.r\\s*==\\s*([0-9]+)\\s*\\)\\s*\\{");
    private static final Pattern RULE = Pattern.compile("\\bif\\s*\\(\\s*color\\.r\\s*==\\s*([0-9]+)\\s*\\)\\s*\\{");
    private static final Pattern OFFSETS = Pattern.compile("\\bvec2\\s*\\[\\s*\\]\\s+offsets\\s*=\\s*vec2\\s*\\[\\s*\\]\\s*\\(([^;]+)\\)\\s*;");
    private static final Pattern MOVE = Pattern.compile("\\bif\\s*\\(\\s*posCheck\\s*\\(\\s*Position\\s*,\\s*screen\\s*,\\s*"+PAIR+"\\s*,\\s*("+N+")\\s*\\)\\s*\\)\\s*pos\\.xy\\s*\\+=\\s*("+N+")\\s*\\*\\s*corner\\s*-\\s*"+PAIR+"\\s*;");
    private static final Pattern DEPTH = Pattern.compile("\\bif\\s*\\(\\s*\\(*\\s*posCheck\\b(?:(?!;).)*?\\)\\s*pos\\.z\\s*-=\\s*"+N+"\\s*;",Pattern.DOTALL);
    private record Block(int start,int end,String body) {}
    private static final String SPINE = """
        vec3 pos=Position; int vertID=gl_VertexID%4;
        vec2 corner=corners[vertID];
        vec4 color=round(texture(Sampler0,texCoord0-(0.00001*corner))*255);
        vec2 screen=2/vec2(ProjMat[0][0],-ProjMat[1][1]);
        if(color.a==255) return Data(Position,texCoord0,vec4(0));
        if(color==vec4(0)){ GBR_DEPTH; return Data(pos,texCoord0,vec4(0)); }
        if(color.a==1){ pos.xy+=offsets[int(color.g)]; }
        return Data(pos,texCoord0,vec4(0));
        """;
    private ProgramExtractor() {}

    public record Result(GuiProgram program,List<String> warnings) {
        public Result { warnings=List.copyOf(warnings); }
    }
    public static Result extract(String raw) {
        var view=GlslSource.view(raw);
        String entry=view.operations();
        if (!Pattern.compile("\\b(?:frames|ckframe|GameTime|zfdf|randomon)\\b").matcher(entry).find()) {
            var result=ParamExtractor.extract(raw);
            return new Result(GuiProgram.staticProgram(result.params()),result.warnings());
        }
        Block animationBlock=uniqueBlock(ANIMATION,entry);
        Matcher guard=ANIMATION.matcher(entry);guard.find();
        AnimationSpec animation=animation(animationBlock.body(),Integer.parseInt(guard.group(2)),Integer.parseInt(guard.group(1)));
        String stripped=remove(entry,animationBlock);
        List<GuiProgram.Rule> rules=new ArrayList<>();
        while (RULE.matcher(stripped).find()) {
            Block rule=firstBlock(RULE,stripped);
            Matcher id=RULE.matcher(stripped);id.find();
            rules.add(rule(Integer.parseInt(id.group(1)),rule.body()));
            if(rules.size()>16)throw new IllegalArgumentException("Too many GUI rules");
            stripped=remove(stripped,rule);
        }
        Matcher offsetsMatch=unique(OFFSETS,stripped,"offsets");
        List<Vec2> offsets=pairs(offsetsMatch.group(1));
        if(offsets.size()<4 || offsets.size()>16)throw new IllegalArgumentException("Expected 4..16 offsets");
        stripped=offsetsMatch.replaceFirst("");
        List<GuiProgram.Move> moves=new ArrayList<>();
        Matcher move=MOVE.matcher(stripped);
        while(move.find()) {
            moves.add(new GuiProgram.Move(new Vec2(number(move.group(1)),number(move.group(2))),number(move.group(3)),
                    number(move.group(4)),new Vec2(number(move.group(5)),number(move.group(6)))));
        }
        String withoutMoves=move.replaceAll("");
        Matcher depth=unique(DEPTH,withoutMoves,"depth test");
        String depthStatement=depth.group();
        validateDepth(depthStatement);
        String spine=depth.replaceFirst("GBR_DEPTH;");
        if(!tokens(spine).equals(tokens(SPINE)))throw new IllegalArgumentException("Unsupported animated maino control flow");
        GuiProgram.Rule base=rules.stream().filter(r->r.red()==1).findFirst().orElseThrow(()->new IllegalArgumentException("Missing base rule"));
        if(base.uvScale().x()!=base.uvScale().y())throw new IllegalArgumentException("Base UV must be uniform");
        String globals=view.variables().substring(0,view.variables().length()-entry.length());
        String fourOffsets="vec2[] offsets=vec2[]("+String.join(",",offsets.subList(0,4).stream().map(Vec2::glsl).toList())+");";
        String synthetic=globals+"\nvoid maino(){"+depthStatement+fourOffsets
                +"pos.xy += ((corner-.5)*2*"+base.expand().glsl()+");texCoord0=corner*"+ParamSet.num(base.uvScale().x())+";}";
        var extracted=ParamExtractor.extract(synthetic);
        if(!extracted.warnings().isEmpty())throw new IllegalArgumentException("Invalid animated base parameters: "+extracted.warnings());
        return new Result(new GuiProgram(extracted.params(),rules,offsets,moves,animation),List.of());
    }

    private static GuiProgram.Rule rule(int red,String body) {
        Pattern shape=Pattern.compile("\\s*pos\\.xy\\s*\\+=\\s*(.+?);\\s*(.*?)\\s*",Pattern.DOTALL);
        Matcher m=shape.matcher(body);
        if(!m.matches())throw new IllegalArgumentException("Unsupported marker rule body");
        String expression=unwrap(m.group(1));
        Matcher expansion=Pattern.compile("\\(\\s*corner\\s*-\\s*0?\\.5\\s*\\)\\s*\\*\\s*2(?:\\.0*)?\\s*\\*\\s*"+PAIR).matcher(expression);
        if(!expansion.matches())throw new IllegalArgumentException("Unsupported rule expansion");
        Vec2 expand=new Vec2(number(expansion.group(1)),number(expansion.group(2)));
        String uv=m.group(2).trim(); Vec2 scale;
        if(tokens(uv).equals(tokens("texCoord0=corner;")))scale=new Vec2(1,1);
        else {
            Matcher uniform=Pattern.compile("texCoord0\\s*=\\s*corner\\s*\\*\\s*([^;]+);\\s*").matcher(uv);
            if(uniform.matches()){double v=ratio(uniform.group(1));scale=new Vec2(v,v);}
            else {
                Matcher split=Pattern.compile("texCoord0\\.x\\s*=\\s*corner\\.x\\s*\\*\\s*([^;]+);\\s*texCoord0\\.y\\s*=\\s*corner\\.y\\s*\\*\\s*([^;]+);\\s*").matcher(uv);
                if(!split.matches())throw new IllegalArgumentException("Unsupported rule UV expression");
                scale=new Vec2(ratio(split.group(1)),ratio(split.group(2)));
            }
        }
        return new GuiProgram.Rule(red,expand,scale);
    }
    private static AnimationSpec animation(String body,int red,int blue) {
        int frames=integer(declaration(body,"int","frames"));
        int columns=integer(declaration(body,"int","turn"));
        double interval=number(declaration(body,"float","speed"));
        boolean ping=bool(declaration(body,"bool","zfdf"));
        if(bool(declaration(body,"bool","randomon")))throw new IllegalArgumentException("Random frame selection is not supported");
        Vec2 origin=pair(declaration(body,"vec2","anivertex"));
        Vec2 size=pair(declaration(body,"vec2","onesize"));
        String rest=body.replaceAll("\\b(?:int\\s+(?:frames|turn)|float\\s+speed|bool\\s+(?:zfdf|randomon)|vec2\\s+(?:anivertex|onesize))\\s*=[^;]+;","");
        if(!tokens(rest).equals(tokens(animationShape())))throw new IllegalArgumentException("Unsupported frame selection formula");
        return new AnimationSpec(frames,columns,interval,ping,size,origin,red,blue);
    }
    private static String animationShape() {
        try(var in=ProgramExtractor.class.getResourceAsStream("/assets/getbackres/protocol/grid-animation-body.glsl")) {
            if(in==null)throw new IllegalStateException("Animation grammar missing");
            return new String(in.readAllBytes(),StandardCharsets.UTF_8);
        }catch(IOException e){throw new IllegalStateException(e);}
    }
    private static void validateDepth(String statement) {
        Matcher shape=Pattern.compile("\\s*if\\s*\\((.*)\\)\\s*pos\\.z\\s*-=\\s*"+N+"\\s*;\\s*",Pattern.DOTALL).matcher(statement);
        if(!shape.matches())throw new IllegalArgumentException("Unsupported depth test");
        String condition=unwrap(shape.group(1));List<String> calls=new ArrayList<>();int level=0,start=0;
        for(int i=0;i<condition.length();i++) {
            char c=condition.charAt(i);if(c=='(')level++;if(c==')'&&--level<0)throw new IllegalArgumentException("Unbalanced depth test");
            if(c=='|'&&i+1<condition.length()&&condition.charAt(i+1)=='|'&&level==0) {
                calls.add(condition.substring(start,i));start=i+2;i++;
            }
        }
        if(level!=0)throw new IllegalArgumentException("Unbalanced depth test");
        calls.add(condition.substring(start));
        Pattern call=Pattern.compile("posCheck\\s*\\(\\s*Position\\s*,\\s*screen\\s*,\\s*"+PAIR+"\\s*,\\s*"+N+"\\s*\\)");
        if(calls.size()!=4||calls.stream().anyMatch(c->!call.matcher(unwrap(c)).matches()))throw new IllegalArgumentException("Expected four OR-connected slot tests");
    }
    private static String declaration(String source,String type,String name) {
        return unique(Pattern.compile("\\b"+type+"\\s+"+name+"\\s*=\\s*([^;]+);"),source,name).group(1).trim();
    }
    private static boolean bool(String value) {
        if(!value.equals("true")&&!value.equals("false"))throw new IllegalArgumentException("Expected literal bool");
        return value.equals("true");
    }
    private static int integer(String value) {
        double number=number(value);
        if(number!=Math.rint(number)||number<Integer.MIN_VALUE||number>Integer.MAX_VALUE)throw new IllegalArgumentException("Expected integer");
        return (int)number;
    }
    private static double number(String value) {
        if(!value.matches(N))throw new IllegalArgumentException("Expected complete numeric literal");
        double result=Double.parseDouble(value.replaceFirst("[fF]$",""));
        if(!Double.isFinite(result))throw new IllegalArgumentException("Non-finite number");
        return result;
    }
    private static double ratio(String value) {
        String v=unwrap(value);String[] parts=v.split("/",-1);
        if(parts.length<1||parts.length>2)throw new IllegalArgumentException("Unsupported UV ratio");
        double result=number(parts[0].trim());
        if(parts.length==2){double divisor=number(parts[1].trim());if(divisor==0)throw new IllegalArgumentException("Zero UV divisor");result/=divisor;}
        return result;
    }
    private static Vec2 pair(String value) {
        Matcher m=Pattern.compile(PAIR).matcher(value.trim());
        if(!m.matches())throw new IllegalArgumentException("Expected literal vec2");
        return new Vec2(number(m.group(1)),number(m.group(2)));
    }
    private static List<Vec2> pairs(String source) {
        List<Vec2> result=new ArrayList<>();Matcher m=Pattern.compile(PAIR).matcher(source);
        int at=0;
        while(m.find()) {
            if(!source.substring(at,m.start()).trim().equals(result.isEmpty()?"":","))throw new IllegalArgumentException("Invalid offset list");
            result.add(new Vec2(number(m.group(1)),number(m.group(2))));at=m.end();
            if(result.size()>16)throw new IllegalArgumentException("Too many offsets");
        }
        if(!source.substring(at).isBlank())throw new IllegalArgumentException("Invalid offset suffix");
        return result;
    }
    private static Matcher unique(Pattern pattern,String source,String name) {
        Matcher m=pattern.matcher(source);
        if(!m.find())throw new IllegalArgumentException("Missing "+name);
        int start=m.start();
        if(m.find())throw new IllegalArgumentException("Ambiguous "+name);
        m.reset();m.find(start);return m;
    }
    private static Block uniqueBlock(Pattern p,String source) {
        Block b=firstBlock(p,source);
        if(p.matcher(source).find(b.end()))throw new IllegalArgumentException("Multiple animation blocks");
        return b;
    }
    private static Block firstBlock(Pattern p,String source) {
        Matcher m=p.matcher(source);if(!m.find())throw new IllegalArgumentException("Missing animation block");
        int end=m.end(),depth=1;
        while(end<source.length()&&depth>0){char c=source.charAt(end++);if(c=='{')depth++;if(c=='}')depth--;}
        if(depth!=0)throw new IllegalArgumentException("Unclosed block");
        return new Block(m.start(),end,source.substring(m.end(),end-1));
    }
    private static String remove(String source,Block b){return source.substring(0,b.start())+source.substring(b.end());}
    private static String unwrap(String expression) {
        String value=expression.trim();
        while(value.startsWith("(")) {
            int depth=0,end=-1;
            for(int i=0;i<value.length();i++){char c=value.charAt(i);if(c=='(')depth++;if(c==')'&&--depth==0){end=i;break;}}
            if(end!=value.length()-1)break;value=value.substring(1,value.length()-1).trim();
        }
        return value;
    }
    private static List<String> tokens(String source) {
        Pattern lexer=Pattern.compile("\\s+|[A-Za-z_]\\w*|(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?[fF]?|==|!=|<=|>=|&&|\\|\\||\\+=|-=|[{}()\\[\\];,.+*/%<>=!-]");
        Matcher m=lexer.matcher(source);List<String> result=new ArrayList<>();int at=0;
        while(m.find()) {
            if(m.start()!=at)throw new IllegalArgumentException("Unknown GLSL token");at=m.end();String token=m.group();
            if(token.isBlank())continue;
            result.add(Character.isDigit(token.charAt(0))||token.startsWith(".")&&token.length()>1
                    ?Double.toString(number(token)):token);
        }
        if(at!=source.length())throw new IllegalArgumentException("Unknown GLSL suffix");
        return result;
    }
}
