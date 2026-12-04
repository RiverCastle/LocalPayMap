package com.localpaymap.dto;

import java.util.List;

/** 한 묶음(batch)의 처리 결과. failures는 저장하지 못한 가맹점과 그 이유. */
public record RegionImportResponse(
        Long currencyTypeId, int inserted, int updated, int removed, int skipped, List<Failure> failures) {

    public record Failure(String merchantNo, String name, String address, String reason) {}
}
