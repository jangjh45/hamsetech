package com.hamsetech.hamsetech.notice;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NoticeAttachmentControllerTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("일반 첨부파일의 Content-Disposition은 한글과 따옴표·세미콜론을 안전하게 인코딩한다")
    void contentDispositionEscapesSpecialCharacters() throws IOException {
        Path file = tempDir.resolve("sample.txt");
        Files.writeString(file, "hello");

        NoticeAttachment attachment = new NoticeAttachment();
        attachment.setKind(AttachmentKind.FILE);
        attachment.setRelativePath("2026/12/sample.txt");
        attachment.setOriginalFilename("공지 \"테스트\"; file\\name.txt");

        NoticeAttachmentService service = mock(NoticeAttachmentService.class);
        AttachmentStorage storage = mock(AttachmentStorage.class);
        when(service.get(1L)).thenReturn(attachment);
        when(storage.load("2026/12/sample.txt")).thenReturn(file);

        NoticeAttachmentController controller = new NoticeAttachmentController(service, storage);
        ResponseEntity<Resource> response = controller.content(1L);

        String disposition = response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION);
        assertThat(disposition).isNotNull();
        assertThat(disposition).startsWith("attachment;");
        assertThat(disposition).contains("filename*=UTF-8''");
        assertThat(disposition).doesNotContain("\r", "\n");
        // 따옴표와 백슬래시는 RFC 규격대로 이스케이프되어 filename 파라미터 밖으로 벗어나지 않는다.
        assertThat(disposition).contains("filename=\"_____ \\\"______\\\"; file\\\\name.txt\"");
        assertThat(response.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(response.getHeaders().getFirst(HttpHeaders.CONTENT_TYPE)).isEqualTo("application/octet-stream");
    }

    @Test
    @DisplayName("파일명이 비어 있으면 attachment 기본 이름을 사용한다")
    void contentDispositionHandlesBlankFilename() throws IOException {
        Path file = tempDir.resolve("blank.txt");
        Files.writeString(file, "hello");

        NoticeAttachment attachment = new NoticeAttachment();
        attachment.setKind(AttachmentKind.FILE);
        attachment.setRelativePath("2026/12/blank.txt");
        attachment.setOriginalFilename("   ");

        NoticeAttachmentService service = mock(NoticeAttachmentService.class);
        AttachmentStorage storage = mock(AttachmentStorage.class);
        when(service.get(2L)).thenReturn(attachment);
        when(storage.load("2026/12/blank.txt")).thenReturn(file);

        NoticeAttachmentController controller = new NoticeAttachmentController(service, storage);
        ResponseEntity<Resource> response = controller.content(2L);

        assertThat(response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .contains("filename=\"attachment\"");
    }
}
