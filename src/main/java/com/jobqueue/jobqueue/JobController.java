package com.jobqueue.jobqueue;

import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.Optional;

@RestController
@RequestMapping("/api/jobs")
public class JobController {

    private final JobService jobService;
    private final JobRepository jobRepository;

    public JobController(JobService jobService, JobRepository jobRepository) {
        this.jobService = jobService;
        this.jobRepository = jobRepository;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Job submitJob(@RequestParam("type") String type,
                         @RequestParam("payload") String payload,
                         @RequestParam(required = false) String idempotencyKey,
                         @RequestParam(required = false, defaultValue = "5") int maxRetries) {
        Job job = new Job();
        job.setType(type);
        job.setPayload(payload);
        job.setIdempotencyKey(idempotencyKey);
        job.setMaxRetries(maxRetries);
        return jobRepository.save(job);
    }

    @PostMapping("/claim/{workerId}")
    public ResponseEntity<Map<String, Object>> claimBatch(
            @PathVariable String workerId,
            @RequestParam(defaultValue = "10") int batchSize,
            @RequestParam(defaultValue = "300") int visibilityTimeout) {

        List<Job> jobs = jobService.claimBatch(workerId, batchSize, visibilityTimeout);
        Map<String, Object> response = new HashMap<>();
        response.put("jobs", jobs);
        response.put("count", jobs.size());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{jobId}/complete")
    public ResponseEntity<Void> completeJob(@PathVariable Long jobId) {
        Optional<Job> optional = jobRepository.findById(jobId);
        if (optional.isPresent()) {
            jobService.completeJob(optional.get());
            return ResponseEntity.ok().build();
        }
        return ResponseEntity.notFound().build();
    }

    @PostMapping("/{jobId}/fail")
    public ResponseEntity<Void> failJob(@PathVariable Long jobId, @RequestParam String errorMessage) {
        Optional<Job> optional = jobRepository.findById(jobId);
        if (optional.isPresent()) {
            jobService.failJob(optional.get(), errorMessage);
            return ResponseEntity.ok().build();
        }
        return ResponseEntity.notFound().build();
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> listJobs(
            @RequestParam(required = false) String status) {

        Map<String, Object> response = new HashMap<>();
        List<Job> jobs;
        if (status != null && !status.isEmpty()) {
            jobs = jobRepository.findByStatus(status);
        } else {
            jobs = jobRepository.findAll();
        }
        response.put("jobs", jobs);
        response.put("total", jobs.size());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/{jobId}")
    public ResponseEntity<Job> getJob(@PathVariable Long jobId) {
        return jobRepository.findById(jobId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}