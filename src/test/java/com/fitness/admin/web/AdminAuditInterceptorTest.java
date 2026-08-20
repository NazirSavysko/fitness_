package com.fitness.admin.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.fitness.admin.internal.service.AdminAuditLog;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;

/** The safety net: what it records, and the three cases where it deliberately does not. */
class AdminAuditInterceptorTest {

    private final AdminAuditLog audit = mock(AdminAuditLog.class);
    private final AdminAuditInterceptor interceptor = new AdminAuditInterceptor(audit);

    @Test
    void aSuccessfulChangeInAnotherModuleIsRecordedFromTheRequest() {
        UUID exerciseId = UUID.randomUUID();
        MockHttpServletRequest request = request(
                "POST", "/api/v1/admin/exercises/" + exerciseId + "/hide",
                "/api/{version}/admin/exercises/{exerciseId}/hide");

        interceptor.afterCompletion(request, response(200), new Object(), null);

        verify(audit).recordRequest(
                "POST /api/{version}/admin/exercises/{exerciseId}/hide",
                "EXERCISES",
                exerciseId,
                "127.0.0.1");
    }

    @Test
    @DisplayName("A read is not an action")
    void aReadIsNotRecorded() {
        interceptor.afterCompletion(
                request("GET", "/api/v1/admin/accounts", "/api/{version}/admin/accounts"),
                response(200), new Object(), null);

        verify(audit, never()).recordRequest(any(), any(), any(), any());
    }

    /** docs/53 §10 test 17: a failed action writes no entry. */
    @Test
    void aRejectedChangeIsNotRecorded() {
        MockHttpServletRequest request = request(
                "POST", "/api/v1/admin/accounts/x/block", "/api/{version}/admin/accounts/{id}/block");

        interceptor.afterCompletion(request, response(400), new Object(), null);
        interceptor.afterCompletion(request, response(200), new Object(), new IllegalStateException());

        verify(audit, never()).recordRequest(any(), any(), any(), any());
    }

    /** The services in this module write their own entry, inside the transaction. Not twice. */
    @Test
    void anActionThatAlreadyRecordedItselfIsNotRecordedAgain() {
        MockHttpServletRequest request = request(
                "POST", "/api/v1/admin/accounts/x/block", "/api/{version}/admin/accounts/{id}/block");
        request.setAttribute(AdminAuditLog.RECORDED_ATTRIBUTE, Boolean.TRUE);

        interceptor.afterCompletion(request, response(200), new Object(), null);

        verify(audit, never()).recordRequest(any(), any(), any(), any());
    }

    /** The change is already committed; failing the response as well would help nobody. */
    @Test
    void aLoggingFailureDoesNotBreakTheResponse() {
        doThrow(new IllegalStateException("database gone"))
                .when(audit).recordRequest(any(), any(), any(), any());

        interceptor.afterCompletion(
                request("POST", "/api/v1/admin/specializations", "/api/{version}/admin/specializations"),
                response(200), new Object(), null);

        verify(audit).recordRequest(any(), eq("SPECIALIZATIONS"), any(), any());
    }

    private static MockHttpServletRequest request(String method, String uri, String pattern) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setRemoteAddr("127.0.0.1");
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, pattern);
        return request;
    }

    private static MockHttpServletResponse response(int status) {
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(status);
        return response;
    }
}
