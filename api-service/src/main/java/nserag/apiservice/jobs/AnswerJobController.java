package nserag.apiservice.jobs;

import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Starts, retries, and reports the status of asynchronous report-preparation jobs. */
@RestController
@RequestMapping("/api/report-jobs")
public class AnswerJobController {
    private final AnswerJobService service;
    public AnswerJobController(AnswerJobService service) { this.service = service; }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> create(@Valid @RequestBody AnswerJobRequest request) {
        return Map.of("jobId", service.create(request));
    }

    @PostMapping("/{id}/retry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> retry(@PathVariable String id) {
        service.retry(id);
        return Map.of("jobId", id);
    }

    @GetMapping("/{id}")
    public AnswerJobService.Job get(@PathVariable String id) { return service.get(id); }
}
