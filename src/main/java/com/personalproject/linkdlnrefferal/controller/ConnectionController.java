package com.personalproject.linkdlnrefferal.controller;

import com.personalproject.linkdlnrefferal.dto.request.ConnectionRequest;
import com.personalproject.linkdlnrefferal.dto.response.ConnectionImportResponse;
import com.personalproject.linkdlnrefferal.dto.response.ConnectionResponse;
import com.personalproject.linkdlnrefferal.service.ConnectionCsvService;
import com.personalproject.linkdlnrefferal.service.ConnectionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/connections")
@RequiredArgsConstructor
public class ConnectionController {

    private final ConnectionService connectionService;
    private final ConnectionCsvService connectionCsvService;

    @PostMapping
    public ResponseEntity<ConnectionResponse> create(@Valid @RequestBody ConnectionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(connectionService.create(request));
    }

    @GetMapping
    public ResponseEntity<List<ConnectionResponse>> getAll() {
        return ResponseEntity.ok(connectionService.getAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ConnectionResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(connectionService.getById(id));
    }

    @GetMapping(value = "/export", produces = "text/csv")
    public ResponseEntity<byte[]> exportCsv() {
        String fileName = "connections-" + LocalDate.now() + ".csv";
        ContentDisposition disposition = ContentDisposition.attachment().filename(fileName).build();

        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(connectionCsvService.exportCsv());
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ConnectionImportResponse> importCsv(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(connectionCsvService.importCsv(file));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ConnectionResponse> update(@PathVariable Long id, @Valid @RequestBody ConnectionRequest request) {
        return ResponseEntity.ok(connectionService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        connectionService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
