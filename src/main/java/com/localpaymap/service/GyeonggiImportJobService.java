package com.localpaymap.service;

import com.localpaymap.client.GyeonggiMerchantClient;
import com.localpaymap.client.RegionMerchantRow;
import com.localpaymap.controller.api.ApiException;
import com.localpaymap.domain.CurrencyType;
import com.localpaymap.dto.GyeonggiImportRequest;
import com.localpaymap.dto.GyeonggiImportStatus;
import com.localpaymap.dto.GyeonggiImportStatus.State;
import com.localpaymap.dto.RegionImportRequest;
import com.localpaymap.dto.RegionImportResponse;
import com.localpaymap.repository.CurrencyTypeRepository;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * 경기데이터드림을 첫 페이지부터 끝까지 조회해 가맹점을 반영하는 백그라운드 작업.
 * 한 번에 하나만 돌고, 상태는 메모리에만 둔다(서버를 재시작하면 사라진다). 저장은 upsert라 다시 실행해도 안전하다.
 */
@Service
public class GyeonggiImportJobService {

    private static final Logger log = LoggerFactory.getLogger(GyeonggiImportJobService.class);

    static final int PAGE_SIZE = 1000;
    /** 진행률 갱신과 중단 반응이 늦지 않도록 한 페이지를 나눠 저장한다. */
    private static final int CHUNK_SIZE = 20;
    private static final int FETCH_ATTEMPTS = 3;
    private static final int MAX_KEPT_FAILURES = 500;

