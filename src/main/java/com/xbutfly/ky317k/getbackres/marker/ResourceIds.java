package com.xbutfly.ky317k.getbackres.marker;

/** Canonical resource identities. Reject path traversal and ambiguous separators. */
public final class ResourceIds {
    private ResourceIds() {
    }

    public static String resource(String raw) {
        if (raw == null) return "";
        for (int i = 0; i < raw.length(); i++) {
            char value = raw.charAt(i);
            if (Character.isISOControl(value) && !Character.isWhitespace(value)) return "";
        }
        String value = raw.trim();
        if (value.isEmpty() || value.length() > 512) return "";
        int colon = value.indexOf(':');
        if (colon != value.lastIndexOf(':')) return "";
        String namespace = colon < 0 ? "minecraft" : value.substring(0, colon);
        String path = colon < 0 ? value : value.substring(colon + 1);
        if (!namespace.matches("[a-z0-9_.-]+") || namespace.equals(".") || namespace.equals("..")
                || !path.matches("[a-z0-9_./-]+")) return "";
        for (String segment : path.split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) return "";
        }
        return namespace + ":" + path;
    }

    public static String shader(String raw) {
        String identity = resource(raw);
        if (identity.isEmpty()) return "";
        int colon = identity.indexOf(':');
        String namespace = identity.substring(0, colon + 1);
        String path = identity.substring(colon + 1);
        if (path.startsWith("shaders/")) path = path.substring(8);
        // A repeated prefix is ambiguous and must not peel again on a second normalization.
        if (path.startsWith("shaders/")) return "";
        if (path.endsWith(".vsh")) path = path.substring(0, path.length() - 4);
        if (path.isEmpty() || path.endsWith("/") || path.endsWith(".vsh")) return "";
        return namespace + path;
    }
}
