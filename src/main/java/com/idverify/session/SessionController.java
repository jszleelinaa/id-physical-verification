package com.idverify.session;

import com.idverify.session.dto.SessionIssueRequest;
import com.idverify.session.dto.SessionIssueResponse;
import javax.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/id-verifications/sessions")
public class SessionController {

    public static final String SESSION_TOKEN_HEADER = "X-Session-Token";

    private final WebSessionService webSessionService;

    public SessionController(WebSessionService webSessionService) {
        this.webSessionService = webSessionService;
    }

    @PostMapping
    public ResponseEntity<SessionIssueResponse> issue(
            @RequestAttribute(AuthenticatedUserInterceptor.USER_ID_ATTRIBUTE) String userId,
            @Valid @RequestBody SessionIssueRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(webSessionService.issue(userId, request.getWebPublicKey()));
    }
}
