package com.idverify.session;

import com.idverify.session.dto.SessionIssueRequest;
import com.idverify.session.dto.SessionIssueResponse;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/id-verifications/sessions")
public class SessionController {

    public static final String SESSION_TOKEN_HEADER = "X-Session-Token";

    private final WebSessionService webSessionService;
    private final UserContextResolver userContextResolver;

    public SessionController(WebSessionService webSessionService, UserContextResolver userContextResolver) {
        this.webSessionService = webSessionService;
        this.userContextResolver = userContextResolver;
    }

    @PostMapping
    public ResponseEntity<SessionIssueResponse> issue(
            @Valid @RequestBody SessionIssueRequest request,
            HttpServletRequest httpRequest) {
        String userId = userContextResolver.requireUserId(httpRequest);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(webSessionService.issue(userId, request.getWebPublicKey()));
    }
}
