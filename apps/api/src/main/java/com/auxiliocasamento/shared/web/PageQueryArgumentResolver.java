package com.auxiliocasamento.shared.web;

import com.auxiliocasamento.shared.api.PageQuery;
import com.auxiliocasamento.shared.api.PageSort;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Preenche parâmetros {@link PageQuery} anotados com {@link PageSort} a partir de
 * {@code page}, {@code size} e {@code sort} da query (spec {@code api.md} §4).
 *
 * <p>Lê os valores crus de {@code sort}: o binding padrão do Spring separaria
 * {@code sort=title,asc} em dois itens.
 */
public class PageQueryArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return PageQuery.class.equals(parameter.getParameterType())
                && parameter.hasParameterAnnotation(PageSort.class);
    }

    @Override
    public PageQuery resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                     NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        PageSort spec = parameter.getParameterAnnotation(PageSort.class);
        String[] sorts = webRequest.getParameterValues("sort");
        return PageQuery.parse(
                webRequest.getParameter("page"),
                webRequest.getParameter("size"),
                sorts == null ? List.of() : Arrays.asList(sorts),
                Set.of(spec.fields()),
                spec.defaultSort());
    }
}
