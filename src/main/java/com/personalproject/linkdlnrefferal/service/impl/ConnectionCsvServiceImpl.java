package com.personalproject.linkdlnrefferal.service.impl;

import com.personalproject.linkdlnrefferal.dto.request.ConnectionRequest;
import com.personalproject.linkdlnrefferal.dto.response.ConnectionImportError;
import com.personalproject.linkdlnrefferal.dto.response.ConnectionImportResponse;
import com.personalproject.linkdlnrefferal.dto.response.ConnectionResponse;
import com.personalproject.linkdlnrefferal.exception.BadRequestException;
import com.personalproject.linkdlnrefferal.service.ConnectionCsvService;
import com.personalproject.linkdlnrefferal.service.ConnectionService;
import com.personalproject.linkdlnrefferal.util.CsvUtils;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ConnectionCsvServiceImpl implements ConnectionCsvService {

    private static final int MAX_ROWS = 5_000;
    private static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024;
    private static final int MAX_REPORTED_ERRORS = 100;
    private static final List<CsvField> EXPORT_FIELDS = List.of(
            CsvField.FIRST_NAME,
            CsvField.LAST_NAME,
            CsvField.EMAIL,
            CsvField.COMPANY,
            CsvField.JOB_TITLE,
            CsvField.LOCATION,
            CsvField.LINKEDIN_PROFILE_URL,
            CsvField.CATEGORY,
            CsvField.STRENGTH,
            CsvField.TAGS,
            CsvField.NOTES
    );
    private static final Map<String, CsvField> HEADER_ALIASES = buildHeaderAliases();

    private final ConnectionService connectionService;
    private final Validator validator;

    @Override
    @Transactional(readOnly = true)
    public byte[] exportCsv() {
        StringBuilder csv = new StringBuilder();
        csv.append(CsvUtils.formatRow(EXPORT_FIELDS.stream().map(CsvField::header).toList()))
                .append("\r\n");

        for (ConnectionResponse connection : connectionService.getAll()) {
            csv.append(CsvUtils.formatRow(toCsvRow(connection))).append("\r\n");
        }

        return ("\uFEFF" + csv).getBytes(StandardCharsets.UTF_8);
    }

    @Override
    @Transactional
    public ConnectionImportResponse importCsv(MultipartFile file) {
        validateFile(file);

        List<List<String>> rows;
        try {
            rows = CsvUtils.parse(new String(file.getBytes(), StandardCharsets.UTF_8));
        } catch (IllegalArgumentException exception) {
            throw new BadRequestException(exception.getMessage());
        } catch (IOException exception) {
            throw new BadRequestException("Unable to read the CSV file.");
        }

        if (rows.isEmpty()) {
            throw new BadRequestException("The CSV file is empty.");
        }

        Map<CsvField, Integer> headerIndexes = mapHeaders(rows.getFirst());
        requireHeaders(headerIndexes, CsvField.FIRST_NAME, CsvField.LAST_NAME);

        List<ConnectionImportError> errors = new ArrayList<>();
        int imported = 0;
        int skipped = 0;
        int dataRows = 0;

        for (int index = 1; index < rows.size(); index++) {
            List<String> row = rows.get(index);
            if (isBlankRow(row)) {
                continue;
            }

            dataRows++;
            if (dataRows > MAX_ROWS) {
                throw new BadRequestException("CSV contains more than " + MAX_ROWS + " rows.");
            }

            ConnectionRequest request = toRequest(row, headerIndexes);
            List<String> violations = validator.validate(request).stream()
                    .map(this::formatViolation)
                    .sorted()
                    .toList();

            if (!violations.isEmpty()) {
                skipped++;
                addError(errors, index + 1, String.join("; ", violations));
                continue;
            }

            connectionService.create(request);
            imported++;
        }

        if (dataRows == 0) {
            throw new BadRequestException("The CSV file does not contain any connection rows.");
        }

        return new ConnectionImportResponse(imported, skipped, errors);
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Please choose a CSV file to import.");
        }

        String fileName = file.getOriginalFilename();
        if (fileName == null || !fileName.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new BadRequestException("Please upload a file with a .csv extension.");
        }

        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new BadRequestException("CSV files must be 5 MB or smaller.");
        }
    }

    private Map<CsvField, Integer> mapHeaders(List<String> headerRow) {
        Map<CsvField, Integer> indexes = new EnumMap<>(CsvField.class);

        for (int index = 0; index < headerRow.size(); index++) {
            CsvField field = HEADER_ALIASES.get(normalizeHeader(headerRow.get(index)));
            if (field == null) {
                continue;
            }

            if (indexes.containsKey(field)) {
                throw new BadRequestException("CSV contains duplicate column: " + field.header());
            }

            indexes.put(field, index);
        }

        return indexes;
    }

    private void requireHeaders(Map<CsvField, Integer> headerIndexes, CsvField... fields) {
        List<String> missing = Arrays.stream(fields)
                .filter(field -> !headerIndexes.containsKey(field))
                .map(CsvField::header)
                .toList();

        if (!missing.isEmpty()) {
            throw new BadRequestException("CSV is missing required columns: " + String.join(", ", missing));
        }
    }

    private ConnectionRequest toRequest(List<String> row, Map<CsvField, Integer> headerIndexes) {
        ConnectionRequest request = new ConnectionRequest();
        request.setFirstName(value(row, headerIndexes, CsvField.FIRST_NAME));
        request.setLastName(value(row, headerIndexes, CsvField.LAST_NAME));
        request.setEmail(value(row, headerIndexes, CsvField.EMAIL));
        request.setCompany(value(row, headerIndexes, CsvField.COMPANY));
        request.setJobTitle(value(row, headerIndexes, CsvField.JOB_TITLE));
        request.setLocation(value(row, headerIndexes, CsvField.LOCATION));
        request.setLinkedinProfileUrl(value(row, headerIndexes, CsvField.LINKEDIN_PROFILE_URL));
        request.setCategory(value(row, headerIndexes, CsvField.CATEGORY));
        request.setStrength(value(row, headerIndexes, CsvField.STRENGTH));
        request.setTags(parseTags(value(row, headerIndexes, CsvField.TAGS)));
        request.setNotes(value(row, headerIndexes, CsvField.NOTES));
        return request;
    }

    private List<String> toCsvRow(ConnectionResponse connection) {
        Map<CsvField, String> values = new EnumMap<>(CsvField.class);
        values.put(CsvField.FIRST_NAME, connection.getFirstName());
        values.put(CsvField.LAST_NAME, connection.getLastName());
        values.put(CsvField.EMAIL, connection.getEmail());
        values.put(CsvField.COMPANY, connection.getCompany());
        values.put(CsvField.JOB_TITLE, connection.getJobTitle());
        values.put(CsvField.LOCATION, connection.getLocation());
        values.put(CsvField.LINKEDIN_PROFILE_URL, connection.getLinkedinProfileUrl());
        values.put(CsvField.CATEGORY, connection.getCategory());
        values.put(CsvField.STRENGTH, connection.getStrength());
        values.put(CsvField.TAGS, connection.getTags() == null ? "" : String.join("; ", connection.getTags()));
        values.put(CsvField.NOTES, connection.getNotes());

        return EXPORT_FIELDS.stream()
                .map(field -> values.getOrDefault(field, ""))
                .toList();
    }

    private String value(List<String> row, Map<CsvField, Integer> headerIndexes, CsvField field) {
        Integer index = headerIndexes.get(field);
        if (index == null || index >= row.size()) {
            return "";
        }

        return row.get(index).trim();
    }

    private List<String> parseTags(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }

        return Arrays.stream(value.split("[;,]"))
                .map(String::trim)
                .filter(tag -> !tag.isEmpty())
                .toList();
    }

    private boolean isBlankRow(List<String> row) {
        return row.stream().allMatch(String::isBlank);
    }

    private String formatViolation(ConstraintViolation<ConnectionRequest> violation) {
        return violation.getPropertyPath() + " " + violation.getMessage();
    }

    private void addError(List<ConnectionImportError> errors, int row, String message) {
        if (errors.size() < MAX_REPORTED_ERRORS) {
            errors.add(new ConnectionImportError(row, message));
        }
    }

    private static String normalizeHeader(String header) {
        return header == null
                ? ""
                : header.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static Map<String, CsvField> buildHeaderAliases() {
        Map<String, CsvField> aliases = new HashMap<>();
        for (CsvField field : CsvField.values()) {
            aliases.put(normalizeHeader(field.header()), field);
            for (String alias : field.aliases()) {
                aliases.put(normalizeHeader(alias), field);
            }
        }
        return Map.copyOf(aliases);
    }

    private enum CsvField {
        FIRST_NAME("First Name", Set.of("firstName", "first", "givenName")),
        LAST_NAME("Last Name", Set.of("lastName", "last", "surname", "familyName")),
        EMAIL("Email", Set.of("emailAddress")),
        COMPANY("Company", Set.of("organization", "organisation", "companyName")),
        JOB_TITLE("Job Title", Set.of("jobTitle", "title", "role", "position")),
        LOCATION("Location", Set.of("city", "region")),
        LINKEDIN_PROFILE_URL("LinkedIn Profile URL", Set.of("linkedinProfileUrl", "linkedinUrl", "linkedin", "profileUrl")),
        CATEGORY("Category", Set.of("connectionCategory")),
        STRENGTH("Strength", Set.of("connectionStrength")),
        TAGS("Tags", Set.of("tag")),
        NOTES("Notes", Set.of("note", "comments", "comment"));

        private final String header;
        private final Set<String> aliases;

        CsvField(String header, Set<String> aliases) {
            this.header = header;
            this.aliases = aliases;
        }

        public String header() {
            return header;
        }

        public Set<String> aliases() {
            return aliases;
        }
    }
}
