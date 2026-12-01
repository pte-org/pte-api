package com.pte.aiconfig.internal.dto;

import java.util.List;

/** The models a provider lists; {@code available=false} means type the name instead. */
public record ModelListResponse(boolean available, List<String> models) {
}
