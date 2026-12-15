package com.idverify.verification.domain;

/**
 * What the web should do next for a job.
 */
public enum NextAction {
    /** Keep polling. */
    WAIT,
    /** Take a new photo and start a new job. */
    RETAKE,
    /** Call the retry endpoint for the same job. */
    RETRY,
    /** Show OCR result for editing and submit via confirm. */
    CONFIRM_INPUT,
    /** Submit confirm again with the same (or edited) values. */
    RETRY_CONFIRM,
    /** Nothing left to do. */
    NONE
}
