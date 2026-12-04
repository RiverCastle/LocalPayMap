package com.localpaymap.dto;

import com.localpaymap.domain.Hotplace;

public record HotplaceResponse(Long id, String name, double lat, double lng, int displayOrder, boolean active) {

    public static HotplaceResponse from(Hotplace hotplace) {
        return new HotplaceResponse(
                hotplace.getId(),
                hotplace.getName(),
                hotplace.getLat(),
                hotplace.getLng(),
                hotplace.getDisplayOrder(),
                hotplace.isActive());
    }
}
