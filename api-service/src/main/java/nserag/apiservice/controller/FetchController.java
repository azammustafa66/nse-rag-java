package nserag.apiservice.controller;

import lombok.RequiredArgsConstructor;
import nserag.apiservice.dto.DownloadRequest;
import nserag.apiservice.dto.DownloadResult;
import nserag.apiservice.service.FetchService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/filings")
@RequiredArgsConstructor
public class FetchController {

    private final FetchService fetchService;

    @PostMapping("/download")
    public DownloadResult download(@Valid @RequestBody DownloadRequest request) {
        return fetchService.download(request);
    }
}
