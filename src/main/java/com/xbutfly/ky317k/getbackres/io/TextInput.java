package com.xbutfly.ky317k.getbackres.io;

import java.io.IOException;
import java.io.Reader;

/** Bound untrusted resource input before parsing; ownership remains with the caller. */
public final class TextInput {
    public static final int PARAM_LIMIT = 262144;
    public static final int MARKER_LIMIT = 65536;

    private TextInput() {
    }

    public static String read(Reader reader, int limit) throws IOException {
        if (limit < 0) throw new IllegalArgumentException("Negative resource size limit");
        StringBuilder result = new StringBuilder(Math.min(limit, 4096));
        char[] buffer = new char[4096];
        int count;
        while ((count = reader.read(buffer, 0, Math.min(buffer.length, limit - result.length() + 1))) != -1) {
            if (result.length() + count > limit) throw new IOException("Resource text exceeds limit " + limit);
            result.append(buffer, 0, count);
        }
        return result.toString();
    }

    public static String json(Reader reader) throws IOException {
        String source = read(reader, MARKER_LIMIT);
        boolean quoted = false;
        boolean escaped = false;
        int depth = 0;
        for (int i = 0; i < source.length(); i++) {
            char value = source.charAt(i);
            if (quoted) {
                if (escaped) escaped = false;
                else if (value == '\\') escaped = true;
                else if (value == '"') quoted = false;
            } else if (value == '"') {
                quoted = true;
            } else if (value == '[' || value == '{') {
                if (++depth > 64) throw new IOException("Marker JSON exceeds nesting limit 64");
            } else if (value == ']' || value == '}') {
                depth--;
            }
        }
        return source;
    }
}
