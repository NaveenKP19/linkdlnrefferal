package com.personalproject.linkdlnrefferal.dto.response;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ConnectionImportResponse {

    private int imported;
    private int skipped;
    private List<ConnectionImportError> errors;
}
