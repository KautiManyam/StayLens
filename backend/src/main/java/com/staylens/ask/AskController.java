package com.staylens.ask;

import com.staylens.ask.AskApi.AskRequest;
import com.staylens.ask.AskApi.AskResponse;
import com.staylens.ask.AskApi.CompareRequest;
import com.staylens.ask.AskApi.CompareResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class AskController {

    private final AskService ask;
    private final CompareService compare;

    public AskController(AskService ask, CompareService compare) {
        this.ask = ask;
        this.compare = compare;
    }

    @PostMapping("/listings/{id}/ask")
    public AskResponse ask(@PathVariable long id, @Valid @RequestBody AskRequest request) {
        return ask.ask(id, request.question());
    }

    @PostMapping("/compare")
    public CompareResponse compare(@Valid @RequestBody CompareRequest request) {
        return compare.compare(request.listingIds(), request.question());
    }
}
