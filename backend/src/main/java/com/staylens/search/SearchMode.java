package com.staylens.search;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Locale;

public enum SearchMode {
    FTS, VECTOR, HYBRID;

    @JsonCreator
    public static SearchMode parse(String s) {
        return s == null ? HYBRID : valueOf(s.trim().toUpperCase(Locale.ROOT));
    }

    @JsonValue
    public String json() {
        return name().toLowerCase(Locale.ROOT);
    }
}
