package com.idverify.client.common;

import com.idverify.exception.ExternalSolutionException;
import feign.FeignException;
import feign.RetryableException;

/**
 * Classification of a failed external call, used to decide whether the remote side may have applied the request.
 */
public enum ExternalCallOutcome {

    /**
     * Transport failure, timeout, 5xx, 408/429 or an unknown error: the remote result is unknown.
     */
    AMBIGUOUS,

    /**
     * Definite 4xx rejection (other than 404): the remote side did not accept the request.
     */
    REJECTED,

    /**
     * HTTP 404.
     */
    NOT_FOUND;

    public static ExternalCallOutcome classify(Throwable failure) {
        if (failure instanceof ExternalSolutionException) {
            ExternalSolutionException ex = (ExternalSolutionException) failure;
            if (ex.getRemoteStatus() == 404) {
                return NOT_FOUND;
            }
            return ex.isRetryable() ? AMBIGUOUS : REJECTED;
        }
        if (failure instanceof RetryableException) {
            return AMBIGUOUS;
        }
        if (failure instanceof FeignException) {
            int status = ((FeignException) failure).status();
            if (status == 404) {
                return NOT_FOUND;
            }
            if (status >= 400 && status < 500 && status != 408 && status != 429) {
                return REJECTED;
            }
        }
        return AMBIGUOUS;
    }
}
