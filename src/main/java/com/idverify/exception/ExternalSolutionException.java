package com.idverify.exception;

public class ExternalSolutionException extends BaseException {

    private final String solutionName;
    private final int remoteStatus;
    private final boolean retryable;

    public ExternalSolutionException(
            ErrorCode errorCode,
            String solutionName,
            int remoteStatus,
            boolean retryable,
            String detailMessage) {
        super(errorCode, detailMessage);
        this.solutionName = solutionName;
        this.remoteStatus = remoteStatus;
        this.retryable = retryable;
    }

    public ExternalSolutionException(
            ErrorCode errorCode,
            String solutionName,
            int remoteStatus,
            boolean retryable,
            String detailMessage,
            Throwable cause) {
        super(errorCode, detailMessage, cause);
        this.solutionName = solutionName;
        this.remoteStatus = remoteStatus;
        this.retryable = retryable;
    }

    public String getSolutionName() {
        return solutionName;
    }

    public int getRemoteStatus() {
        return remoteStatus;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
