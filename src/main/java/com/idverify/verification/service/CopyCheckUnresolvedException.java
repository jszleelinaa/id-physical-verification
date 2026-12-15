package com.idverify.verification.service;

/**
 * The copy-detection outcome could not be reconciled before the deadline; the stream record is dead-lettered.
 */
public class CopyCheckUnresolvedException extends RuntimeException {

    public CopyCheckUnresolvedException(String jobId, int attempts) {
        super("Copy detection result unresolved for job " + jobId + " after " + attempts + " reconciliation attempt(s).");
    }
}
