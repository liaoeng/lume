package io.lume.framework.core;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

/**
 * Standard pagination parameters with safe bounds.
 */
public record PageQuery(
    Integer page,
    Integer pageSize
) {

    public static final int DEFAULT_PAGE = 1;
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    public int resolvedPage() {
        return (page == null || page < 1) ? DEFAULT_PAGE : page;
    }

    public int resolvedPageSize() {
        if (pageSize == null || pageSize < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }

    public <T> Page<T> toMybatisPage() {
        return Page.of(resolvedPage(), resolvedPageSize());
    }
}
