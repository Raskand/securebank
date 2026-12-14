package com.securebank.api.common;

import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;

/**
 * Gün 11: istemcinin {@code page/size/sort}'u → {@link Pageable}, beyaz listeyle.
 * <ul>
 *   <li>{@code size} en fazla {@value #MAX_SIZE}: {@code size=1000000} ile tüm tabloyu tek istekte çekmek (DoS).</li>
 *   <li>Sıralama alanı beyaz listede: bilinmeyen alan Spring Data'da 500 ({@code PropertyReferenceException}) olurdu,
 *       ilişki yolları ({@code fromAccount.owner.passwordHash}) ise istenmeyen join'ler.</li>
 *   <li>İkincil sıralama her zaman {@code id}: aynı tarihli kayıtlar sayfalar arasında kaymasın ya da tekrar etmesin.</li>
 * </ul>
 */
public final class PageRequests {

    public static final int MAX_SIZE = 100;

    private PageRequests() {}

    public static Pageable of(int page, int size, String sort, Set<String> sortableFields) {
        if (page < 0 || size < 1 || size > MAX_SIZE) {
            throw invalid("page ≥ 0 ve 1 ≤ size ≤ " + MAX_SIZE + " olmalı.");
        }
        String[] parts = sort.split(",", 2);
        String field = parts[0].trim();
        if (!sortableFields.contains(field)) {
            throw invalid("Sıralanabilir alanlar: " + String.join(", ", sortableFields));
        }
        Sort.Direction direction;
        try {
            direction = parts.length < 2 ? Sort.Direction.ASC
                    : Sort.Direction.valueOf(parts[1].trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw invalid("Sıralama yönü asc ya da desc olmalı.");
        }
        return PageRequest.of(page, size, Sort.by(direction, field).and(Sort.by(Sort.Direction.ASC, "id")));
    }

    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE_REQUEST", message);
    }
}
