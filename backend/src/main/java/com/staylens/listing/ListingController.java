package com.staylens.listing;

import com.staylens.listing.ListingApi.FilterOptions;
import com.staylens.listing.ListingApi.ListingDetail;
import com.staylens.listing.ListingRepository.ListingRow;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class ListingController {

    private final ListingRepository listings;

    public ListingController(ListingRepository listings) {
        this.listings = listings;
    }

    @GetMapping("/listings/{id}")
    public ListingDetail listing(@PathVariable long id) {
        ListingRow l = listings.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Listing " + id + " not found"));
        return new ListingDetail(l.id(), l.name(), l.description(), l.neighbourhood(), l.roomType(),
                l.priceCents(), l.accommodates(), l.bedrooms(), l.rating(), l.reviewCount(),
                l.latitude(), l.longitude(), l.pictureUrl(), l.amenities(), listings.reviews(id));
    }

    @GetMapping("/filters")
    public FilterOptions filters() {
        return new FilterOptions(listings.neighbourhoods(), listings.roomTypes(), listings.maxPriceCents());
    }
}
