package com.localpaymap.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.localpaymap.domain.Hotplace;
import com.localpaymap.repository.HotplaceRepository;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class HotplaceApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired HotplaceRepository repository;

    @BeforeEach
    void clear() {
        repository.deleteAll();
    }

    private static MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder builder) {
        return builder.with(user("admin").roles("ADMIN")).with(csrf());
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder, String body) {
        return asAdmin(builder).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    void publicListShowsOnlyActiveInDisplayOrderThenName() throws Exception {
        repository.save(new Hotplace("홍대", 37.55, 126.92, 2, true));
        repository.save(new Hotplace("연남", 37.56, 126.92, 1, true));
        repository.save(new Hotplace("성수", 37.54, 127.05, 1, true));
        repository.save(new Hotplace("숨김", 37.5, 127.0, 0, false));

        mockMvc.perform(get("/api/hotplaces"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", Matchers.contains("성수", "연남", "홍대")));
        mockMvc.perform(asAdmin(get("/admin/api/hotplaces")))
                .andExpect(jsonPath("$.length()").value(4));
    }

    @Test
    void adminCanCreateUpdateAndDelete() throws Exception {
        mockMvc.perform(json(post("/admin/api/hotplaces"), "{\"name\":\" 성수 \",\"lat\":37.54,\"lng\":127.05}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("성수"))
                .andExpect(jsonPath("$.displayOrder").value(0))
                .andExpect(jsonPath("$.active").value(true));
        Long id = repository.findAll().get(0).getId();

        mockMvc.perform(json(
                        put("/admin/api/hotplaces/" + id),
                        "{\"name\":\"성수동\",\"lat\":37.5,\"lng\":127.0,\"displayOrder\":3,\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("성수동"))
                .andExpect(jsonPath("$.displayOrder").value(3));
        mockMvc.perform(get("/api/hotplaces")).andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(asAdmin(delete("/admin/api/hotplaces/" + id))).andExpect(status().isNoContent());
        mockMvc.perform(asAdmin(delete("/admin/api/hotplaces/" + id))).andExpect(status().isNotFound());
    }

    @Test
    void invalidAndDuplicateInputIsRejected() throws Exception {
        repository.save(new Hotplace("성수", 37.54, 127.05, 0, true));

        for (String body : new String[] {
            "{\"name\":\" \",\"lat\":37,\"lng\":127}",
            "{\"name\":\"a\",\"lng\":127}",
            "{\"name\":\"a\",\"lat\":91,\"lng\":127}",
            "{\"name\":\"a\",\"lat\":37,\"lng\":181}"
        }) {
            mockMvc.perform(json(post("/admin/api/hotplaces"), body)).andExpect(status().isBadRequest());
        }
        mockMvc.perform(json(post("/admin/api/hotplaces"), "{\"name\":\"성수\",\"lat\":37,\"lng\":127}"))
                .andExpect(status().isConflict());
    }

    @Test
    void adminApiIsNotOpenToAnonymousUsers() throws Exception {
        mockMvc.perform(post("/admin/api/hotplaces")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"a\",\"lat\":37,\"lng\":127}"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/admin/hotplaces")).andExpect(status().is3xxRedirection());
        org.assertj.core.api.Assertions.assertThat(repository.count()).isZero();
    }

    @Test
    void pagesRender() throws Exception {
        mockMvc.perform(asAdmin(get("/admin/hotplaces")))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("admin-hotplaces.js")));
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("hotplaces.js")));
    }
}
