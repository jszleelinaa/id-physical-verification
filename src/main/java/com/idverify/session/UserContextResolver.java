package com.idverify.session;

import com.idverify.exception.ErrorCode;
import com.idverify.exception.UnauthorizedException;
import java.util.Optional;
import javax.servlet.http.HttpServletRequest;

/**
 * Port for resolving the authenticated user of the current request. The real implementation
 * (SSO / gateway token validation) is provided outside this module.
 */
public interface UserContextResolver {

    Optional<String> resolveUserId(HttpServletRequest request);

    default String requireUserId(HttpServletRequest request) {
        return resolveUserId(request)
                .filter(userId -> !userId.isBlank())
                .orElseThrow(() -> new UnauthorizedException(ErrorCode.UNAUTHORIZED));
    }
}
