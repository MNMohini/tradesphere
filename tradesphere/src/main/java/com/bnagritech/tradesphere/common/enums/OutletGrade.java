package com.bnagritech.tradesphere.common.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/** Business class of the outlet (A+ = most valuable). */
public enum OutletGrade {
    A_PLUS("A+"),
    A("A"),
    B_PLUS("B+"),
    B("B"),
    C_PLUS("C+"),
    C("C"),
    D("D");

    private final String label;

    OutletGrade(String label) {
        this.label = label;
    }

    @JsonValue
    public String getLabel() {
        return label;
    }

    @JsonCreator
    public static OutletGrade fromLabel(String value) {
        if (value == null) return null;
        for (OutletGrade g : values()) {
            if (g.label.equalsIgnoreCase(value) || g.name().equalsIgnoreCase(value)) {
                return g;
            }
        }
        throw new IllegalArgumentException("Unknown OutletGrade: " + value);
    }
}
