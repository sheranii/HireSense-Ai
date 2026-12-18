package com.hiresense.resume;

import com.hiresense.common.ApiException;
import com.hiresense.common.ApiResponse;
import com.hiresense.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/resumes")
@PreAuthorize("hasRole('CANDIDATE')")
@Tag(name = "Resumes")
public class ResumeController {
    private final ResumeService resumeService;
    private final FileStorageService storage;

    public ResumeController(ResumeService resumeService, FileStorageService storage) {
        this.resumeService = resumeService;
        this.storage = storage;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a PDF or DOCX resume with processing consent")
    public ResponseEntity<ApiResponse<Map<String, Object>>> upload(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "consent", defaultValue = "false") boolean consent) {
        Map<String, Object> result = resumeService.upload(principal.getId(), file, consent);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok("Resume uploaded", result));
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> list(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(resumeService.list(principal.getId()));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> get(@AuthenticationPrincipal UserPrincipal principal,
                                                @PathVariable UUID id) {
        return ApiResponse.ok(resumeService.get(principal.getId(), id));
    }

    @GetMapping("/{id}/download")
    @Operation(summary = "Download your own resume file")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        ResumeService.Download download = resumeService.download(principal.getId(), id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(download.fileName(), StandardCharsets.UTF_8).build());
        return new ResponseEntity<>(download.bytes(), headers, HttpStatus.OK);
    }

    @PostMapping("/{id}/analyze")
    @Operation(summary = "Run the ATS compatibility analysis, optionally against a job")
    public ApiResponse<Map<String, Object>> analyze(@AuthenticationPrincipal UserPrincipal principal,
                                                    @PathVariable UUID id,
                                                    @RequestParam(required = false) UUID jobId) {
        return ApiResponse.ok("Analysis complete", resumeService.analyze(principal.getId(), id, jobId));
    }

    @PostMapping("/{id}/primary")
    public ApiResponse<Map<String, Object>> setPrimary(@AuthenticationPrincipal UserPrincipal principal,
                                                       @PathVariable UUID id) {
        return ApiResponse.ok("Primary resume updated", resumeService.setPrimary(principal.getId(), id));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a resume and its stored file and analyses")
    public ApiResponse<Void> delete(@AuthenticationPrincipal UserPrincipal principal, @PathVariable UUID id) {
        resumeService.delete(principal.getId(), id);
        return ApiResponse.ok("Resume deleted", null);
    }
}
