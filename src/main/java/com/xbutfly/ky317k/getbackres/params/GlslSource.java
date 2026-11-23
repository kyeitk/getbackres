package com.xbutfly.ky317k.getbackres.params;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A deliberately restricted source view. Unknown active conditions fail closed. */
final class GlslSource {
    private static final Pattern FUNCTION = Pattern.compile(
            "\\b[A-Za-z_]\\w*\\s+(\\w+)\\s*\\([^;{}]*\\)\\s*\\{");

    record View(String variables, String operations, String margin) {
    }

    private static final class Branch {
        final boolean parent;
        boolean matched;
        boolean active;
        boolean elseSeen;

        Branch(boolean parent, boolean condition) {
            this.parent = parent;
            matched = condition;
            active = parent && condition;
        }
    }

    private GlslSource() {
    }

    static View view(String source) {
        if (source == null || source.length() > 262144) {
            throw new IllegalArgumentException("GLSL source missing or exceeds 256 KiB");
        }
        String normalized = source.startsWith("\uFEFF") ? source.substring(1) : source;
        normalized = normalized.replace("\r\n", "\n").replace('\r', '\n');
        String active = preprocess(ParamExtractor.stripComments(normalized));
        char[] globals = active.toCharArray();
        Map<String, List<String>> bodies = new HashMap<>();
        Matcher functions = FUNCTION.matcher(active);
        int cursor = 0;
        while (functions.find(cursor)) {
            String name = functions.group(1);
            int start = functions.end();
            int depth = 1;
            int end = start;
            while (end < active.length() && depth > 0) {
                char c = active.charAt(end++);
                if (c == '{') depth++;
                if (c == '}') depth--;
            }
            if (depth != 0) {
                throw new IllegalArgumentException("Unbalanced GLSL function: " + name);
            }
            bodies.computeIfAbsent(name, ignored -> new ArrayList<>()).add(active.substring(start, end - 1));
            Arrays.fill(globals, functions.start(), end, ' ');
            cursor = end;
        }
        if (bodies.isEmpty()) {
            return new View(active, active, active);
        }
        if (bodies.containsKey("maino") && bodies.containsKey("main")) {
            throw new IllegalArgumentException("Ambiguous maino/main entry; use inline parameters");
        }
        List<String> entries = bodies.getOrDefault("maino", bodies.get("main"));
        if (entries == null || entries.size() != 1) {
            throw new IllegalArgumentException("No unique maino/main entry; use inline parameters");
        }
        String entry = entries.get(0);
        String variables = new String(globals) + "\n" + entry;
        return new View(variables, entry, variables + "\n"
                + String.join("\n", bodies.getOrDefault("posCheck", List.of())));
    }

    private static String preprocess(String source) {
        StringBuilder out = new StringBuilder(source.length());
        Deque<Branch> branches = new ArrayDeque<>();
        Map<String, String> definitions = new HashMap<>();
        for (String line : source.split("\\R", -1)) {
            String trimmed = line.trim();
            boolean active = branches.isEmpty() || branches.peek().active;
            if (!trimmed.startsWith("#")) {
                if (active) {
                    for (String macro : definitions.keySet()) {
                        if (Pattern.compile("\\b" + Pattern.quote(macro) + "\\b").matcher(line).find()) {
                            throw new IllegalArgumentException("Macro expansion unsupported: " + macro
                                    + "; use inline parameters");
                        }
                    }
                }
                out.append(active ? line : "").append('\n');
                continue;
            }
            String[] directive = trimmed.substring(1).trim().split("\\s+", 2);
            String command = directive[0];
            String argument = directive.length > 1 ? directive[1].trim() : "";
            switch (command) {
                case "if", "ifdef", "ifndef" -> {
                    boolean condition = false;
                    if (active) {
                        if ("if".equals(command)) {
                            condition = condition(argument, definitions);
                        } else {
                            if (!definitions.containsKey(argument)) {
                                throw new IllegalArgumentException("Unresolved #" + command + " " + argument
                                        + "; use inline parameters");
                            }
                            condition = "ifdef".equals(command);
                        }
                    }
                    branches.push(new Branch(active, condition));
                }
                case "elif" -> {
                    Branch branch = requireBranch(branches);
                    if (branch.elseSeen) throw new IllegalArgumentException("#elif after #else");
                    boolean condition = branch.parent && !branch.matched && condition(argument, definitions);
                    branch.active = condition;
                    branch.matched |= condition;
                }
                case "else" -> {
                    Branch branch = requireBranch(branches);
                    if (branch.elseSeen) throw new IllegalArgumentException("Duplicate #else");
                    branch.elseSeen = true;
                    branch.active = branch.parent && !branch.matched;
                    branch.matched = true;
                }
                case "endif" -> {
                    requireBranch(branches);
                    branches.pop();
                }
                case "define" -> {
                    if (active) {
                        String[] definition = argument.split("\\s+", 2);
                        if (!definition[0].matches("[A-Za-z_]\\w*")) {
                            throw new IllegalArgumentException("Function-like macros unsupported; use inline parameters");
                        }
                        definitions.put(definition[0], definition.length == 1 ? "1" : definition[1]);
                    }
                }
                case "version", "extension", "line" -> { }
                default -> {
                    if (active) {
                        throw new IllegalArgumentException("Unsupported active directive #" + command
                                + "; use inline parameters");
                    }
                }
            }
            out.append('\n');
        }
        if (!branches.isEmpty()) throw new IllegalArgumentException("Unclosed GLSL conditional");
        return out.toString();
    }

    private static Branch requireBranch(Deque<Branch> branches) {
        if (branches.isEmpty()) throw new IllegalArgumentException("Unexpected GLSL conditional directive");
        return branches.peek();
    }

    private static boolean condition(String expression, Map<String, String> definitions) {
        String value = definitions.getOrDefault(expression, expression);
        if ("0".equals(value)) return false;
        if ("1".equals(value)) return true;
        throw new IllegalArgumentException("Unresolved #if " + expression + "; use inline parameters");
    }
}