    private final GyeonggiMerchantClient client;
    private final RegionMerchantImportService importService;
    private final CurrencyTypeRepository currencyTypeRepository;
    private final CurrencyTypeResolver currencyTypeResolver;
    private final long retryDelayMillis;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "gyeonggi-import");
        thread.setDaemon(true);
        return thread;
    });

    private volatile boolean stopRequested;

    // 아래 상태는 모두 this 락 안에서만 읽고 쓴다.
    private State state = State.IDLE;
    private String sigunName;
    private Long currencyTypeId;
    private int nextPage = 1;
    private int totalPages;
    private int totalCount;
    private int processed;
    private int inserted;
    private int updated;
    private int removed;
    private int skipped;
    private int failureCount;
    private final List<RegionImportResponse.Failure> failures = new ArrayList<>();
    private String message;

    public GyeonggiImportJobService(
            GyeonggiMerchantClient client,
            RegionMerchantImportService importService,
            CurrencyTypeRepository currencyTypeRepository,
            CurrencyTypeResolver currencyTypeResolver,
            @Value("${gg-open-data.retry-delay-millis:3000}") long retryDelayMillis) {
        this.client = client;
        this.importService = importService;
        this.currencyTypeRepository = currencyTypeRepository;
        this.currencyTypeResolver = currencyTypeResolver;
        this.retryDelayMillis = retryDelayMillis;
    }

    public synchronized GyeonggiImportStatus start(GyeonggiImportRequest request) {
        if (state == State.RUNNING) {
            throw new ApiException(HttpStatus.CONFLICT, "이미 가져오기가 실행 중입니다.");
        }
        if (!client.isConfigured()) {
            throw new IllegalArgumentException("경기데이터드림 인증키(GG_OPEN_DATA_KEY)가 설정되어 있지 않습니다.");
        }
        CurrencyType currencyType = currencyType(request);

        state = State.RUNNING;
        stopRequested = false;
        sigunName = request.sigunName().trim();
        currencyTypeId = currencyType.getId();
        nextPage = request.startPage() == null ? 1 : request.startPage();
        totalPages = 0;
        totalCount = 0;
        processed = 0;
        inserted = 0;
        updated = 0;
        removed = 0;
        skipped = 0;
        failureCount = 0;
        failures.clear();
        message = null;

        String sigun = sigunName;
        Long typeId = currencyTypeId;
        int startPage = nextPage;
        executor.execute(() -> run(sigun, typeId, startPage));
        return status();
    }

    public synchronized GyeonggiImportStatus status() {
        return new GyeonggiImportStatus(
                state,
                sigunName,
                currencyTypeId,
                nextPage,
                totalPages,
                totalCount,
                processed,
                inserted,
                updated,
                removed,
                skipped,
                failureCount,
                List.copyOf(failures),
                message);
    }

    /** 처리 중인 묶음까지 저장한 뒤 멈춘다. */
    public GyeonggiImportStatus stop() {
        stopRequested = true;
        return status();
    }

    @PreDestroy
    void shutdown() {
        stopRequested = true;
        executor.shutdownNow();
    }

    private void run(String sigun, Long typeId, int startPage) {
        try {
            for (int page = startPage; ; page++) {
                if (stopRequested) {
                    finish(State.STOPPED, "중단했습니다.");
                    return;
                }
                GyeonggiMerchantClient.Page result = fetch(sigun, page);
                if (result.rows().isEmpty()) {
                    finish(
                            page == 1 ? State.FAILED : State.COMPLETED,
                            page == 1
                                    ? "조회된 가맹점이 없습니다. 시 이름을 확인해 주세요."
                                    : page == startPage ? "시작 페이지에 데이터가 없습니다." : "가져오기를 마쳤습니다.");
                    return;
                }
                int pages = (result.totalCount() + PAGE_SIZE - 1) / PAGE_SIZE;
                synchronized (this) {
                    totalCount = result.totalCount();
                    totalPages = pages;
                }
                if (!importPage(typeId, result.rows())) {
                    finish(State.STOPPED, "중단했습니다.");
                    return;
                }
                synchronized (this) {
                    nextPage = page + 1;
                }
                if (page >= pages) {
                    finish(State.COMPLETED, "가져오기를 마쳤습니다.");
                    return;
                }
            }
        } catch (GyeonggiMerchantClient.FetchException | ApiException e) {
            finish(State.FAILED, e.getMessage());
        } catch (Exception e) {
            log.error("경기데이터드림 자동 가져오기 실패", e);
            finish(State.FAILED, "저장 중 오류가 발생했습니다. 서버 로그를 확인해 주세요.");
        }
    }

    /** 중간에 중단 요청이 오면 false. */
    private boolean importPage(Long typeId, List<RegionMerchantRow> rows) {
        for (int from = 0; from < rows.size(); from += CHUNK_SIZE) {
            if (stopRequested) {
                return false;
            }
            List<RegionMerchantRow> chunk = rows.subList(from, Math.min(from + CHUNK_SIZE, rows.size()));
            RegionImportResponse response =
                    importService.importBatch(new RegionImportRequest(typeId, null, null, chunk));
            synchronized (this) {
                processed += chunk.size();
                inserted += response.inserted();
                updated += response.updated();
                removed += response.removed();
                skipped += response.skipped();
                failureCount += response.failures().size();
                response.failures().stream()
                        .limit(MAX_KEPT_FAILURES - failures.size())
                        .forEach(failures::add);
            }
        }
        return true;
    }

    private GyeonggiMerchantClient.Page fetch(String sigun, int page) throws InterruptedException {
        for (int attempt = 1; ; attempt++) {
            try {
                return client.fetch(sigun, page, PAGE_SIZE);
            } catch (GyeonggiMerchantClient.FetchException e) {
                if (attempt >= FETCH_ATTEMPTS || stopRequested) {
                    throw e;
                }
                Thread.sleep(retryDelayMillis);
            }
        }
    }

    private synchronized void finish(State finalState, String finalMessage) {
        state = finalState;
        message = finalMessage;
        log.info(
                "경기데이터드림 가져오기 {} (시={}, 다음 페이지={}, 신규={}, 수정={}, 삭제={}, 실패={})",
                finalState, sigunName, nextPage, inserted, updated, removed, failureCount);
    }

    private CurrencyType currencyType(GyeonggiImportRequest request) {
        if (request.currencyTypeId() != null) {
            return currencyTypeRepository
                    .findById(request.currencyTypeId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "존재하지 않는 지역화폐 종류입니다: " + request.currencyTypeId()));
        }
        if (request.regionName() == null || request.regionName().isBlank()
                || request.currencyName() == null || request.currencyName().isBlank()) {
            throw new IllegalArgumentException("지역화폐를 선택하거나 지역명과 지역화폐명을 입력해 주세요.");
        }
        return currencyTypeResolver.resolve(request.regionName(), request.currencyName());
    }
}
