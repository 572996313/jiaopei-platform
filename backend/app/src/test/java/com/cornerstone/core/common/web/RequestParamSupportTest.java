package com.cornerstone.core.common.web;

import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThat;

class RequestParamSupportTest {

    @AfterEach
    void clearRequestContext() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void returnsEmptyWhenNoRequestContext() {
        assertThat(RequestParamSupport.currentParams()).isEmpty();
        assertThat(RequestParamSupport.currentParam("campusId")).isNull();
    }

    @Test
    void readsFirstValuePerParameterFromCurrentRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addParameter("institutionId", "100");
        request.addParameter("campusId", "42", "43");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        Map<String, String> params = RequestParamSupport.currentParams();
        assertThat(params).containsEntry("institutionId", "100")
            .containsEntry("campusId", "42");
        assertThat(RequestParamSupport.currentParam("campusId")).isEqualTo("42");
        assertThat(RequestParamSupport.currentParam("missing")).isNull();
        assertThat(RequestParamSupport.currentParam(null)).isNull();
    }
}
