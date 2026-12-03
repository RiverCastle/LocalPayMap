package com.localpaymap.dto;

import com.localpaymap.client.RegionMerchantRow;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** currencyTypeId가 있으면 그 지역화폐에, 없으면 regionName+currencyName으로 찾거나 새로 만들어 넣는다. */
public record RegionImportRequest(
        Long currencyTypeId,
        @Size(max = 100, message = "지역명은 100자 이하여야 합니다.") String regionName,
        @Size(max = 100, message = "지역화폐명은 100자 이하여야 합니다.") String currencyName,
        @NotEmpty(message = "가져올 가맹점이 없습니다.")
                @Size(max = 100, message = "한 번에 100건까지만 가져올 수 있습니다.")
                List<@NotNull(message = "빈 항목이 있습니다.") RegionMerchantRow> rows) {}
