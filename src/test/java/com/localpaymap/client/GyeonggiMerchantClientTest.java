package com.localpaymap.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class GyeonggiMerchantClientTest {

    private static GyeonggiMerchantClient.Page parse(String json) {
        return GyeonggiMerchantClient.parse(JsonMapper.builder().build(), json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void readsTotalCountAndRows() {
        GyeonggiMerchantClient.Page page = parse("""
                {"RegionMnyFacltStus":[
                  {"head":[{"list_total_count":31366},{"RESULT":{"CODE":"INFO-000","MESSAGE":"정상"}},{"api_version":"1.0"}]},
                  {"row":[{"CMPNM_NM":"황우","FRCS_NO":"963459227","REFINE_WGS84_LAT":null,"BIZREGNO":"1"}]}
                ]}""");

        assertThat(page.totalCount()).isEqualTo(31366);
        assertThat(page.rows()).singleElement().satisfies(row -> {
            assertThat(row.name()).isEqualTo("황우");
            assertThat(row.merchantNo()).isEqualTo("963459227");
        });
    }

    @Test
    void noDataIsEmptyButOtherResultsAreErrors() {
        assertThat(parse("{\"RESULT\":{\"CODE\":\"INFO-200\",\"MESSAGE\":\"없음\"}}").rows()).isEmpty();
        assertThatThrownBy(() -> parse("{\"RESULT\":{\"CODE\":\"ERROR-290\",\"MESSAGE\":\"인증키 오류\"}}"))
                .isInstanceOf(GyeonggiMerchantClient.FetchException.class)
                .hasMessageContaining("ERROR-290");
        assertThatThrownBy(() -> parse("<html>")).isInstanceOf(GyeonggiMerchantClient.FetchException.class);
    }
}
