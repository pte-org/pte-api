package com.pte.aiconfig.internal.probe;

import java.util.List;

/** The model ids a gateway lists; {@code available=false} lets the admin type a model name instead. */
public record ModelList(boolean available, List<String> models) {

    public static ModelList unavailable() {
        return new ModelList(false, List.of());
    }
}
