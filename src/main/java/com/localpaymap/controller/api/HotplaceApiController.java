package com.localpaymap.controller.api;

import com.localpaymap.dto.HotplaceResponse;
import com.localpaymap.service.HotplaceService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/hotplaces")
public class HotplaceApiController {

    private final HotplaceService hotplaceService;

    public HotplaceApiController(HotplaceService hotplaceService) {
        this.hotplaceService = hotplaceService;
    }

    @GetMapping
    public List<HotplaceResponse> list() {
        return hotplaceService.listActive();
    }
}
