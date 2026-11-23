package com.xbutfly.ky317k.getbackres.marker;

import java.util.Map;

/** Exact ownership wins. Only vanilla may use an unambiguous marker fallback. */
public final class MarkerSelection {
    private MarkerSelection() {
    }

    public static Marker select(Map<String, Marker> markers, String sourcePackId, String shaderId) {
        if (!Marker.TARGET.equals(Marker.normalizeShaderPath(shaderId))) {
            return null;
        }
        Marker own = markers.get(sourcePackId);
        if (own != null) {
            return own.targets(shaderId) ? own : null;
        }
        if (!"vanilla".equals(sourcePackId)) {
            return null;
        }
        Marker candidate = null;
        for (Marker marker : markers.values()) {
            if (marker.targets(shaderId)) {
                if (candidate != null) {
                    return null;
                }
                candidate = marker;
            }
        }
        return candidate;
    }
}
