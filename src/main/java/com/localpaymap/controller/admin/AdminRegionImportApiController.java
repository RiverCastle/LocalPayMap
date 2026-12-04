package com.localpaymap.controller.admin;

import com.localpaymap.dto.RegionImportRequest;
import com.localpaymap.dto.RegionImportResponse;
import com.localpaymap.service.RegionMerchantImportService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/api/stores/import-region")
public class AdminRegionImportApiController {

    private final RegionMerchantImportService regionMerchantImportService;

    public AdminRegionImportApiController(RegionMerchantImportService regionMerchantImportService) {
        this.regionMerchantImportService = regionMerchantImportService;
    }

    @PostMapping
    public RegionImportResponse importBatch(@Valid @RequestBody RegionImportRequest request) {
        return regionMerchantImportService.importBatch(request);
    }
}
