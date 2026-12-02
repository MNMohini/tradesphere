package com.bnagritech.tradesphere.brand.model;

import com.bnagritech.tradesphere.common.enums.ActiveStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Document(collection = "brands")
public class Brand {

    @Id
    private String id;

    // Business code entered by the admin, stored in capitals. Cannot be changed later.
    @Indexed(unique = true)
    private String brandId;

    private String brandName;

    private ActiveStatus status;

    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
