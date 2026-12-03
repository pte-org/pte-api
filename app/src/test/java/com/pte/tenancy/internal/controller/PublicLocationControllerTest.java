package com.pte.tenancy.internal.controller;

import com.pte.shared.exception.GlobalExceptionHandler;
import com.pte.tenancy.internal.dto.response.LocationOptionResponse;
import com.pte.tenancy.internal.exception.InvalidLocationSelectionException;
import com.pte.tenancy.internal.service.VietnamLocationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class PublicLocationControllerTest {

    @Mock
    private VietnamLocationService locationService;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new PublicLocationController(locationService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void listsProvincesWithoutAnyCaller() throws Exception {
        when(locationService.listProvinces())
                .thenReturn(List.of(new LocationOptionResponse("1", "Thành phố Hà Nội", "thành phố trung ương")));

        mvc.perform(get("/api/v1/public/locations/vietnam/provinces"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("1"))
                .andExpect(jsonPath("$.data[0].name").value("Thành phố Hà Nội"));
    }

    @Test
    void listsTheWardsOfAProvince() throws Exception {
        when(locationService.listWards("1"))
                .thenReturn(List.of(new LocationOptionResponse("4", "Phường Ba Đình", "phường")));

        mvc.perform(get("/api/v1/public/locations/vietnam/provinces/1/wards"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("4"));
    }

    @Test
    void anUnknownProvinceIsABadRequest() throws Exception {
        when(locationService.listWards("999")).thenThrow(new InvalidLocationSelectionException());

        mvc.perform(get("/api/v1/public/locations/vietnam/provinces/999/wards"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("LOCATION_SELECTION_INVALID"));
    }

    @Test
    void itOffersReadsOnly() {
        long writers = Arrays.stream(PublicLocationController.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(PostMapping.class)
                        || method.isAnnotationPresent(PutMapping.class)
                        || method.isAnnotationPresent(DeleteMapping.class)
                        || method.isAnnotationPresent(PatchMapping.class))
                .count();

        assertThat(writers).isZero();
    }
}
