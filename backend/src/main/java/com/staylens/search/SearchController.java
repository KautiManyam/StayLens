package com.staylens.search;

import com.staylens.search.SearchApi.SearchRequest;
import com.staylens.search.SearchApi.SearchResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class SearchController {

    private final HybridSearchService search;

    public SearchController(HybridSearchService search) {
        this.search = search;
    }

    @PostMapping("/search")
    public SearchResponse search(@Valid @RequestBody SearchRequest request) {
        return search.search(request);
    }
}
