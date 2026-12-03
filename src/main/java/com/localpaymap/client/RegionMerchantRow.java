package com.localpaymap.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** 경기데이터드림 지역화폐 가맹점 현황(RegionMnyFacltStus) 응답의 row 한 건. 쓰는 필드만 받는다. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RegionMerchantRow(
        @JsonProperty("FRCS_NO") String merchantNo,
        @JsonProperty("CMPNM_NM") String name,
        @JsonProperty("INDUTYPE_NM") String industryName,
        @JsonProperty("REFINE_LOTNO_ADDR") String lotAddress,
        @JsonProperty("REFINE_ROADNM_ADDR") String roadAddress,
        @JsonProperty("REFINE_WGS84_LAT") Double lat,
        @JsonProperty("REFINE_WGS84_LOGT") Double lng,
        @JsonProperty("LEAD_TAX_MAN_STATE") String bizState) {}
