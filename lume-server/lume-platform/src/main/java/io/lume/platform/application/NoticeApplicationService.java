package io.lume.platform.application;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import io.lume.framework.core.BizException;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.platform.api.PlatformErrorCode;
import io.lume.platform.infrastructure.persistence.mapper.NoticeMapper;
import io.lume.platform.infrastructure.persistence.po.NoticePO;
import io.lume.platform.web.dto.PlatformDtos.NoticeResponse;
import io.lume.platform.web.dto.PlatformDtos.UpsertNoticeRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Platform announcement service with automatic in-app message and SSE broadcast upon publication.
 */
@Service
@RequiredArgsConstructor
public class NoticeApplicationService {

    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final String DEFAULT_CATEGORY = "ANNOUNCEMENT";
    private static final String NOTICE_ORDER_SQL = "ORDER BY pinned DESC, published_at DESC NULLS LAST, created_at DESC";

    private final NoticeMapper noticeMapper;
    private final MessageApplicationService messageApplicationService;

    public PageResult<NoticeResponse> page(PageQuery pageQuery, String keyword, String category, String status) {
        LambdaQueryWrapper<NoticePO> wrapper = new LambdaQueryWrapper<NoticePO>()
            .eq(category != null && !category.isBlank(), NoticePO::getCategory, category)
            .eq(status != null && !status.isBlank(), NoticePO::getStatus, status)
            .like(keyword != null && !keyword.isBlank(), NoticePO::getTitle, keyword)
            .last(NOTICE_ORDER_SQL);

        var page = noticeMapper.selectPage(pageQuery.toMybatisPage(), wrapper);
        return PageResult.from(page, NoticeApplicationService::toResponse);
    }

    public PageResult<NoticeResponse> pagePublished(PageQuery pageQuery) {
        LambdaQueryWrapper<NoticePO> wrapper = new LambdaQueryWrapper<NoticePO>()
            .eq(NoticePO::getStatus, STATUS_PUBLISHED)
            .last(NOTICE_ORDER_SQL);

        var page = noticeMapper.selectPage(pageQuery.toMybatisPage(), wrapper);
        return PageResult.from(page, NoticeApplicationService::toResponse);
    }

    public List<NoticeResponse> listRecentPublished(int limit) {
        return pagePublished(new PageQuery(1, limit)).items();
    }

    public long countPublished() {
        Long count = noticeMapper.selectCount(new LambdaQueryWrapper<NoticePO>()
            .eq(NoticePO::getStatus, STATUS_PUBLISHED));
        return count == null ? 0L : count;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(UpsertNoticeRequest req) {
        String status = (req.status() == null || req.status().isBlank()) ? STATUS_PUBLISHED : req.status();
        NoticePO po = new NoticePO();
        po.setTitle(req.title().trim());
        po.setCategory(req.category() == null || req.category().isBlank() ? DEFAULT_CATEGORY : req.category());
        po.setContent(req.content());
        po.setPinned(Boolean.TRUE.equals(req.pinned()));
        po.setStatus(status);
        if (STATUS_PUBLISHED.equals(status)) {
            po.setPublishedAt(OffsetDateTime.now());
        }
        noticeMapper.insert(po);

        if (STATUS_PUBLISHED.equals(status)) {
            messageApplicationService.broadcastNotice(po.getTitle(), po.getContent(), po.getCategory());
        }
        return po.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, UpsertNoticeRequest req) {
        NoticePO existing = noticeMapper.selectById(id);
        if (existing == null) {
            throw new BizException(PlatformErrorCode.NOTICE_NOT_FOUND);
        }
        String nextStatus = (req.status() == null || req.status().isBlank()) ? existing.getStatus() : req.status();

        existing.setTitle(req.title().trim());
        if (req.category() != null && !req.category().isBlank()) {
            existing.setCategory(req.category());
        }
        existing.setContent(req.content());
        if (req.pinned() != null) {
            existing.setPinned(req.pinned());
        }
        boolean firstPublication = existing.getPublishedAt() == null && STATUS_PUBLISHED.equals(nextStatus);
        existing.setStatus(nextStatus);
        if (firstPublication) {
            OffsetDateTime now = OffsetDateTime.now();
            int claimed = noticeMapper.update(null, new LambdaUpdateWrapper<NoticePO>()
                .eq(NoticePO::getId, id)
                .isNull(NoticePO::getPublishedAt)
                .set(NoticePO::getTitle, existing.getTitle())
                .set(NoticePO::getCategory, existing.getCategory())
                .set(NoticePO::getContent, existing.getContent())
                .set(NoticePO::getPinned, existing.getPinned())
                .set(NoticePO::getStatus, nextStatus)
                .set(NoticePO::getPublishedAt, now));
            if (claimed == 1) {
                messageApplicationService.broadcastNotice(existing.getTitle(), existing.getContent(), existing.getCategory());
                return;
            }
            // Another concurrent transaction already claimed first publication; persist latest metadata without re-broadcasting
            NoticePO refreshed = noticeMapper.selectById(id);
            if (refreshed != null) {
                existing.setPublishedAt(refreshed.getPublishedAt());
            }
        }
        noticeMapper.updateById(existing);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        NoticePO existing = noticeMapper.selectById(id);
        if (existing == null) {
            throw new BizException(PlatformErrorCode.NOTICE_NOT_FOUND);
        }
        noticeMapper.deleteById(id);
    }

    private static NoticeResponse toResponse(NoticePO po) {
        return new NoticeResponse(
            po.getId(),
            po.getTitle(),
            po.getCategory(),
            po.getContent(),
            Boolean.TRUE.equals(po.getPinned()),
            po.getStatus(),
            po.getPublishedAt(),
            po.getCreatedAt()
        );
    }
}
