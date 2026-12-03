package com.localpaymap.dto;

import java.util.List;

/**
 * 자동 가져오기 작업의 현재 상태. nextPage는 아직 끝내지 못한 첫 페이지라서, 중단·실패 후 여기서부터 이어서 하면 된다.
 * failures는 처음 일부만 담고, 전체 건수는 failureCount에 있다.
 */
public record GyeonggiImportStatus(
        State state,
        String sigunName,
        Long currencyTypeId,
        int nextPage,
        int totalPages,
        int totalCount,
        int processed,
        int inserted,
        int updated,
        int removed,
        int skipped,
        int failureCount,
        List<RegionImportResponse.Failure> failures,
        String message) {

    public enum State {
        IDLE,
        RUNNING,
        COMPLETED,
        STOPPED,
        FAILED
    }
}
