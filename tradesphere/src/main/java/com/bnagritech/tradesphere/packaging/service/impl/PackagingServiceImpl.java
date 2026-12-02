package com.bnagritech.tradesphere.packaging.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.packaging.dto.PackagingRequest;
import com.bnagritech.tradesphere.packaging.dto.PackagingResponse;
import com.bnagritech.tradesphere.packaging.model.Packaging;
import com.bnagritech.tradesphere.packaging.repository.PackagingRepository;
import com.bnagritech.tradesphere.packaging.service.PackagingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PackagingServiceImpl implements PackagingService {

    private final PackagingRepository packagingRepository;

    @Override
    public PackagingResponse createPackaging(PackagingRequest request, User actor) {
        String name = requireName(request.getName());
        if (packagingRepository.existsByNameIgnoreCase(name)) {
            throw conflict("Packaging name already exists: " + name);
        }

        Instant now = Instant.now();
        Packaging packaging = Packaging.builder()
                .name(name)
                .createdAt(now)
                .updatedAt(now)
                .createdBy(actor.getUsername())
                .updatedBy(actor.getUsername())
                .build();

        return toResponse(packagingRepository.save(packaging));
    }

    @Override
    public List<PackagingResponse> getPackagings() {
        return packagingRepository.findAll().stream()
                .sorted(Comparator.comparing(Packaging::getName, String.CASE_INSENSITIVE_ORDER))
                .map(this::toResponse)
                .toList();
    }

    @Override
    public PackagingResponse getPackagingById(String id) {
        return toResponse(load(id));
    }

    @Override
    public PackagingResponse updatePackaging(String id, PackagingRequest request, User actor) {
        Packaging packaging = load(id);

        String name = requireName(request.getName());
        if (!name.equalsIgnoreCase(packaging.getName())
                && packagingRepository.existsByNameIgnoreCaseAndIdNot(name, packaging.getId())) {
            throw conflict("Packaging name already exists: " + name);
        }

        packaging.setName(name);
        packaging.setUpdatedAt(Instant.now());
        packaging.setUpdatedBy(actor.getUsername());

        return toResponse(packagingRepository.save(packaging));
    }

    @Override
    public void deletePackaging(String id) {
        packagingRepository.delete(load(id));
    }

    private Packaging load(String id) {
        return packagingRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Packaging not found: " + id));
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "name is required");
        }
        return name.trim();
    }

    private PackagingResponse toResponse(Packaging packaging) {
        return PackagingResponse.builder()
                .id(packaging.getId())
                .name(packaging.getName())
                .createdAt(packaging.getCreatedAt())
                .updatedAt(packaging.getUpdatedAt())
                .createdBy(packaging.getCreatedBy())
                .updatedBy(packaging.getUpdatedBy())
                .build();
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
