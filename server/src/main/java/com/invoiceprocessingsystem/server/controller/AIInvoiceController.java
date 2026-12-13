
package com.invoiceprocessingsystem.server.controller;

import com.invoiceprocessingsystem.server.service.AIInvoiceService;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/ai")
public class AIInvoiceController {

    private final AIInvoiceService aiInvoiceService;

    public AIInvoiceController(AIInvoiceService aiInvoiceService) {
        this.aiInvoiceService = aiInvoiceService;
    }

    @PostMapping(
            value = "/scan-invoice",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<?> scanInvoice(
            @RequestParam("file") MultipartFile file) {

        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body("Please upload an invoice file.");
        }

        String contentType = file.getContentType();

        if (contentType == null ||
                !(contentType.equals("application/pdf") ||
                        contentType.equals("image/jpeg") ||
                        contentType.equals("image/png"))) {

            return ResponseEntity.badRequest()
                    .body("Only PDF, JPG and PNG files are allowed.");
        }

        try {
            Object result = aiInvoiceService.scanInvoice(file);
            return ResponseEntity.ok(result);

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(e.getMessage());

        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body("Invoice scanning failed: " + e.getMessage());
        }
    }
}
