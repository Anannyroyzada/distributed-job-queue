package com.jobqueue;

import com.jobqueue.jobqueue.JobRepository;
import org.springframework.http.*;
import org.springframework.stereotype.*;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@Controller
public class WebController {

    private final JobRepository jobRepository;

    public WebController(JobRepository jobRepository) {
        this.jobRepository = jobRepository;
    }

    @GetMapping("/")
    public String index() {
        return "redirect:/dashboard";
    }

    @GetMapping("/dashboard")
    public String dashboard() {
        return "dashboard";
    }

    @GetMapping("/health")
    @ResponseBody
    public Map<String, String> health() {
        Map<String, String> map = new HashMap<>();
        map.put("status", "UP");
        map.put("service", "job-queue-engine");
        return map;
    }

    @GetMapping("/api/status")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> apiStatus() {
        Map<String, Object> status = new HashMap<>();
        status.put("totalJobs", jobRepository.count());
        status.put("pendingJobs", (long) jobRepository.findByStatus("PENDING").size());
        status.put("runningJobs", (long) jobRepository.findByStatus("CLAIMED").size());
        status.put("completedJobs", (long) jobRepository.findByStatus("COMPLETED").size());
        status.put("dlqJobs", (long) jobRepository.findByStatus("DLQ").size());
        return ResponseEntity.ok(status);
    }
}
