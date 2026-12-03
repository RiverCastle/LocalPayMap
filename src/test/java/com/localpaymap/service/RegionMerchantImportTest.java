package com.localpaymap.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.localpaymap.client.NaverGeocodingClient;
import com.localpaymap.domain.Store;
import com.localpaymap.repository.StoreRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.client.HttpClientErrorException;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class RegionMerchantImportTest {

    @Autowired MockMvc mockMvc;
    @Autowired StoreRepository storeRepository;
    @MockitoBean NaverGeocodingClient geocodingClient;

    private ResultActions importRows(String currencyName, String... rows) throws Exception {
        String body = "{\"regionName\":\"경기도 용인시\",\"currencyName\":\"" + currencyName + "\",\"rows\":["
                + String.join(",", rows) + "]}";
        return mockMvc.perform(post("/admin/api/stores/import-region")
                .with(user("admin").roles("ADMIN"))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private static String row(String no, String name, String lot, String state) {
        return """
                {"CMPNM_NM":"%s","INDUTYPE_NM":"2102(축산물,정육점/축산물,정육점)","REFINE_LOTNO_ADDR":"%s",
                 "REFINE_ROADNM_ADDR":"","REFINE_ZIPNO":"","REFINE_WGS84_LOGT":null,"REFINE_WGS84_LAT":null,
                 "FRCS_NO":"%s","LEAD_TAX_MAN_STATE":"%s","CLSBIZ_DAY":null}"""
                .formatted(name, lot, no, state);
    }

    private Optional<Store> find(String externalId) {
        return storeRepository.findAll().stream()
                .filter(s -> externalId.equals(s.getExternalId()))
                .findFirst();
    }

    @Test
    void geocodesLotAddressThenUpsertsAndRemovesClosed() throws Exception {
        when(geocodingClient.geocode("용인 신봉동 297-1번지"))
                .thenReturn(Optional.of(new NaverGeocodingClient.GeoPoint(37.3, 127.0)));
        when(geocodingClient.geocode("없는 주소")).thenReturn(Optional.empty());
        String ok = row("T-1", "황우", "용인 신봉동 297-1번지", "계속사업자");
        String bad = row("T-2", "신진전파사", "없는 주소", "계속사업자");

        importRows("테스트페이", ok, bad)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inserted").value(1))
                .andExpect(jsonPath("$.failures[0].merchantNo").value("T-2"));
        Store saved = find("T-1").orElseThrow();
        assertThat(saved.getLat()).isEqualTo(37.3);
        assertThat(saved.getLng()).isEqualTo(127.0);
        assertThat(saved.getJibunAddress()).isEqualTo("용인 신봉동 297-1번지");
        assertThat(saved.getRoadAddress()).isNull();
        assertThat(saved.getCategory()).isEqualTo("축산물,정육점/축산물,정육점");

        // 같은 데이터를 다시 넣으면 수정만 되고, 주소가 같으면 지오코딩을 다시 하지 않는다.
        importRows("테스트페이", ok).andExpect(jsonPath("$.inserted").value(0)).andExpect(jsonPath("$.updated").value(1));
        verify(geocodingClient, times(1)).geocode("용인 신봉동 297-1번지");

        importRows("테스트페이", row("T-1", "황우", "용인 신봉동 297-1번지", "폐업자"))
                .andExpect(jsonPath("$.removed").value(1));
        assertThat(find("T-1")).isEmpty();
    }

    @Test
    void stopsWithoutSavingWhenGeocodingApiRejectsTheRequest() throws Exception {
        when(geocodingClient.geocode(anyString()))
                .thenThrow(HttpClientErrorException.create(HttpStatus.UNAUTHORIZED, "Unauthorized", null, null, null));

        importRows("오류페이", row("T-9", "가게", "어딘가 1", "계속사업자")).andExpect(status().isBadGateway());

        assertThat(find("T-9")).isEmpty();
    }

    @Test
    void usesCoordinatesFromSourceWithoutGeocoding() throws Exception {
        importRows("좌표페이", row("T-5", "좌표가게", "어딘가 5", "계속사업자")
                        .replace("\"REFINE_WGS84_LOGT\":null", "\"REFINE_WGS84_LOGT\":\"127.5\"")
                        .replace("\"REFINE_WGS84_LAT\":null", "\"REFINE_WGS84_LAT\":\"37.5\""))
                .andExpect(jsonPath("$.inserted").value(1));
        verify(geocodingClient, never()).geocode(anyString());
    }

    @Test
    void pageRendersForAdmin() throws Exception {
        mockMvc.perform(get("/admin/stores/import-region").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/region-import"));
    }
}
