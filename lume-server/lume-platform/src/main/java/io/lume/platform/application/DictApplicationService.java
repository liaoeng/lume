package io.lume.platform.application;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.platform.api.PlatformErrorCode;
import io.lume.platform.infrastructure.persistence.mapper.DictItemMapper;
import io.lume.platform.infrastructure.persistence.mapper.DictTypeMapper;
import io.lume.platform.infrastructure.persistence.po.DictItemPO;
import io.lume.platform.infrastructure.persistence.po.DictTypePO;
import io.lume.platform.web.dto.PlatformDtos.DictItemResponse;
import io.lume.platform.web.dto.PlatformDtos.DictTypeResponse;
import io.lume.platform.web.dto.PlatformDtos.UpsertDictItemRequest;
import io.lume.platform.web.dto.PlatformDtos.UpsertDictTypeRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Dictionary type and semantic-tone item management service.
 */
@Service
@RequiredArgsConstructor
public class DictApplicationService {

    private static final String DEFAULT_STATUS = "ACTIVE";

    private final DictTypeMapper dictTypeMapper;
    private final DictItemMapper dictItemMapper;

    public PageResult<DictTypeResponse> pageTypes(PageQuery pageQuery, String keyword, String status) {
        LambdaQueryWrapper<DictTypePO> wrapper = new LambdaQueryWrapper<DictTypePO>()
            .eq(status != null && !status.isBlank(), DictTypePO::getStatus, status)
            .and(keyword != null && !keyword.isBlank(), w -> w
                .like(DictTypePO::getCode, keyword)
                .or().like(DictTypePO::getName, keyword))
            .orderByAsc(DictTypePO::getId);

        var page = dictTypeMapper.selectPage(pageQuery.toMybatisPage(), wrapper);
        return PageResult.from(page, DictApplicationService::toTypeResponse);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createType(UpsertDictTypeRequest req) {
        String code = req.code().trim();
        Long exists = dictTypeMapper.selectCount(new LambdaQueryWrapper<DictTypePO>().eq(DictTypePO::getCode, code));
        if (exists != null && exists > 0) {
            throw new BizException(PlatformErrorCode.DICT_TYPE_CODE_EXISTS);
        }
        DictTypePO po = new DictTypePO();
        po.setCode(code);
        po.setName(req.name().trim());
        po.setStatus(req.status() == null || req.status().isBlank() ? DEFAULT_STATUS : req.status());
        po.setDescription(trimToNull(req.description()));
        dictTypeMapper.insert(po);
        return po.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateType(Long id, UpsertDictTypeRequest req) {
        DictTypePO existing = dictTypeMapper.selectByIdForUpdate(id);
        if (existing == null) {
            throw new BizException(PlatformErrorCode.DICT_TYPE_NOT_FOUND);
        }
        String oldCode = existing.getCode();
        String newCode = req.code().trim();
        if (!newCode.equals(oldCode)) {
            Long exists = dictTypeMapper.selectCount(new LambdaQueryWrapper<DictTypePO>()
                .eq(DictTypePO::getCode, newCode)
                .ne(DictTypePO::getId, id));
            if (exists != null && exists > 0) {
                throw new BizException(PlatformErrorCode.DICT_TYPE_CODE_EXISTS);
            }
            existing.setCode(newCode);
            dictItemMapper.update(null, new LambdaUpdateWrapper<DictItemPO>()
                .eq(DictItemPO::getDictCode, oldCode)
                .set(DictItemPO::getDictCode, newCode));
        }
        existing.setName(req.name().trim());
        if (req.status() != null && !req.status().isBlank()) {
            existing.setStatus(req.status());
        }
        existing.setDescription(trimToNull(req.description()));
        dictTypeMapper.updateById(existing);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteType(Long id) {
        DictTypePO existing = dictTypeMapper.selectByIdForUpdate(id);
        if (existing == null) {
            throw new BizException(PlatformErrorCode.DICT_TYPE_NOT_FOUND);
        }
        dictItemMapper.delete(new LambdaQueryWrapper<DictItemPO>().eq(DictItemPO::getDictCode, existing.getCode()));
        dictTypeMapper.deleteById(id);
    }

    public List<DictItemResponse> listItemsByCode(String code) {
        return dictItemMapper.selectList(new LambdaQueryWrapper<DictItemPO>()
                .eq(DictItemPO::getDictCode, code)
                .orderByAsc(DictItemPO::getSortOrder, DictItemPO::getId))
            .stream()
            .map(DictApplicationService::toItemResponse)
            .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createItem(UpsertDictItemRequest req) {
        String dictCode = req.dictCode().trim();
        String value = req.value().trim();
        assertDictTypeExists(dictCode);
        assertDictItemValueUnique(dictCode, value, null);

        DictItemPO po = new DictItemPO();
        po.setDictCode(dictCode);
        po.setLabel(req.label().trim());
        po.setValue(value);
        po.setTone(trimToNull(req.tone()));
        po.setSortOrder(req.sortOrder() == null ? 0 : req.sortOrder());
        po.setStatus(req.status() == null || req.status().isBlank() ? DEFAULT_STATUS : req.status());
        dictItemMapper.insert(po);
        return po.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateItem(Long id, UpsertDictItemRequest req) {
        DictItemPO existing = dictItemMapper.selectById(id);
        if (existing == null) {
            throw new BizException(PlatformErrorCode.DICT_ITEM_NOT_FOUND);
        }
        String dictCode = req.dictCode().trim();
        String value = req.value().trim();
        assertDictTypeExists(dictCode);
        assertDictItemValueUnique(dictCode, value, id);

        existing.setDictCode(dictCode);
        existing.setLabel(req.label().trim());
        existing.setValue(value);
        existing.setTone(trimToNull(req.tone()));
        if (req.sortOrder() != null) {
            existing.setSortOrder(req.sortOrder());
        }
        if (req.status() != null && !req.status().isBlank()) {
            existing.setStatus(req.status());
        }
        dictItemMapper.updateById(existing);
    }

    private void assertDictTypeExists(String dictCode) {
        DictTypePO activeType = dictTypeMapper.selectActiveByCodeForShare(dictCode);
        if (activeType == null) {
            throw new BizException(PlatformErrorCode.DICT_TYPE_NOT_FOUND);
        }
    }

    private void assertDictItemValueUnique(String dictCode, String value, Long excludeId) {
        Long exists = dictItemMapper.selectCount(new LambdaQueryWrapper<DictItemPO>()
            .eq(DictItemPO::getDictCode, dictCode)
            .eq(DictItemPO::getValue, value)
            .ne(excludeId != null, DictItemPO::getId, excludeId));
        if (exists != null && exists > 0) {
            throw new BizException(CommonErrorCode.CONFLICT, "该字典下已存在相同键值: " + value);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteItem(Long id) {
        DictItemPO existing = dictItemMapper.selectById(id);
        if (existing == null) {
            throw new BizException(PlatformErrorCode.DICT_ITEM_NOT_FOUND);
        }
        dictItemMapper.deleteById(id);
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static DictTypeResponse toTypeResponse(DictTypePO po) {
        return new DictTypeResponse(
            po.getId(),
            po.getCode(),
            po.getName(),
            po.getStatus(),
            po.getDescription(),
            po.getCreatedAt()
        );
    }

    private static DictItemResponse toItemResponse(DictItemPO po) {
        return new DictItemResponse(
            po.getId(),
            po.getDictCode(),
            po.getLabel(),
            po.getValue(),
            po.getTone(),
            po.getSortOrder() == null ? 0 : po.getSortOrder(),
            po.getStatus()
        );
    }
}
