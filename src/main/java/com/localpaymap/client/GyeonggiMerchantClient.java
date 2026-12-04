package com.localpaymap.client;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 경기데이터드림 지역화폐 가맹점 현황(RegionMnyFacltStus) 조회.
 * 인증키가 쿼리스트링에 들어가므로, URL이 담긴 예외 메시지를 로그나 화면에 내보내지 않는다.
 */
@Component
public class GyeonggiMerchantClient {

    private static final Logger log = LoggerFactory.getLogger(GyeonggiMerchantClient.class);

    private static final String SERVICE = "RegionMnyFacltStus";
    private static final String OK = "INFO-000";
    private static final String NO_DATA = "INFO-200";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String key;

    public GyeonggiMerchantClient(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            @Value("${gg-open-data.base-url:https://openapi.gg.go.kr}") String baseUrl,
            @Value("${gg-open-data.key:${GG_OPEN_DATA_KEY:}}") String key) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(10));
        requestFactory.setReadTimeout(Duration.ofSeconds(60));
        // 공유 빌더의 설정을 바꾸지 않도록 복제해서 쓴다.
        this.restClient = restClientBuilder.clone().baseUrl(baseUrl).requestFactory(requestFactory).build();
        this.objectMapper = objectMapper;
        this.key = key.trim();
    }

    public boolean isConfigured() {
        return !key.isEmpty();
    }

    /** pageIndex는 1부터. 해당 페이지에 데이터가 없으면 rows가 빈 결과를 돌려준다. */
    public Page fetch(String sigunName, int pageIndex, int pageSize) {
        byte[] body;
        try {
            body = restClient
                    .get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/" + SERVICE)
                            .queryParam("Type", "json")
                            .queryParam("SIGUN_NM", "{sigun}")
                            .queryParam("pSize", pageSize)
                            .queryParam("pIndex", pageIndex)
                            .queryParam("KEY", "{key}")
                            .build(sigunName, key))
                    .retrieve()
                    .body(byte[].class);
        } catch (RestClientException e) {
            log.warn("경기데이터드림 호출 실패: {} (pIndex={})", e.getClass().getSimpleName(), pageIndex);
            throw new FetchException("경기데이터드림 호출에 실패했습니다. (" + e.getClass().getSimpleName() + ")");
        }
        return parse(objectMapper, body);
    }

    static Page parse(ObjectMapper objectMapper, byte[] body) {
        if (body == null || body.length == 0) {
            throw new FetchException("경기데이터드림 응답이 비어 있습니다.");
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            JsonNode sections = root.path(SERVICE);
            if (!sections.isArray()) {
                // 오류와 "데이터 없음"은 {"RESULT": {...}} 형태로 내려온다.
                return emptyOrThrow(root.path("RESULT"));
            }
            int totalCount = 0;
            List<RegionMerchantRow> rows = new ArrayList<>();
            for (JsonNode section : sections) {
                for (JsonNode head : section.path("head")) {
                    if (head.has("list_total_count")) {
                        totalCount = head.path("list_total_count").asInt();
                    }
                    if (head.has("RESULT") && !OK.equals(head.path("RESULT").path("CODE").asString(""))) {
                        return emptyOrThrow(head.path("RESULT"));
                    }
                }
                for (JsonNode row : section.path("row")) {
                    rows.add(objectMapper.treeToValue(row, RegionMerchantRow.class));
                }
            }
            return new Page(totalCount, rows);
        } catch (JacksonException e) {
            throw new FetchException("경기데이터드림 응답을 해석하지 못했습니다.");
        }
    }

    private static Page emptyOrThrow(JsonNode result) {
        String code = result.path("CODE").asString("");
        if (NO_DATA.equals(code)) {
            return new Page(0, List.of());
        }
        throw new FetchException(
                "경기데이터드림 오류: " + code + " " + result.path("MESSAGE").asString("알 수 없는 응답입니다."));
    }

    public record Page(int totalCount, List<RegionMerchantRow> rows) {}

    /** 메시지를 그대로 화면에 보여줘도 되는 조회 실패. */
    public static class FetchException extends RuntimeException {
        public FetchException(String message) {
            super(message);
        }
    }
}
