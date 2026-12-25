package io.lume.platform.application;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import io.lume.framework.core.BizException;
import io.lume.framework.core.CommonErrorCode;
import io.lume.framework.realtime.SseHub;
import io.lume.framework.storage.FileStorage;
import io.lume.framework.storage.StorageProperties;
import io.lume.framework.storage.StoredObject;
import io.lume.iam.api.IamUserFacade;
import io.lume.platform.api.PlatformErrorCode;
import io.lume.platform.infrastructure.persistence.mapper.ConfigMapper;
import io.lume.platform.infrastructure.persistence.mapper.DictItemMapper;
import io.lume.platform.infrastructure.persistence.mapper.DictTypeMapper;
import io.lume.platform.infrastructure.persistence.mapper.FileRecordMapper;
import io.lume.platform.infrastructure.persistence.mapper.MessageMapper;
import io.lume.platform.infrastructure.persistence.mapper.NoticeMapper;
import io.lume.platform.infrastructure.persistence.po.ConfigPO;
import io.lume.platform.infrastructure.persistence.po.DictTypePO;
import io.lume.platform.infrastructure.persistence.po.FileRecordPO;
import io.lume.platform.infrastructure.persistence.po.NoticePO;
import io.lume.platform.web.controller.FileController;
import io.lume.platform.web.dto.PlatformDtos.UpsertConfigRequest;
import io.lume.platform.web.dto.PlatformDtos.UpsertDictItemRequest;
import io.lume.platform.web.dto.PlatformDtos.UpsertNoticeRequest;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlatformApplicationServicesTest {

    @BeforeAll
    static void initTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, NoticePO.class);
    }

    @Mock
    private ConfigMapper configMapper;

    @Mock
    private NoticeMapper noticeMapper;

    @Mock
    private MessageApplicationService messageApplicationService;

    @Mock
    private FileRecordMapper fileRecordMapper;

    @Mock
    private FileStorage fileStorage;

    @Test
    void blocksDeletingOrRenamingBuiltInConfig() {
        ConfigPO builtIn = new ConfigPO();
        builtIn.setId(1L);
        builtIn.setConfigKey("site.name");
        builtIn.setBuiltIn(true);
        when(configMapper.selectById(1L)).thenReturn(builtIn);

        ConfigApplicationService service = new ConfigApplicationService(configMapper);
        assertThatThrownBy(() -> service.delete(1L))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(PlatformErrorCode.CONFIG_BUILT_IN_PROTECTED);

        UpsertConfigRequest renameReq = new UpsertConfigRequest("renamed.key", "Lume", "站点名称", true, null);
        assertThatThrownBy(() -> service.update(1L, renameReq))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(PlatformErrorCode.CONFIG_BUILT_IN_PROTECTED);
    }

    @Test
    void publishingNoticeBroadcastsInAppMessage() {
        NoticeApplicationService service = new NoticeApplicationService(noticeMapper, messageApplicationService);
        when(noticeMapper.insert(any(NoticePO.class))).thenReturn(1);

        UpsertNoticeRequest req = new UpsertNoticeRequest("系统升级通知", "RELEASE", "升级完成", true, "PUBLISHED");
        service.create(req);

        verify(messageApplicationService).broadcastNotice(eq("系统升级通知"), eq("升级完成"), eq("RELEASE"));

        // P1-5: Concurrent draft publication only broadcasts when atomic conditional update claims 1 row
        NoticePO draft = new NoticePO();
        draft.setId(7L);
        draft.setTitle("草稿");
        draft.setCategory("ANNOUNCEMENT");
        draft.setContent("内容");
        draft.setStatus("DRAFT");
        draft.setPublishedAt(null);
        when(noticeMapper.selectById(7L)).thenReturn(draft);
        when(noticeMapper.update(eq(null), any())).thenReturn(0);

        service.update(7L, new UpsertNoticeRequest("草稿", "ANNOUNCEMENT", "内容", false, "PUBLISHED"));
        verify(messageApplicationService, never()).broadcastNotice(eq("草稿"), eq("内容"), eq("ANNOUNCEMENT"));
    }

    @Test
    void rejectsSpoofedImageAndUntrackedRawFileAccess() {
        FileApplicationService fileService = new FileApplicationService(fileRecordMapper, fileStorage, new StorageProperties());
        MockMultipartFile spoofedPng = new MockMultipartFile(
            "file",
            "evil.html",
            "image/png",
            "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8)
        );
        assertThatThrownBy(() -> fileService.uploadAvatar(spoofedPng))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(CommonErrorCode.BAD_REQUEST);

        byte[] validPngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        assertThat(FileApplicationService.sniffSafeRasterImage(validPngHeader)).isNotNull();

        // Unsigned private file access must be rejected with 403
        assertThatThrownBy(() -> fileService.downloadRaw("2026/01/01/private.png", null, null))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(CommonErrorCode.FORBIDDEN);

        // Public avatar prefix is allowed without signature, but deleted/missing records return 404
        when(fileRecordMapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> fileService.downloadRaw("avatars/2026/01/01/deleted.png", null, null))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(PlatformErrorCode.FILE_NOT_FOUND);
    }

    @Test
    void neutralizesHtmlSvgAndWildcardContentTypesOnUploadAndRawServing() {
        StorageProperties storageProperties = new StorageProperties();
        FileApplicationService fileService = new FileApplicationService(fileRecordMapper, fileStorage, storageProperties);
        when(fileStorage.providerName()).thenReturn("local");
        when(fileStorage.upload(any(), any(), any(), anyLong()))
            .thenAnswer(inv -> new StoredObject("2026/12/07/x.html", inv.getArgument(0), inv.getArgument(1), inv.getArgument(3), "/api/v1/platform/files/raw/2026/12/07/x.html"));
        when(fileStorage.resolveSignedUrl(any(), any())).thenReturn("/api/v1/platform/files/raw/2026/12/07/x.html?expires=9999999999&sig=ok");

        MockMultipartFile htmlFile = new MockMultipartFile("file", "xss.html", "text/html", "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8));
        fileService.upload(htmlFile);

        ArgumentCaptor<String> mimeCaptor = ArgumentCaptor.forClass(String.class);
        verify(fileStorage).upload(eq("xss.html"), mimeCaptor.capture(), any(), anyLong());
        assertThat(mimeCaptor.getValue()).isEqualTo(MediaType.APPLICATION_OCTET_STREAM_VALUE);

        FileRecordPO svgRecord = new FileRecordPO();
        svgRecord.setStorageKey("2026/12/07/evil.svg");
        svgRecord.setOriginalName("evil.svg");
        svgRecord.setContentType("image/svg+xml");
        when(fileStorage.verifySignedUrl(eq("2026/12/07/evil.svg"), eq(9999999999L), eq("valid"))).thenReturn(true);
        when(fileRecordMapper.selectOne(any())).thenReturn(svgRecord);
        when(fileStorage.download("2026/12/07/evil.svg")).thenReturn(new ByteArrayInputStream("<svg/>".getBytes(StandardCharsets.UTF_8)));

        FileController controller = new FileController(fileService);
        var response = controller.raw("/2026/12/07/evil.svg", 9999999999L, "valid");
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_OCTET_STREAM);
        assertThat(response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).contains("attachment");
        assertThat(response.getHeaders().getCacheControl()).contains("no-store");

        FileRecordPO wildcardRecord = new FileRecordPO();
        wildcardRecord.setStorageKey("2026/12/07/any.bin");
        wildcardRecord.setOriginalName("any.bin");
        wildcardRecord.setContentType("*/*");
        when(fileStorage.verifySignedUrl(eq("2026/12/07/any.bin"), eq(9999999999L), eq("valid"))).thenReturn(true);
        when(fileRecordMapper.selectOne(any())).thenReturn(wildcardRecord);
        when(fileStorage.download("2026/12/07/any.bin")).thenReturn(new ByteArrayInputStream("data".getBytes(StandardCharsets.UTF_8)));

        var wildcardResponse = controller.raw("/2026/12/07/any.bin", 9999999999L, "valid");
        assertThat(wildcardResponse.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_OCTET_STREAM);
        assertThat(wildcardResponse.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).contains("attachment");

        FileRecordPO existing = new FileRecordPO();
        existing.setId(42L);
        existing.setStorageKey("2026/12/07/doc.pdf");
        when(fileRecordMapper.selectById(42L)).thenReturn(existing);
        when(fileStorage.resolveSignedUrl(eq("2026/12/07/doc.pdf"), any()))
            .thenReturn("/api/v1/platform/files/raw/2026/12/07/doc.pdf?expires=123&sig=abc");

        var presigned = fileService.createPresignedUrl(42L);
        assertThat(presigned.url()).contains("sig=abc");
        assertThat(presigned.expiresAt()).isNotNull();
    }

    @Test
    void dictUsesRowLockingAndMessageFanoutBatchesRecipients() {
        DictTypeMapper dictTypeMapper = org.mockito.Mockito.mock(DictTypeMapper.class);
        DictItemMapper dictItemMapper = org.mockito.Mockito.mock(DictItemMapper.class);
        DictApplicationService dictService = new DictApplicationService(dictTypeMapper, dictItemMapper);

        when(dictTypeMapper.selectActiveByCodeForShare("missing_code")).thenReturn(null);
        assertThatThrownBy(() -> dictService.createItem(new UpsertDictItemRequest("missing_code", "Label", "val", null, 0, "ACTIVE")))
            .isInstanceOf(BizException.class)
            .extracting("errorCode")
            .isEqualTo(PlatformErrorCode.DICT_TYPE_NOT_FOUND);

        when(dictTypeMapper.selectByIdForUpdate(88L)).thenReturn(new DictTypePO());
        dictService.deleteType(88L);
        verify(dictTypeMapper).selectByIdForUpdate(88L);

        MessageMapper messageMapper = org.mockito.Mockito.mock(MessageMapper.class);
        IamUserFacade userFacade = org.mockito.Mockito.mock(IamUserFacade.class);
        SseHub sseHub = org.mockito.Mockito.mock(SseHub.class);
        when(userFacade.listActiveUserIds()).thenReturn(java.util.List.of(1L, 2L, 3L));

        MessageApplicationService msgService = new MessageApplicationService(messageMapper, userFacade, sseHub);
        msgService.executeFanout("标题", "内容", "RELEASE");

        verify(messageMapper).insertBatch(org.mockito.ArgumentMatchers.argThat(list -> list.size() == 3));
        verify(sseHub, org.mockito.Mockito.times(3)).sendToUser(anyLong(), eq("message"), any());
    }
}
