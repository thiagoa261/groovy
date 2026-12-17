package com.thiagoaio.api.similarity

import com.thiagoaio.api.similarity.dto.SimilarityDto
import jakarta.validation.Valid
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping('/similarity')
class SimilarityController {

    @Autowired
    private SimilarityService similarityService

    @PostMapping()
    public createJob(@RequestAttribute('userId') UUID userId, @Valid @RequestBody SimilarityDto body) {
        return similarityService.createJob(userId, body)
    }

    @GetMapping()
    public listJobs(
            @RequestAttribute('userId') UUID userId,
            @RequestParam(name = 'page', defaultValue = '0') int page,
            @RequestParam(name = 'size', defaultValue = '20') int size,
            @RequestParam(name = 'userId', required = false) UUID filterUserId
    ) {
        return similarityService.listJobs(userId, page, size, filterUserId)
    }

    @GetMapping('/{id}')
    public getJob(@RequestAttribute('userId') UUID userId, @PathVariable('id') UUID id) {
        return similarityService.getJob(userId, id)
    }
}
