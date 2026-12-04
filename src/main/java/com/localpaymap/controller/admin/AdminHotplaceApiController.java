package com.localpaymap.controller.admin;

import com.localpaymap.dto.HotplaceRequest;
import com.localpaymap.dto.HotplaceResponse;
import com.localpaymap.service.HotplaceService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/api/hotplaces")
public class AdminHotplaceApiController {

    private final HotplaceService hotplaceService;

    public AdminHotplaceApiController(HotplaceService hotplaceService) {
        this.hotplaceService = hotplaceService;
    }

    @GetMapping
    public List<HotplaceResponse> list() {
        return hotplaceService.listAll();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public HotplaceResponse create(@Valid @RequestBody HotplaceRequest request) {
        return hotplaceService.create(request);
    }

    @PutMapping("/{id}")
    public HotplaceResponse update(@PathVariable Long id, @Valid @RequestBody HotplaceRequest request) {
        return hotplaceService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        hotplaceService.delete(id);
    }
}
