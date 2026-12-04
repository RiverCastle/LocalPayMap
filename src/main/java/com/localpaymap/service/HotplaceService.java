package com.localpaymap.service;

import com.localpaymap.controller.api.ApiException;
import com.localpaymap.domain.Hotplace;
import com.localpaymap.dto.HotplaceRequest;
import com.localpaymap.dto.HotplaceResponse;
import com.localpaymap.repository.HotplaceRepository;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class HotplaceService {

    private final HotplaceRepository repository;

    public HotplaceService(HotplaceRepository repository) {
        this.repository = repository;
    }

    /** 지도 화면용: 노출 중인 것만. */
    public List<HotplaceResponse> listActive() {
        return repository.findByActiveTrueOrderByDisplayOrderAscNameAsc().stream()
                .map(HotplaceResponse::from)
                .toList();
    }

    /** 관리자용: 숨긴 것도 포함. */
    public List<HotplaceResponse> listAll() {
        return repository.findAllByOrderByDisplayOrderAscNameAsc().stream()
                .map(HotplaceResponse::from)
                .toList();
    }

    @Transactional
    public HotplaceResponse create(HotplaceRequest request) {
        return save(new Hotplace(
                request.name().strip(), request.lat(), request.lng(), orderOf(request), activeOf(request)));
    }

    @Transactional
    public HotplaceResponse update(Long id, HotplaceRequest request) {
        Hotplace hotplace = find(id);
        hotplace.setName(request.name().strip());
        hotplace.setLat(request.lat());
        hotplace.setLng(request.lng());
        hotplace.setDisplayOrder(orderOf(request));
        hotplace.setActive(activeOf(request));
        return save(hotplace);
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(find(id));
    }

    private Hotplace find(Long id) {
        return repository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "없는 핫플레이스입니다."));
    }

    private HotplaceResponse save(Hotplace hotplace) {
        try {
            return HotplaceResponse.from(repository.saveAndFlush(hotplace));
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(HttpStatus.CONFLICT, "이미 같은 이름의 핫플레이스가 있습니다.");
        }
    }

    private static int orderOf(HotplaceRequest request) {
        return request.displayOrder() == null ? 0 : request.displayOrder();
    }

    private static boolean activeOf(HotplaceRequest request) {
        return request.active() == null || request.active();
    }
}
