package io.lume.framework.core;

import com.baomidou.mybatisplus.core.metadata.IPage;

import java.util.List;
import java.util.function.Function;

/**
 * Standard paginated payload returned inside {@link ApiResponse}.
 */
public record PageResult<T>(
    List<T> items,
    long total,
    long page,
    long pageSize
) {

    public static <T> PageResult<T> of(List<T> items, long total, long page, long pageSize) {
        return new PageResult<>(items, total, page, pageSize);
    }

    public static <E, T> PageResult<T> from(IPage<E> page, Function<E, T> mapper) {
        List<T> mapped = page.getRecords().stream().map(mapper).toList();
        return new PageResult<>(mapped, page.getTotal(), page.getCurrent(), page.getSize());
    }
}
