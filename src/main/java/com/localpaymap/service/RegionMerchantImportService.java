package com.localpaymap.service;

import com.localpaymap.client.NaverGeocodingClient;
import com.localpaymap.client.RegionMerchantRow;
import com.localpaymap.controller.api.ApiException;
import com.localpaymap.domain.BizStatus;
import com.localpaymap.domain.CurrencyType;
import com.localpaymap.domain.Store;
import com.localpaymap.domain.StoreSource;
import com.localpaymap.dto.RegionImportRequest;
import com.localpaymap.dto.RegionImportResponse;
import com.localpaymap.repository.CurrencyTypeRepository;
import com.localpaymap.repository.StoreRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

/**
 * 관리자가 붙여넣은 경기데이터드림 가맹점 JSON을 지번주소로 지오코딩해 store에 반영한다.
 * source=IMPORTED, 지역화폐+가맹점번호(FRCS_NO) 기준 upsert라 같은 데이터를 다시 넣어도 안전하다.
 * 계속사업자가 아닌 가맹점은 넣지 않고, 이미 있으면 삭제한다.
 */
@Service
public class RegionMerchantImportService {

    private static final Logger log = LoggerFactory.getLogger(RegionMerchantImportService.class);

    private static final String ACTIVE_BIZ_STATE = "계속사업자";

    /** "2102(축산물,정육점/축산물,정육점)"에서 업종코드를 벗겨 기존 업종값("대분류/소분류") 형태로 맞춘다. */
    private static final Pattern CODED_INDUSTRY = Pattern.compile("^\\d+\\((.*)\\)$");

    private final StoreRepository storeRepository;
    private final CurrencyTypeRepository currencyTypeRepository;
    private final CurrencyTypeResolver currencyTypeResolver;
    private final NaverGeocodingClient geocodingClient;
    private final StoreReferenceCleaner storeReferenceCleaner;
    private final TransactionTemplate transactionTemplate;

    public RegionMerchantImportService(
            StoreRepository storeRepository,
            CurrencyTypeRepository currencyTypeRepository,
            CurrencyTypeResolver currencyTypeResolver,
            NaverGeocodingClient geocodingClient,
            StoreReferenceCleaner storeReferenceCleaner,
            TransactionTemplate transactionTemplate) {
        this.storeRepository = storeRepository;
        this.currencyTypeRepository = currencyTypeRepository;
        this.currencyTypeResolver = currencyTypeResolver;
        this.geocodingClient = geocodingClient;
        this.storeReferenceCleaner = storeReferenceCleaner;
        this.transactionTemplate = transactionTemplate;
    }

    /** 지오코딩(외부 호출)은 트랜잭션 밖에서 끝내고, DB 반영만 한 트랜잭션으로 묶는다. */
    public RegionImportResponse importBatch(RegionImportRequest request) {
        CurrencyType currencyType = currencyType(request);
        List<RegionImportResponse.Failure> failures = new ArrayList<>();
        int skipped = 0;

        // 같은 묶음에 같은 가맹점번호가 여러 번 있으면 마지막 것만 반영한다.
        Map<String, RegionMerchantRow> rows = new LinkedHashMap<>();
        for (RegionMerchantRow row : request.rows()) {
            String merchantNo = trimToNull(row.merchantNo());
            if (merchantNo == null || merchantNo.length() > 100) {
                failures.add(failure(row, "가맹점번호(FRCS_NO)가 없거나 너무 깁니다."));
            } else if (rows.put(merchantNo, row) != null) {
                skipped++;
            }
        }

        Map<String, Store> before = findExisting(currencyType, rows);
        Map<String, NaverGeocodingClient.GeoPoint> geocoded = new HashMap<>();
        Map<String, Store> incoming = new LinkedHashMap<>();
        List<String> closed = new ArrayList<>();

        for (Map.Entry<String, RegionMerchantRow> entry : rows.entrySet()) {
            String merchantNo = entry.getKey();
            RegionMerchantRow row = entry.getValue();
            String bizState = trimToNull(row.bizState());
            if (bizState != null && !ACTIVE_BIZ_STATE.equals(bizState)) {
                closed.add(merchantNo);
                continue;
            }
            String name = truncate(trimToNull(row.name()), 200);
            String lot = truncate(trimToNull(row.lotAddress()), 300);
            String road = truncate(trimToNull(row.roadAddress()), 300);
            if (name == null) {
                failures.add(failure(row, "가맹점명이 없습니다."));
                continue;
            }
            Optional<NaverGeocodingClient.GeoPoint> point =
                    locate(row, lot, road, before.get(merchantNo), geocoded);
            if (point.isEmpty()) {
                failures.add(failure(
                        row, lot == null && road == null ? "주소가 없습니다." : "주소의 좌표를 찾지 못했습니다."));
                continue;
            }
            incoming.put(
                    merchantNo,
                    new Store(
                            name,
                            road,
                            lot,
                            point.get().lat(),
                            point.get().lng(),
                            null,
                            category(row.industryName()),
                            currencyType,
                            BizStatus.OPEN,
                            StoreSource.IMPORTED,
                            merchantNo));
        }

        int alreadySkipped = skipped;
        return transactionTemplate.execute(status -> {
            Map<String, Store> existing = findExisting(currencyType, rows);
            int inserted = 0;
            int updated = 0;
            for (Map.Entry<String, Store> entry : incoming.entrySet()) {
                Store current = existing.get(entry.getKey());
                if (current == null) {
                    storeRepository.save(entry.getValue());
                    inserted++;
                } else {
                    // 원본에는 전화번호가 없으므로 관리자가 채워 둔 값은 유지한다.
                    entry.getValue().setPhone(current.getPhone());
                    current.updateFrom(entry.getValue());
                    updated++;
                }
            }
            List<Store> toDelete =
                    closed.stream().map(existing::get).filter(Objects::nonNull).toList();
            storeReferenceCleaner.release(toDelete.stream().map(Store::getId).toList());
            storeRepository.deleteAll(toDelete);
            return new RegionImportResponse(
                    currencyType.getId(),
                    inserted,
                    updated,
                    toDelete.size(),
                    alreadySkipped + closed.size() - toDelete.size(),
                    failures);
        });
    }

