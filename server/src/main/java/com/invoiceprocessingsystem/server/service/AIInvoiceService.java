
package com.invoiceprocessingsystem.server.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import tools.jackson.databind.ObjectMapper;

import java.util.Base64;
import java.util.List;
import java.util.Map;

@Service
public class AIInvoiceService {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    @Value("${gemini.api.key}")
    private String apiKey;

    @Value("${gemini.model}")
    private String model;

    public AIInvoiceService(
            RestClient.Builder builder,
            ObjectMapper objectMapper) {

        this.restClient = builder.build();
        this.objectMapper = objectMapper;
    }

    public Object scanInvoice(MultipartFile file) throws Exception {

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Invoice file is empty.");
        }

        String mimeType = file.getContentType();

        if (mimeType == null ||
                !(mimeType.equals("application/pdf") ||
                        mimeType.equals("image/jpeg") ||
                        mimeType.equals("image/png"))) {

            throw new IllegalArgumentException(
                    "Only PDF, JPG and PNG files are allowed.");
        }

        if (file.getSize() > 10 * 1024 * 1024) {
            throw new IllegalArgumentException(
                    "Maximum file size allowed is 10 MB.");
        }

        String base64File = Base64.getEncoder()
                .encodeToString(file.getBytes());

        String prompt = """
                You are an AI invoice extraction assistant.

                Analyze the uploaded invoice and extract its information.

                Return ONLY valid JSON in this format:

                {
                    "invoiceNumber": "",
                    "customerName": "",
                    "invoiceDate": "",
                    "dueDate": "",
                    "amount": null,
                    "gstAmount": null,
                    "totalAmount": null,
                    "currency": "INR"
                }

                Rules:
                1. Do not invent information.
                2. Use null for missing values.
                3. Dates must use YYYY-MM-DD format.
                4. Amounts must be numeric.
                5. Extract the actual invoice details.
                6. If the document is not an invoice,
                   return {"error": "Document is not an invoice"}.
                """;

        Map<String, Object> requestBody = Map.of(
                "contents", List.of(
                        Map.of(
                                "parts", List.of(
                                        Map.of("text", prompt),
                                        Map.of(
                                                "inlineData",
                                                Map.of(
                                                        "mimeType", mimeType,
                                                        "data", base64File
                                                )
                                        )
                                )
                        )
                ),
                "generationConfig", Map.of(
                        "responseMimeType", "application/json",
                        "temperature", 0
                )
        );

        String url =
                "https://generativelanguage.googleapis.com/v1beta/models/"
                        + model + ":generateContent";

        Map<?, ?> response = restClient.post()
                .uri(url)
                .header("x-goog-api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(requestBody)
                .retrieve()
                .body(Map.class);

        if (response == null) {
            throw new RuntimeException("Empty response from Gemini.");
        }

        Object candidatesObject = response.get("candidates");

        if (!(candidatesObject instanceof List<?> candidates)
                || candidates.isEmpty()) {
            throw new RuntimeException(
                    "Gemini could not extract invoice information.");
        }

        Map<?, ?> candidate = (Map<?, ?>) candidates.get(0);
        Map<?, ?> content = (Map<?, ?>) candidate.get("content");
        List<?> parts = (List<?>) content.get("parts");

        if (parts == null || parts.isEmpty()) {
            throw new RuntimeException("No invoice data returned by AI.");
        }

        Map<?, ?> firstPart = (Map<?, ?>) parts.get(0);
        String extractedText = String.valueOf(firstPart.get("text"));

        if (extractedText.isBlank() || extractedText.equals("null")) {
            throw new RuntimeException("AI returned empty invoice data.");
        }

        Map<?, ?> invoiceData = objectMapper.readValue(
                extractedText, Map.class);

        if (invoiceData.containsKey("error")) {
            throw new IllegalArgumentException(
                    String.valueOf(invoiceData.get("error")));
        }

        return invoiceData;
    }
}
