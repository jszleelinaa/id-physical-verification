package com.idverify.session;

import java.util.Optional;
import javax.servlet.http.HttpServletRequest;

/**
 * Stub resolver that trusts the {@code X-User-Id} header. Replace with the real authentication integration.
 */
public class HeaderUserContextResolver implements UserContextResolver {

    public static final String USER_ID_HEADER = "X-User-Id";

    @Override
    public Optional<String> resolveUserId(HttpServletRequest request) {
        return Optional.ofNullable(request.getHeader(USER_ID_HEADER)).map(String::trim);
    }
}
