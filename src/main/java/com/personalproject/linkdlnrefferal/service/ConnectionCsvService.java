package com.personalproject.linkdlnrefferal.service;

import com.personalproject.linkdlnrefferal.dto.response.ConnectionImportResponse;
import org.springframework.web.multipart.MultipartFile;

public interface ConnectionCsvService {

    byte[] exportCsv();

    ConnectionImportResponse importCsv(MultipartFile file);
}
