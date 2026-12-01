package com.personalproject.linkdlnrefferal.service.impl;

import com.personalproject.linkdlnrefferal.dto.request.ConnectionRequest;
import com.personalproject.linkdlnrefferal.dto.response.ConnectionImportResponse;
import com.personalproject.linkdlnrefferal.dto.response.ConnectionResponse;
import com.personalproject.linkdlnrefferal.exception.BadRequestException;
import com.personalproject.linkdlnrefferal.service.ConnectionService;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConnectionCsvServiceImplTest {

    private ConnectionService connectionService;
    private ConnectionCsvServiceImpl connectionCsvService;

    @BeforeEach
    void setUp() {
        connectionService = mock(ConnectionService.class);
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        connectionCsvService = new ConnectionCsvServiceImpl(connectionService, validator);
    }

    @Test
    void exportIncludesHeadersAndConnectionDetails() {
        when(connectionService.getAll()).thenReturn(List.of(connection()));

        String csv = new String(connectionCsvService.exportCsv(), StandardCharsets.UTF_8);

        assertThat(csv).startsWith("\uFEFFFirst Name,Last Name,Email,Company,Job Title,Location,"
                + "LinkedIn Profile URL,Category,Strength,Tags,Notes\r\n");
        assertThat(csv).contains("Ada,Lovelace,ada@example.com,Analytical Engines,Engineer,London,");
        assertThat(csv).contains("Alumni,Strong,math; women,\"Met, at an event\"\r\n");
    }

    @Test
    void importCreatesValidRowsAndReportsInvalidRows() {
        String csv = "First Name,Last Name,Email,Company,Job Title,Location,"
                + "LinkedIn Profile URL,Category,Strength,Tags,Notes\r\n"
                + "Ada,Lovelace,ada@example.com,Analytical Engines,Engineer,London,"
                + "https://linkedin.com/in/ada,Alumni,Strong,\"math; women\",\"Met, at an event\"\r\n"
                + ",Missing,not-an-email,,,,,,,,\r\n";
        MockMultipartFile file = file(csv);

        ConnectionImportResponse response = connectionCsvService.importCsv(file);

        assertThat(response.getImported()).isEqualTo(1);
        assertThat(response.getSkipped()).isEqualTo(1);
        assertThat(response.getErrors()).singleElement().satisfies(error -> {
            assertThat(error.getRow()).isEqualTo(3);
            assertThat(error.getMessage()).contains("email", "firstName");
        });

        ArgumentCaptor<ConnectionRequest> captor = ArgumentCaptor.forClass(ConnectionRequest.class);
        verify(connectionService).create(captor.capture());
        assertThat(captor.getValue().getFirstName()).isEqualTo("Ada");
        assertThat(captor.getValue().getTags()).containsExactly("math", "women");
        assertThat(captor.getValue().getNotes()).isEqualTo("Met, at an event");
    }

    @Test
    void importRejectsMissingRequiredHeaders() {
        MockMultipartFile file = file("Last Name,Email\r\nLovelace,ada@example.com\r\n");

        assertThatThrownBy(() -> connectionCsvService.importCsv(file))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("CSV is missing required columns: First Name");
    }

    @Test
    void importRejectsNonCsvFiles() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "connections.txt",
                "text/plain",
                "First Name,Last Name\r\nAda,Lovelace\r\n".getBytes(StandardCharsets.UTF_8)
        );

        assertThatThrownBy(() -> connectionCsvService.importCsv(file))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Please upload a file with a .csv extension.");
    }

    private MockMultipartFile file(String content) {
        return new MockMultipartFile(
                "file",
                "connections.csv",
                "text/csv",
                content.getBytes(StandardCharsets.UTF_8)
        );
    }

    private ConnectionResponse connection() {
        ConnectionResponse connection = new ConnectionResponse();
        connection.setFirstName("Ada");
        connection.setLastName("Lovelace");
        connection.setEmail("ada@example.com");
        connection.setCompany("Analytical Engines");
        connection.setJobTitle("Engineer");
        connection.setLocation("London");
        connection.setLinkedinProfileUrl("https://linkedin.com/in/ada");
        connection.setCategory("Alumni");
        connection.setStrength("Strong");
        connection.setTags(List.of("math", "women"));
        connection.setNotes("Met, at an event");
        return connection;
    }
}
