package com.securebank.api.common;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/**
 * Gün 11: sayfa yanıtı. Spring Data'nın {@code PageImpl}'i doğrudan JSON'a yazılmaz: iç yapısı (pageable, sort,
 * numberOfElements...) sürümler arasında değişebilir ve Spring Data bunu kararlı bir sözleşme olarak garanti etmiyor
 * (serileştirirken uyarı basar). Kendi DTO'muz = kararlı sözleşme (önyüz: {@code TransactionPageSchema}).
 */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <S, T> PageResponse<T> from(Page<S> page, Function<S, T> mapper) {
        return new PageResponse<>(page.getContent().stream().map(mapper).toList(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
