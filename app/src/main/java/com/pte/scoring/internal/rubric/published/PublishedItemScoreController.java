package com.pte.scoring.internal.rubric.published;

import com.pte.scoring.internal.constant.RubricConstants;
import com.pte.shared.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Public: both paths are on the security filter's public list. Only the version in force is readable here, never a
 * draft or a past version.
 */
@RestController
@RequestMapping(RubricConstants.RUBRIC_API_PATH + "/active")
public class PublishedItemScoreController {

    private final PublishedItemScoreService service;

    public PublishedItemScoreController(PublishedItemScoreService service) {
        this.service = service;
    }

    @GetMapping("/item-rules")
    public ApiResponse<List<PublishedItemRule>> rules() {
        return ApiResponse.success(service.rules());
    }

    @PostMapping("/item-scores")
    public ApiResponse<List<PublishedItemScore>> score(@Valid @RequestBody PublishedItemScoreRequest request) {
        return ApiResponse.success(service.score(request));
    }
}
