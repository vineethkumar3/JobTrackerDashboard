package com.example.Dashboard;

import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.http.HttpTransport;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.googleapis.auth.oauth2.GoogleCredential;
import com.google.api.services.sheets.v4.Sheets;
import com.google.api.services.sheets.v4.model.ValueRange;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;


@Service
public class GoogleSheetsSubmissionService {

    private final Sheets sheetsService;
    private final String spreadsheetId;
    private final String dataRange;

    private final DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public GoogleSheetsSubmissionService(
            @Value("${google.sheets.credentials}") Resource credentialsResource,
            @Value("${google.sheets.spreadsheet-id}") String spreadsheetId,
            @Value("${google.sheets.range}") String dataRange
    ) throws GeneralSecurityException, IOException {

        this.spreadsheetId = spreadsheetId;
        this.dataRange = dataRange;

        JsonFactory jsonFactory = GsonFactory.getDefaultInstance();
        HttpTransport httpTransport = GoogleNetHttpTransport.newTrustedTransport();

        try (InputStream in = credentialsResource.getInputStream()) {
            GoogleCredential credential = GoogleCredential.fromStream(in)
                    .createScoped(Collections.singletonList("https://www.googleapis.com/auth/spreadsheets.readonly"));

            this.sheetsService = new Sheets.Builder(httpTransport, jsonFactory, credential)
                    .setApplicationName("JobTracker")
                    .build();
        }
    }

    /** Read all rows from the sheet and convert to Submission list */
public List<Submission> getAllSubmissions() {
    try {
        ValueRange response = sheetsService.spreadsheets().values()
                .get(spreadsheetId, dataRange)
                .execute();

        List<List<Object>> values = response.getValues();
        if (values == null || values.isEmpty()) {
            return Collections.emptyList();
        }

        List<Submission> submissions = new ArrayList<>();

        int rowNumber = 2; // because A2:K1000 (row 2 is first data row)
        for (List<Object> row : values) {
            Submission s = new Submission();

            s.setId((long) rowNumber);   // <-- synthetic ID from row number

            s.setDate(parseDate(getCell(row, 0)));
            s.setName(getCell(row, 1));
            s.setPhone(getCell(row, 2));
            s.setEmail(getCell(row, 3));
            s.setVendorCompany(getCell(row, 4));
            s.setRoleTitle(getCell(row, 5));
            s.setEngagementType(getCell(row, 6));
            s.setDlLocation(getCell(row, 7));
            s.setClient(getCell(row, 8));
            s.setStatus(getCell(row, 9));
            s.setNotes(getCell(row, 10));

            submissions.add(s);
            rowNumber++;
        }

        return submissions;
    } catch (Exception e) {
        e.printStackTrace();
        return Collections.emptyList();
    }
}
public Submission getSubmissionByRowId(Long id) {
    if (id == null) return null;
    return getAllSubmissions().stream()
            .filter(s -> id.equals(s.getId()))
            .findFirst()
            .orElse(null);
}


    private String getCell(List<Object> row, int index) {
        if (row.size() > index && row.get(index) != null) {
            return row.get(index).toString();
        }
        return null;
    }

    private LocalDate parseDate(String s) {
    if (s == null || s.isBlank()) return null;

    // Try several common formats
    List<DateTimeFormatter> formatters = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE,                 // 2025-12-11
            DateTimeFormatter.ofPattern("M/d/yyyy"),          // 12/11/2025
            DateTimeFormatter.ofPattern("MM/dd/yyyy"),        // 12/11/2025 with leading zeros
            DateTimeFormatter.ofPattern("d/M/yyyy"),          // 11/12/2025 (dd/MM/yyyy style)
            DateTimeFormatter.ofPattern("dd/MM/yyyy")         // 11/12/2025 with leading zeros
    );

    for (DateTimeFormatter f : formatters) {
        try {
            return LocalDate.parse(s, f);
        } catch (Exception ignored) {
        }
    }

    // If nothing matches, give up
    return null;
}

}
