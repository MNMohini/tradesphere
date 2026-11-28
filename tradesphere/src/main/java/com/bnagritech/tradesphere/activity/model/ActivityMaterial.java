package com.bnagritech.tradesphere.activity.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Promotional material used, such as shelf strips, danglers, posters or banners. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ActivityMaterial {

    private String materialName;
    private Integer quantity;
}
