package com.seoanalytics.controller;

import com.seoanalytics.dto.AuditRequest;
import com.seoanalytics.dto.AuditResponse;
import com.seoanalytics.dto.AuditSummaryResponse;
import com.seoanalytics.service.AuditService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/audits")
public class AuditsController {

    private final AuditService auditService;

    public AuditsController(AuditService auditService) {
        this.auditService = auditService;
    }

    @PostMapping
    public ResponseEntity<AuditResponse> create(@Valid @RequestBody AuditRequest request) {
        return ResponseEntity.status(HttpStatus.OK).body(auditService.audit(request.url()));
    }

    @GetMapping
    public AuditSummaryResponse.Page list(@RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        return auditService.list(page, size);
    }

    @GetMapping("/{id}")
    public AuditResponse get(@PathVariable String id) {
        return auditService.get(id);
    }
}
