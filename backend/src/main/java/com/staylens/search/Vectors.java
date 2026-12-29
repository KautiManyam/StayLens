package com.staylens.search;

public final class Vectors {

    private Vectors() {}

    /** pgvector text form: "[0.1,0.2,...]". */
    public static String literal(float[] v) {
        StringBuilder b = new StringBuilder(v.length * 12);
        b.append('[');
        for (int i = 0; i < v.length; i++) {
            if (i > 0) b.append(',');
            b.append(v[i]);
        }
        return b.append(']').toString();
    }
}
