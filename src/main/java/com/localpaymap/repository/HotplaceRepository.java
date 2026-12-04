package com.localpaymap.repository;

import com.localpaymap.domain.Hotplace;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HotplaceRepository extends JpaRepository<Hotplace, Long> {

    List<Hotplace> findAllByOrderByDisplayOrderAscNameAsc();

    List<Hotplace> findByActiveTrueOrderByDisplayOrderAscNameAsc();
}
