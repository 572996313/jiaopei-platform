package com.cornerstone.core.system;

import com.cornerstone.core.auth.aspect.PermissionGuardAspect;
import com.cornerstone.core.auth.security.RestAccessDeniedHandler;
import com.cornerstone.core.auth.security.RestAuthenticationEntryPoint;
import com.cornerstone.core.auth.security.StubAuthenticationFilter;
import com.cornerstone.core.auth.service.PermissionService;
import com.cornerstone.core.common.model.ConditionQuery;
import com.cornerstone.core.common.web.ApiResponseAdvice;
import com.cornerstone.core.common.web.GlobalExceptionHandler;
import com.cornerstone.core.common.web.TraceIdFilter;
import com.cornerstone.core.config.SecurityConfig;
import com.cornerstone.support.WebMvcSecurityTestConfig;
import com.cornerstone.core.system.controller.SystemDictController;
import com.cornerstone.core.system.dto.DictItemView;
import com.cornerstone.core.system.dto.DictOptionGroupView;
import com.cornerstone.core.system.dto.DictTypeView;
import com.cornerstone.core.system.dto.DictUsageView;
import com.cornerstone.core.system.service.DictUsageService;
import com.cornerstone.core.system.service.SystemDictService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SystemDictController.class)
@Import({
    AopAutoConfiguration.class,
    SecurityConfig.class,
    RestAuthenticationEntryPoint.class,
    RestAccessDeniedHandler.class,
    StubAuthenticationFilter.class,
    TraceIdFilter.class,
    ApiResponseAdvice.class,
    GlobalExceptionHandler.class,
    PermissionGuardAspect.class,
    WebMvcSecurityTestConfig.class
})
class SystemDictControllerWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private SystemDictService systemDictService;

    @MockBean
    private DictUsageService dictUsageService;

    @MockBean
    private PermissionService permissionService;

    @Test
    void optionsRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/system/dicts/options").param("typeCodes", "room_type"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void optionsAccessibleWithoutDictManagePermission() throws Exception {
        DictItemView item = new DictItemView(10L, 2L, "normal", "标准教室", "normal", 10, "active", null);
        given(systemDictService.listOptions(List.of("room_type")))
            .willReturn(List.of(new DictOptionGroupView("room_type", "教室类型", List.of(item))));

        mockMvc.perform(get("/api/system/dicts/options")
                .param("typeCodes", "room_type")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data[0].typeCode").value("room_type"))
            .andExpect(jsonPath("$.data[0].typeName").value("教室类型"))
            .andExpect(jsonPath("$.data[0].items[0].itemCode").value("normal"))
            .andExpect(jsonPath("$.data[0].items[0].itemName").value("标准教室"));
    }

    @Test
    void searchTypesRequiresDictManagePermission() throws Exception {
        given(permissionService.hasPermission(any(), eq("system:dict:manage"))).willReturn(true);
        DictItemView item = new DictItemView(77L, 2L, "wechat", "微信", "wechat", 20, "active", null);
        DictTypeView view = new DictTypeView(
            2L, "fee_payment_method", "收款方式", "收费与财务", "active", null, 5L, List.of(item));
        given(systemDictService.searchTypes(eq("微信"), any(), any(), any(ConditionQuery.class)))
            .willReturn(List.of(view));

        mockMvc.perform(get("/api/system/dicts/types/search")
                .param("keyword", "微信")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data[0].typeCode").value("fee_payment_method"))
            .andExpect(jsonPath("$.data[0].category").value("收费与财务"))
            .andExpect(jsonPath("$.data[0].itemCount").value(5))
            .andExpect(jsonPath("$.data[0].matchedItems[0].itemName").value("微信"));
    }

    @Test
    void searchTypesPassesFiltersAndReturnsMatchedItems() throws Exception {
        given(permissionService.hasPermission(any(), eq("system:dict:manage"))).willReturn(true);
        DictTypeView view = new DictTypeView(
            2L, "fee_payment_method", "收款方式", "收费与财务", "active", null, 5L, List.of());
        given(systemDictService.searchTypes(eq("收款"), eq("收费与财务"), eq("active"), any(ConditionQuery.class)))
            .willReturn(List.of(view));

        mockMvc.perform(get("/api/system/dicts/types/search")
                .param("keyword", "收款")
                .param("category", "收费与财务")
                .param("status", "active")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].typeCode").value("fee_payment_method"));
    }

    @Test
    void itemsByTypeReturnsFilteredItems() throws Exception {
        given(permissionService.hasPermission(any(), eq("system:dict:manage"))).willReturn(true);
        DictItemView item = new DictItemView(77L, 2L, "wechat", "微信", "wechat", 20, "active", null);
        given(systemDictService.listItemsByTypeId(eq(2L), eq("微信"), eq("active"), any(ConditionQuery.class)))
            .willReturn(List.of(item));

        mockMvc.perform(get("/api/system/dicts/items")
                .param("typeId", "2")
                .param("keyword", "微信")
                .param("status", "active")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].itemName").value("微信"));
    }

    @Test
    void categoriesAppendUncategorizedSentinel() throws Exception {
        given(permissionService.hasPermission(any(), eq("system:dict:manage"))).willReturn(true);
        given(systemDictService.listCategories()).willReturn(List.of("系统通用"));

        mockMvc.perform(get("/api/system/dicts/types/categories")
                .param("includeUncategorized", "true")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].value").value("系统通用"))
            .andExpect(jsonPath("$.data[1].value").value("__uncategorized__"))
            .andExpect(jsonPath("$.data[1].label").value("未分类"));
    }

    @Test
    void usagesReturnReferenceLocations() throws Exception {
        given(permissionService.hasPermission(any(), eq("system:dict:manage"))).willReturn(true);
        given(dictUsageService.listUsages("common_status")).willReturn(List.of(
            new DictUsageView("list-column", "列表列", 2L, "system-roles", "角色管理",
                "system_roles", "active", "状态（status）")));

        mockMvc.perform(get("/api/system/dicts/types/common_status/usages")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].sourceTypeName").value("列表列"))
            .andExpect(jsonPath("$.data[0].sourceName").value("角色管理"))
            .andExpect(jsonPath("$.data[0].location").value("状态（status）"));
    }

    @Test
    void deleteTypeRequiresDictManagePermission() throws Exception {
        given(permissionService.hasPermission(any(), eq("system:dict:manage"))).willReturn(false);

        // PermissionDeniedException 走 BusinessException 处理器：HTTP 400 + 响应体 code=FORBIDDEN
        mockMvc.perform(delete("/api/system/dicts/types/2")
                .header("Authorization", "Bearer stub-access-token"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
