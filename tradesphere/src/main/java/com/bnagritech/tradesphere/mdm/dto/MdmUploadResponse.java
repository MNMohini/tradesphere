package com.bnagritech.tradesphere.mdm.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class MdmUploadResponse {

    private String entity;
    // true = only checked, nothing saved
    private boolean dryRun;
    private int total;
    // Rows that passed (dry run: VALID, import: CREATED)
    private int passed;
    // Rows that failed (dry run: INVALID, import: FAILED)
    private int failed;
    // Things the check cannot predict, for example duplicate-nearby checks for outlets
    private List<String> notes;
    private List<MdmRowResult> rows;
}
