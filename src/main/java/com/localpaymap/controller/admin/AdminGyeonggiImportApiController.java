package com.localpaymap.controller.admin;

import com.localpaymap.dto.GyeonggiImportRequest;
import com.localpaymap.dto.GyeonggiImportStatus;
import com.localpaymap.service.GyeonggiImportJobService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/api/stores/import-gyeonggi")
public class AdminGyeonggiImportApiController {

    private final GyeonggiImportJobService jobService;

    public AdminGyeonggiImportApiController(GyeonggiImportJobService jobService) {
        this.jobService = jobService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public GyeonggiImportStatus start(@Valid @RequestBody GyeonggiImportRequest request) {
        return jobService.start(request);
    }

    @GetMapping
    public GyeonggiImportStatus status() {
        return jobService.status();
    }

    @PostMapping("/stop")
    public GyeonggiImportStatus stop() {
        return jobService.stop();
    }
}
