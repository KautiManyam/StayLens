package com.staylens.ask;

import java.time.LocalDate;

/** A retrieved review shown to the model as [label], e.g. "R3". */
public record Excerpt(String label, long reviewId, long listingId, LocalDate date, String text) {}
