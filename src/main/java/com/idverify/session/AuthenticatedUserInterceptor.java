package com.idverify.session;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Resolves the authenticated user before argument binding so that unauthenticated calls get 401 even when the
 * body is also invalid.
 */
public class AuthenticatedUserInterceptor implements HandlerInterceptor {

    public static final String USER_ID_ATTRIBUTE = "com.idverify.session.authenticatedUserId";

    private final UserContextResolver userContextResolver;

    public AuthenticatedUserInterceptor(UserContextResolver userContextResolver) {
        this.userContextResolver = userContextResolver;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        request.setAttribute(USER_ID_ATTRIBUTE, userContextResolver.requireUserId(request));
        return true;
    }
}
