package com.auxiliocasamento.shared.api;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Parâmetros de paginação já validados (spec {@code api.md} §4; {@code shared.md} §3).
 *
 * <p>Os controllers recebem este tipo anotado com {@link PageSort}; o
 * {@code PageQueryArgumentResolver} lê {@code page}, {@code size} e {@code sort}
 * da query e chama {@link #parse}. Não se usa o {@code Pageable} do Spring Data
 * diretamente porque ele corrige valores inválidos em silêncio.
 *
 * <p>A ordenação sempre termina com {@code id} crescente, para a paginação ser
 * estável entre páginas. Valores nulos ficam no fim nas duas direções pela
 * configuração {@code hibernate.order_by.default_null_ordering} do
 * {@code application.yml}: o Spring Data ignora {@code Sort.Order#nullsLast}
 * em consultas JPQL.
 */
public record PageQuery(int page, int size, Sort sort) {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    public Pageable toPageable() {
        return PageRequest.of(page, size, sort);
    }

    /**
     * Valida os valores crus da query.
     *
     * @param rawPage    {@code page} ou {@code null} se ausente
     * @param rawSize    {@code size} ou {@code null} se ausente
     * @param rawSorts   ocorrências de {@code sort} ({@code campo} ou {@code campo,direção}); vazio se ausente
     * @param sortFields campos aceitos pelo recurso
     * @param defaultSort ordenação padrão no mesmo formato de {@code sort}
     * @throws MalformedRequestException     valor inválido (400 {@code MALFORMED_REQUEST})
     * @throws MaxPageSizeExceededException  {@code size} acima de {@link #MAX_SIZE}
     */
    public static PageQuery parse(String rawPage, String rawSize, List<String> rawSorts,
                                  Set<String> sortFields, String defaultSort) {
        int page = parseInt("page", rawPage, DEFAULT_PAGE);
        if (page < 0) {
            throw new MalformedRequestException("page deve ser maior ou igual a 0");
        }
        int size = parseInt("size", rawSize, DEFAULT_SIZE);
        if (size < 1) {
            throw new MalformedRequestException("size deve ser maior ou igual a 1");
        }
        if (size > MAX_SIZE) {
            throw new MaxPageSizeExceededException();
        }

        List<String> sorts = rawSorts == null || rawSorts.isEmpty() ? List.of(defaultSort) : rawSorts;
        List<Sort.Order> orders = new ArrayList<>();
        for (String raw : sorts) {
            orders.add(parseOrder(raw, sortFields));
        }
        if (orders.stream().noneMatch(o -> o.getProperty().equals("id"))) {
            orders.add(Sort.Order.asc("id"));
        }
        return new PageQuery(page, size, Sort.by(orders));
    }

    private static int parseInt(String name, String raw, int defaultValue) {
        if (raw == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new MalformedRequestException(name + " deve ser um número inteiro");
        }
    }

    private static Sort.Order parseOrder(String raw, Set<String> sortFields) {
        String[] parts = raw == null ? new String[0] : raw.split(",", -1);
        if (parts.length < 1 || parts.length > 2 || !sortFields.contains(parts[0])) {
            throw new MalformedRequestException("sort aceita os campos " + String.join(", ", sortFields.stream().sorted().toList()));
        }
        Sort.Direction direction;
        if (parts.length == 1 || parts[1].equals("asc")) {
            direction = Sort.Direction.ASC;
        } else if (parts[1].equals("desc")) {
            direction = Sort.Direction.DESC;
        } else {
            throw new MalformedRequestException("A direção de sort deve ser asc ou desc");
        }
        return new Sort.Order(direction, parts[0]);
    }
}
