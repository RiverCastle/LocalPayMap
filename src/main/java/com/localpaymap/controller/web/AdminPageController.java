package com.localpaymap.controller.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/admin")
public class AdminPageController {

    private final String naverClientId;

    public AdminPageController(@Value("${naver.client-id:}") String naverClientId) {
        this.naverClientId = naverClientId;
    }

    @GetMapping("/login")
    public String login() {
        return "admin/login";
    }

    @GetMapping("/stores")
    public String stores() {
        return "admin/stores";
    }

    @GetMapping("/hotplaces")
    public String hotplaces(Model model) {
        model.addAttribute("naverClientId", naverClientId);
        return "admin/hotplaces";
    }

    @GetMapping("/stores/import-region")
    public String regionImport() {
        return "admin/region-import";
    }

    @GetMapping("/stores/duplicates")
    public String duplicateStores() {
        return "admin/duplicates";
    }
}
