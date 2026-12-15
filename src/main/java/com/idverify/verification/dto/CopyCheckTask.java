package com.idverify.verification.dto;

/**
 * Redis Stream payload for the copy-detection worker. Carries only the job reference.
 */
public class CopyCheckTask {

    private String jobId;

    public CopyCheckTask() {
    }

    public CopyCheckTask(String jobId) {
        this.jobId = jobId;
    }

    public String getJobId() {
        return jobId;
    }

    public void setJobId(String jobId) {
        this.jobId = jobId;
    }
}
