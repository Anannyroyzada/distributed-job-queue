package com.jobqueue.jobqueue;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.*;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.*;
import org.springframework.transaction.annotation.*;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.*;
import java.time.Instant;

@Service
public class JobService {

    private final JobRepository jobRepository;

    private final ConcurrentHashMap<String, JobHandler> handlers = new ConcurrentHashMap<>();

    public JobService(JobRepository jobRepository) {
        this.jobRepository = jobRepository;
    }

    @PostConstruct
    public void registerDefaultHandlers() {
        registerHandler("email", this::handleEmailJob);
        registerHandler("compute", this::handleComputeJob);
    }

    public void registerHandler(String type, JobHandler handler) {
        handlers.put(type, handler);
    }

    @Transactional
    public List<Job> claimBatch(String workerId, int batchSize, int visibilityTimeout) {
        List<Job> jobs = jobRepository.findByStatus("PENDING")
                .stream()
                .limit(batchSize)
                .peek(job -> {
                    job.setWorkerId(workerId);
                    job.setStatus("CLAIMED");
                })
                .collect(Collectors.toList());
        return jobs;
    }

    @Transactional
    public void completeJob(Job job) {
        job.setStatus("COMPLETED");
        job.setCompletedAt(Instant.now());
        job.setWorkerId(null);
        jobRepository.save(job);
    }

    @Transactional
    public void failJob(Job job, String errorMessage) {
        job.setRetryCount(job.getRetryCount() + 1);
        job.setErrorMessage(errorMessage);

        if (job.getRetryCount() >= job.getMaxRetries()) {
            job.setStatus("DLQ");
            job.setErrorMessage(errorMessage + " (max retries exceeded)");
        } else {
            job.setStatus("PENDING");
            job.setErrorMessage(null);
        }
        jobRepository.save(job);
    }

    @Transactional
    public void retryJob(Job job) {
        if (job.getRetryCount() >= job.getMaxRetries()) {
            job.setStatus("DLQ");
        } else {
            job.setStatus("PENDING");
            job.setErrorMessage(null);
        }
        jobRepository.save(job);
    }

    @FunctionalInterface
    interface JobHandler {
        void handle(Job job);
    }

    private void handleEmailJob(Job job) {
        System.out.println("Sending email job: " + job.getId());
    }

    private void handleComputeJob(Job job) {
        System.out.println("Computing job: " + job.getId());
    }
}