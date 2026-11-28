package com.gestionesteticaintegral.clients.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.gestionesteticaintegral.clients.dto.BookingClient;
import com.gestionesteticaintegral.clients.service.BookingClientService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/staff/booking-clients")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('MANAGE_AGENDA')")
@RequiredArgsConstructor
public class StaffBookingClientController {
    private final BookingClientService clients;

    @GetMapping
    public List<BookingClient> search(@RequestParam String query) {
        return clients.search(query);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookingClient create(@Valid @RequestBody BookingClient.NewClient request) {
        return clients.create(request);
    }
}
