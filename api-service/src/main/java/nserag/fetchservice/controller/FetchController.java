package nserag.fetchservice.controller;

import lombok.RequiredArgsConstructor;
import nserag.fetchservice.dto.DownloadRequest;
import nserag.fetchservice.dto.DownloadResult;
import nserag.fetchservice.service.FetchService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/filings")
@RequiredArgsConstructor
public class FetchController {

    private final FetchService fetchService;

    @PostMapping("/download")
    public DownloadResult download(@RequestBody DownloadRequest request) {
        return fetchService.download(request.url());
    }
}
