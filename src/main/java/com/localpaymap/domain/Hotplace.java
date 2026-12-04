package com.localpaymap.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 지도에서 바로 이동할 수 있는 핫플레이스 지역. 관리자가 등록한다. */
@Entity
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "hotplace", uniqueConstraints = @UniqueConstraint(columnNames = "name"))
public class Hotplace {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false)
    private double lat;

    @Column(nullable = false)
    private double lng;

    /** 작을수록 목록 앞쪽에 나온다. */
    @Column(nullable = false)
    private int displayOrder;

    /** false면 지도 화면 목록에서 숨긴다. */
    @Column(nullable = false)
    private boolean active;

    public Hotplace(String name, double lat, double lng, int displayOrder, boolean active) {
        this.name = name;
        this.lat = lat;
        this.lng = lng;
        this.displayOrder = displayOrder;
        this.active = active;
    }
}
