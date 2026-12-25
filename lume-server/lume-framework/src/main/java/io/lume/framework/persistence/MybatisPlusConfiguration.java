package io.lume.framework.persistence;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import io.lume.framework.security.SecurityContext;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.OffsetDateTime;

/**
 * MyBatis-Plus pagination (PostgreSQL) and audit column auto-fill configuration.
 */
@Configuration
public class MybatisPlusConfiguration {

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.POSTGRE_SQL);
        pagination.setMaxLimit(500L);
        interceptor.addInnerInterceptor(pagination);
        return interceptor;
    }

    @Bean
    public MetaObjectHandler auditMetaObjectHandler() {
        return new MetaObjectHandler() {
            @Override
            public void insertFill(MetaObject metaObject) {
                OffsetDateTime now = OffsetDateTime.now();
                Long operatorId = SecurityContext.currentUserId();
                strictInsertFill(metaObject, "createdAt", OffsetDateTime.class, now);
                strictInsertFill(metaObject, "updatedAt", OffsetDateTime.class, now);
                if (operatorId != null) {
                    strictInsertFill(metaObject, "createdBy", Long.class, operatorId);
                    strictInsertFill(metaObject, "updatedBy", Long.class, operatorId);
                }
            }

            @Override
            public void updateFill(MetaObject metaObject) {
                setFieldValByName("updatedAt", OffsetDateTime.now(), metaObject);
                Long operatorId = SecurityContext.currentUserId();
                if (operatorId != null) {
                    setFieldValByName("updatedBy", operatorId, metaObject);
                }
            }
        };
    }
}
