package io.lume.platform.application;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import io.lume.framework.core.BizException;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.framework.realtime.SseHub;
import io.lume.framework.security.SecurityContext;
import io.lume.iam.api.IamUserFacade;
import io.lume.platform.api.PlatformErrorCode;
import io.lume.platform.infrastructure.persistence.mapper.MessageMapper;
import io.lume.platform.infrastructure.persistence.po.MessagePO;
import io.lume.platform.web.dto.PlatformDtos.MessageResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Per-user inbox management and real-time Server-Sent Events push service.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MessageApplicationService {

    private static final int FANOUT_BATCH_SIZE = 500;
    private static final ExecutorService FANOUT_EXECUTOR = Executors.newVirtualThreadPerTaskExecutor();

    private final MessageMapper messageMapper;
    private final IamUserFacade iamUserFacade;
    private final SseHub sseHub;

    public PageResult<MessageResponse> pageMine(PageQuery pageQuery, Boolean read) {
        Long userId = SecurityContext.currentUser().userId();
        LambdaQueryWrapper<MessagePO> wrapper = new LambdaQueryWrapper<MessagePO>()
            .eq(MessagePO::getRecipientId, userId)
            .eq(read != null, MessagePO::getRead, read)
            .orderByDesc(MessagePO::getCreatedAt);

        var page = messageMapper.selectPage(pageQuery.toMybatisPage(), wrapper);
        return PageResult.from(page, MessageApplicationService::toResponse);
    }

    public long unreadCount() {
        Long userId = SecurityContext.currentUser().userId();
        Long count = messageMapper.selectCount(new LambdaQueryWrapper<MessagePO>()
            .eq(MessagePO::getRecipientId, userId)
            .eq(MessagePO::getRead, false));
        return count == null ? 0L : count;
    }

    @Transactional(rollbackFor = Exception.class)
    public void markRead(Long id) {
        Long userId = SecurityContext.currentUser().userId();
        MessagePO po = messageMapper.selectById(id);
        if (po == null || !userId.equals(po.getRecipientId())) {
            throw new BizException(PlatformErrorCode.MESSAGE_NOT_FOUND);
        }
        if (Boolean.TRUE.equals(po.getRead())) {
            return;
        }
        po.setRead(true);
        po.setReadAt(OffsetDateTime.now());
        messageMapper.updateById(po);
    }

    @Transactional(rollbackFor = Exception.class)
    public void markAllRead() {
        Long userId = SecurityContext.currentUser().userId();
        messageMapper.update(null, new LambdaUpdateWrapper<MessagePO>()
            .eq(MessagePO::getRecipientId, userId)
            .eq(MessagePO::getRead, false)
            .set(MessagePO::getRead, true)
            .set(MessagePO::getReadAt, OffsetDateTime.now()));
    }

    public SseEmitter connectStream() {
        Long userId = SecurityContext.currentUser().userId();
        return sseHub.connect(userId, SecurityContext.currentSessionId());
    }

    /**
     * Schedules notice-to-inbox fan-out asynchronously after the caller's DB transaction commits
     * so HTTP request threads and DB connections are never blocked on N recipient writes/pushes.
     */
    public void broadcastNotice(String title, String content, String category) {
        String resolvedCategory = (category == null || category.isBlank()) ? "NOTICE" : category;
        Runnable triggerAsync = () -> CompletableFuture.runAsync(
            () -> executeFanout(title, content, resolvedCategory),
            FANOUT_EXECUTOR
        );
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    triggerAsync.run();
                }
            });
        } else {
            triggerAsync.run();
        }
    }

    void executeFanout(String title, String content, String resolvedCategory) {
        try {
            List<Long> recipientIds = iamUserFacade.listActiveUserIds();
            if (recipientIds == null || recipientIds.isEmpty()) {
                return;
            }
            OffsetDateTime now = OffsetDateTime.now();
            for (int start = 0; start < recipientIds.size(); start += FANOUT_BATCH_SIZE) {
                int end = Math.min(start + FANOUT_BATCH_SIZE, recipientIds.size());
                List<MessagePO> batch = new ArrayList<>(end - start);
                for (int i = start; i < end; i++) {
                    Long recipientId = recipientIds.get(i);
                    if (recipientId == null) {
                        continue;
                    }
                    MessagePO po = new MessagePO();
                    po.setId(IdWorker.getId());
                    po.setRecipientId(recipientId);
                    po.setTitle(title);
                    po.setContent(content);
                    po.setCategory(resolvedCategory);
                    po.setRead(false);
                    po.setCreatedAt(now);
                    batch.add(po);
                }
                if (batch.isEmpty()) {
                    continue;
                }
                messageMapper.insertBatch(batch);
                for (MessagePO po : batch) {
                    try {
                        sseHub.sendToUser(po.getRecipientId(), "message", toResponse(po));
                    } catch (Exception ex) {
                        log.warn("Failed to push notice SSE to user {}: {}", po.getRecipientId(), ex.getMessage());
                    }
                }
            }
        } catch (Exception ex) {
            log.error("Failed to fan out notice '{}': {}", title, ex.getMessage(), ex);
        }
    }

    private static MessageResponse toResponse(MessagePO po) {
        return new MessageResponse(
            po.getId(),
            po.getRecipientId(),
            po.getTitle(),
            po.getContent(),
            po.getCategory(),
            Boolean.TRUE.equals(po.getRead()),
            po.getReadAt(),
            po.getCreatedAt()
        );
    }
}
