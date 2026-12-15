package com.idverify.client.common;

import com.idverify.exception.ErrorCode;
import com.idverify.exception.ExternalSolutionException;
import feign.Response;
import feign.Util;
import feign.codec.ErrorDecoder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class SolutionFeignErrorDecoder implements ErrorDecoder {

    private final String solutionName;
    private final ErrorCode errorCode;

    public SolutionFeignErrorDecoder(String solutionName, ErrorCode errorCode) {
        this.solutionName = solutionName;
        this.errorCode = errorCode;
    }

    @Override
    public Exception decode(String methodKey, Response response) {
        int status = response.status();
        String body = readBodySafely(response);
        boolean retryable = status >= 500 || status == 408 || status == 429;
        ErrorCode resolvedCode = (status == 408 || status == 504)
                ? ErrorCode.EXTERNAL_SOLUTION_TIMEOUT
                : errorCode;

        String detail = String.format("%s call failed [%s] status=%d body=%s",
                solutionName, methodKey, status, truncate(body, 300));
        return new ExternalSolutionException(resolvedCode, solutionName, status, retryable, detail);
    }

    private String readBodySafely(Response response) {
        if (response.body() == null) {
            return "";
        }
        try {
            return Util.toString(response.body().asReader(StandardCharsets.UTF_8));
        } catch (IOException ex) {
            return "<unreadable body>";
        }
    }

    private String truncate(String text, int maxLength) {
        if (text == null) {
            return "";
        }
        return text.length() <= maxLength ? text : text.substring(0, maxLength) + "...";
    }
}
