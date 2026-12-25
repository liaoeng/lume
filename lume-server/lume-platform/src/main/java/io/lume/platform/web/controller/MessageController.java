package io.lume.platform.web.controller;

import io.lume.framework.core.ApiResponse;
import io.lume.framework.core.PageQuery;
import io.lume.framework.core.PageResult;
import io.lume.platform.application.MessageApplicationService;
import io.lume.platform.web.dto.PlatformDtos.MessageResponse;
import io.lume.platform.web.dto.PlatformDtos.UnreadCountResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Tag(name = "Platform - Messages", description = "站内消息与 SSE 实时推送")
@RestController
@RequestMapping("/api/v1/platform/messages")
@RequiredArgsConstructor
public class MessageController {

    private final MessageApplicationService messageApplicationService;

    @Operation(summary = "分页查询我的站内消息")
    @GetMapping
    public ApiResponse<PageResult<MessageResponse>> pageMine(
        @RequestParam(required = false) Integer page,
        @RequestParam(required = false) Integer pageSize,
        @RequestParam(required = false) Boolean read
    ) {
        return ApiResponse.ok(messageApplicationService.pageMine(new PageQuery(page, pageSize), read));
    }

    @Operation(summary = "查询未读消息数")
    @GetMapping("/unread-count")
    public ApiResponse<UnreadCountResponse> unreadCount() {
        return ApiResponse.ok(new UnreadCountResponse(messageApplicationService.unreadCount()));
    }

    @Operation(summary = "标记单条消息已读")
    @PutMapping("/{id}/read")
    public ApiResponse<Void> markRead(@PathVariable Long id) {
        messageApplicationService.markRead(id);
        return ApiResponse.ok();
    }

    @Operation(summary = "标记全部消息已读")
    @PutMapping("/read-all")
    public ApiResponse<Void> markAllRead() {
        messageApplicationService.markAllRead();
        return ApiResponse.ok();
    }

    @Operation(summary = "订阅实时消息 SSE 流")
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(HttpServletResponse response) {
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache, no-transform");
        return messageApplicationService.connectStream();
    }
}
