package com.localpaymap.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** displayOrder를 생략하면 0, active를 생략하면 true(노출). */
public record HotplaceRequest(
        @NotBlank(message = "지역명을 입력해 주세요.") @Size(max = 50, message = "지역명은 50자 이하로 입력해 주세요.") String name,
        @NotNull(message = "위도를 입력해 주세요.")
                @DecimalMin(value = "-90", message = "위도는 -90 ~ 90 범위여야 합니다.")
                @DecimalMax(value = "90", message = "위도는 -90 ~ 90 범위여야 합니다.")
                Double lat,
        @NotNull(message = "경도를 입력해 주세요.")
                @DecimalMin(value = "-180", message = "경도는 -180 ~ 180 범위여야 합니다.")
                @DecimalMax(value = "180", message = "경도는 -180 ~ 180 범위여야 합니다.")
                Double lng,
        Integer displayOrder,
        Boolean active) {}
