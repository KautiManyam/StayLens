package com.staylens.ask;

import com.staylens.ask.AskApi.AskResponse;
import com.staylens.ask.AskApi.CompareResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Runs one strictly listing-scoped ask per listing, in parallel on virtual threads. */
@Service
public class CompareService {

    private final AskService ask;

    public CompareService(AskService ask) {
        this.ask = ask;
    }

    public CompareResponse compare(List<Long> listingIds, String question) {
        long start = System.nanoTime();
        List<Long> ids = listingIds.stream().distinct().toList();
        if (ids.size() < 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Compare needs 2 or 3 distinct listings");
        }
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<AskResponse>> futures = ids.stream()
                    .map(id -> pool.submit(() -> ask.ask(id, question)))
                    .toList();
            List<AskResponse> results = futures.stream().map(CompareService::join).toList();
            return new CompareResponse(question.strip(), results, (System.nanoTime() - start) / 1_000_000);
        }
    }

    private static AskResponse join(Future<AskResponse> f) {
        try {
            return f.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException re) throw re;
            throw new IllegalStateException(e.getCause());
        }
    }
}
