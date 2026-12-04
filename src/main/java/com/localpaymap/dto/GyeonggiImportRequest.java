package com.localpaymap.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GyeonggiImportRequest(
        Long currencyTypeId,
        @Size(max = 100, message = "지역명은 100자 이하여야 합니다.") String regionName,
        @Size(max = 100, message = "지역화폐명은 100자 이하여야 합니다.") String currencyName,
        @NotBlank(message = "시 이름을 입력해 주세요.") @Size(max = 30, message = "시 이름이 너무 깁니다.") String sigunName,
        @Min(value = 1, message = "시작 페이지는 1 이상이어야 합니다.") Integer startPage) {}