    private CurrencyType currencyType(RegionImportRequest request) {
        if (request.currencyTypeId() != null) {
            return currencyTypeRepository
                    .findById(request.currencyTypeId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "존재하지 않는 지역화폐 종류입니다: " + request.currencyTypeId()));
        }
        if (trimToNull(request.regionName()) == null || trimToNull(request.currencyName()) == null) {
            throw new IllegalArgumentException("지역화폐를 선택하거나 지역명과 지역화폐명을 입력해 주세요.");
        }
        return currencyTypeResolver.resolve(request.regionName(), request.currencyName());
    }

    private Map<String, Store> findExisting(CurrencyType currencyType, Map<String, RegionMerchantRow> rows) {
        Map<String, Store> result = new HashMap<>();
        storeRepository
                .findBySourceAndCurrencyTypeIdAndExternalIdIn(StoreSource.IMPORTED, currencyType.getId(), rows.keySet())
                .forEach(store -> result.put(store.getExternalId(), store));
        return result;
    }

    /** 원본 좌표 → 주소가 그대로인 기존 좌표 → 지번주소 지오코딩 → 도로명주소 지오코딩 순으로 찾는다. */
    private Optional<NaverGeocodingClient.GeoPoint> locate(
            RegionMerchantRow row,
            String lot,
            String road,
            Store current,
            Map<String, NaverGeocodingClient.GeoPoint> geocoded) {
        if (row.lat() != null && row.lng() != null && row.lat() != 0 && row.lng() != 0) {
            return Optional.of(new NaverGeocodingClient.GeoPoint(row.lat(), row.lng()));
        }
        if (current != null
                && (lot != null || road != null)
                && Objects.equals(current.getJibunAddress(), lot)
                && Objects.equals(current.getRoadAddress(), road)) {
            return Optional.of(new NaverGeocodingClient.GeoPoint(current.getLat(), current.getLng()));
        }
        return geocode(lot, geocoded).or(() -> geocode(road, geocoded));
    }

    private Optional<NaverGeocodingClient.GeoPoint> geocode(
            String address, Map<String, NaverGeocodingClient.GeoPoint> geocoded) {
        if (address == null) {
            return Optional.empty();
        }
        NaverGeocodingClient.GeoPoint cached = geocoded.get(address);
        if (cached != null) {
            return Optional.of(cached);
        }
        try {
            Optional<NaverGeocodingClient.GeoPoint> point = geocodingClient.geocode(address);
            point.ifPresent(p -> geocoded.put(address, p));
            return point;
        } catch (HttpClientErrorException.BadRequest e) {
            log.warn("지오코딩할 수 없는 주소: {}", address, e);
            return Optional.empty();
        } catch (RestClientException e) {
            // 키 오류·한도 초과·장애는 주소 문제가 아니므로, 실패 목록으로 흘려보내지 않고 가져오기를 멈춘다.
            log.error("지오코딩 API 호출 실패", e);
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "네이버 지오코딩 API 호출에 실패했습니다. API 키와 사용 한도를 확인해 주세요. (" + e.getMessage() + ")");
        }
    }

    private static RegionImportResponse.Failure failure(RegionMerchantRow row, String reason) {
        String address = trimToNull(row.lotAddress()) != null ? row.lotAddress() : row.roadAddress();
        return new RegionImportResponse.Failure(row.merchantNo(), row.name(), address, reason);
    }

    private static String category(String industryName) {
        String value = trimToNull(industryName);
        if (value == null) {
            return null;
        }
        Matcher matcher = CODED_INDUSTRY.matcher(value);
        return truncate(matcher.matches() ? trimToNull(matcher.group(1)) : value, 100);
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
