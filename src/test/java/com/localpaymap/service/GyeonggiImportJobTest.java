package com.localpaymap.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.localpaymap.client.GyeonggiMerchantClient;
import com.localpaymap.client.RegionMerchantRow;
import com.localpaymap.dto.GyeonggiImportRequest;
import com.localpaymap.dto.GyeonggiImportStatus;
import com.localpaymap.repository.StoreRepository;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(properties = "gg-open-data.retry-delay-millis=1")
@ActiveProfiles("local")
class GyeonggiImportJobTest {

    @Autowired GyeonggiImportJobService jobService;
    @Autowired StoreRepository storeRepository;
    @MockitoBean GyeonggiMerchantClient client;

    @BeforeEach
    void configured() {
        when(client.isConfigured()).thenReturn(true);
    }

    /** 원본에 좌표가 있으면 지오코딩을 하지 않으므로 네이버 호출 없이 검증할 수 있다. */
    private static GyeonggiMerchantClient.Page page(String prefix, int total, int size) {
        return new GyeonggiMerchantClient.Page(
                total,
                IntStream.range(0, size)
                        .mapToObj(i -> new RegionMerchantRow(
                                prefix + i, "가게" + i, null, "주소 " + i, null, 37.0, 127.0, "계속사업자"))
                        .toList());
    }

    private GyeonggiImportStatus runToEnd(String sigun, Integer startPage) throws InterruptedException {
        jobService.start(new GyeonggiImportRequest(null, "경기도 " + sigun, "자동페이", sigun, startPage));
        for (int i = 0; i < 600; i++) {
            GyeonggiImportStatus status = jobService.status();
            if (status.state() != GyeonggiImportStatus.State.RUNNING) {
                return status;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("작업이 끝나지 않았습니다.");
    }

    @Test
    void importsEveryPageUntilTotalCount() throws Exception {
        when(client.fetch("가시", 1, 1000)).thenReturn(page("A1-", 1003, 1000));
        when(client.fetch("가시", 2, 1000)).thenReturn(page("A2-", 1003, 3));
        long before = storeRepository.count();

        GyeonggiImportStatus status = runToEnd("가시", null);

        assertThat(status.state()).isEqualTo(GyeonggiImportStatus.State.COMPLETED);
        assertThat(status.inserted()).isEqualTo(1003);
        assertThat(status.totalPages()).isEqualTo(2);
        assertThat(storeRepository.count() - before).isEqualTo(1003);
        verify(client, never()).fetch("가시", 3, 1000);
    }

    @Test
    void failureKeepsThePageToResumeFrom() throws Exception {
        when(client.fetch("나시", 1, 1000)).thenReturn(page("B1-", 2000, 5));
        when(client.fetch("나시", 2, 1000)).thenThrow(new GyeonggiMerchantClient.FetchException("호출 실패"));

        GyeonggiImportStatus status = runToEnd("나시", 1);

        assertThat(status.state()).isEqualTo(GyeonggiImportStatus.State.FAILED);
        assertThat(status.nextPage()).isEqualTo(2);
        assertThat(status.inserted()).isEqualTo(5);
        assertThat(status.message()).isEqualTo("호출 실패");
        verify(client, times(3)).fetch("나시", 2, 1000);
    }

    @Test
    void emptyFirstPageIsReportedAsAFailure() throws Exception {
        when(client.fetch(anyString(), anyInt(), anyInt())).thenReturn(new GyeonggiMerchantClient.Page(0, List.of()));

        assertThat(runToEnd("다시", 1).state()).isEqualTo(GyeonggiImportStatus.State.FAILED);
    }
}
