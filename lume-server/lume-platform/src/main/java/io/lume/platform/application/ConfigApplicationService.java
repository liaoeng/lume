package io.lume.platform.application;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.lume.framework.core.BizException;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.framework.core.RuntimeConfigProvider;
import io.lume.platform.api.PlatformErrorCode;
import io.lume.platform.infrastructure.persistence.mapper.ConfigMapper;
import io.lume.platform.infrastructure.persistence.po.ConfigPO;
import io.lume.platform.web.dto.PlatformDtos.ConfigResponse;
import io.lume.platform.web.dto.PlatformDtos.UpsertConfigRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Runtime key-value configuration service implementing the cross-module {@link RuntimeConfigProvider} port.
 */
@Service
@RequiredArgsConstructor
public class ConfigApplicationService implements RuntimeConfigProvider {

    private final ConfigMapper configMapper;

    @Override
    public Optional<String> findValue(String key) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        ConfigPO po = configMapper.selectOne(new LambdaQueryWrapper<ConfigPO>().eq(ConfigPO::getConfigKey, key));
        return Optional.ofNullable(po).map(ConfigPO::getConfigValue);
    }

    public PageResult<ConfigResponse> page(PageQuery pageQuery, String keyword) {
        LambdaQueryWrapper<ConfigPO> wrapper = new LambdaQueryWrapper<ConfigPO>()
            .and(keyword != null && !keyword.isBlank(), w -> w
                .like(ConfigPO::getConfigKey, keyword)
                .or().like(ConfigPO::getName, keyword))
            .orderByDesc(ConfigPO::getUpdatedAt, ConfigPO::getId);

        var page = configMapper.selectPage(pageQuery.toMybatisPage(), wrapper);
        return PageResult.from(page, ConfigApplicationService::toResponse);
    }

    public ConfigResponse getByKey(String key) {
        ConfigPO po = configMapper.selectOne(new LambdaQueryWrapper<ConfigPO>()
            .eq(ConfigPO::getConfigKey, key));
        if (po == null) {
            throw new BizException(PlatformErrorCode.CONFIG_NOT_FOUND);
        }
        return toResponse(po);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(UpsertConfigRequest req) {
        String key = req.configKey().trim();
        Long exists = configMapper.selectCount(new LambdaQueryWrapper<ConfigPO>().eq(ConfigPO::getConfigKey, key));
        if (exists != null && exists > 0) {
            throw new BizException(PlatformErrorCode.CONFIG_KEY_EXISTS);
        }

        ConfigPO po = new ConfigPO();
        po.setConfigKey(key);
        po.setConfigValue(req.configValue());
        po.setName(req.name().trim());
        po.setBuiltIn(Boolean.TRUE.equals(req.builtIn()));
        po.setDescription(trimToNull(req.description()));
        configMapper.insert(po);
        return po.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, UpsertConfigRequest req) {
        ConfigPO existing = configMapper.selectById(id);
        if (existing == null) {
            throw new BizException(PlatformErrorCode.CONFIG_NOT_FOUND);
        }
        String newKey = req.configKey().trim();
        if (!newKey.equals(existing.getConfigKey())) {
            if (Boolean.TRUE.equals(existing.getBuiltIn())) {
                throw new BizException(PlatformErrorCode.CONFIG_BUILT_IN_PROTECTED);
            }
            Long exists = configMapper.selectCount(new LambdaQueryWrapper<ConfigPO>()
                .eq(ConfigPO::getConfigKey, newKey)
                .ne(ConfigPO::getId, id));
            if (exists != null && exists > 0) {
                throw new BizException(PlatformErrorCode.CONFIG_KEY_EXISTS);
            }
            existing.setConfigKey(newKey);
        }
        existing.setConfigValue(req.configValue());
        existing.setName(req.name().trim());
        existing.setDescription(trimToNull(req.description()));
        configMapper.updateById(existing);
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        ConfigPO existing = configMapper.selectById(id);
        if (existing == null) {
            throw new BizException(PlatformErrorCode.CONFIG_NOT_FOUND);
        }
        if (Boolean.TRUE.equals(existing.getBuiltIn())) {
            throw new BizException(PlatformErrorCode.CONFIG_BUILT_IN_PROTECTED);
        }
        configMapper.deleteById(id);
    }

    private static ConfigResponse toResponse(ConfigPO po) {
        return new ConfigResponse(
            po.getId(),
            po.getConfigKey(),
            po.getConfigValue(),
            po.getName(),
            Boolean.TRUE.equals(po.getBuiltIn()),
            po.getDescription(),
            po.getUpdatedAt()
        );
    }
}
