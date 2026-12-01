package com.bnagritech.tradesphere.mdm.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Result for one row of an uploaded spreadsheet. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class MdmRowResult {

    public enum Status {
        /** Dry run: the row passed every check and would be imported. */
        VALID,
        /** Dry run: the row has a problem and would be rejected. */
        INVALID,
        /** Imported: the record was saved. */
        CREATED,
        /** Import: the row was rejected at save time. */
        FAILED
    }

    // Row number as shown in Excel (the header is row 1)
    private int row;
    // outletCode for outlets, userName for users (when known)
    private String key;
    private Status status;
    private String message;
    // Filled only for created users; shown once, like the existing user import
    private String temporaryPassword;
}
