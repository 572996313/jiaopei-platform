package com.cornerstone.core.system.controller;

import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.system.dto.FeatureEndpointCatalogView;
import com.cornerstone.core.system.dto.FeaturePageView;
import com.cornerstone.core.system.dto.FeatureSaveRequest;
import com.cornerstone.core.system.dto.FeatureView;
import com.cornerstone.core.system.feature.FeatureManaged;
import com.cornerstone.core.system.service.SystemFeatureService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 页面功能维护：业务人员定义「这个页面有哪些功能、每个功能能访问哪些接口」。
 *
 * <p>本控制器的接口访问由功能权限链路的请求期缓存判定（{@link FeatureManaged}），
 * 平台管理员直通；其他角色需要在角色授权里获得「页面功能 → 维护页面功能」。</p>
 */
@RestController
@RequestMapping("/api/system/features")
@Tag(name = "页面功能维护", description = "按页面维护功能与可访问接口，角色授权按功能勾选")
@FeatureManaged
public class SystemFeatureController {

    private final SystemFeatureService systemFeatureService;

    public SystemFeatureController(SystemFeatureService systemFeatureService) {
        this.systemFeatureService = systemFeatureService;
    }

    @GetMapping("/pages")
    @Operation(summary = "页面功能清单", description = "按侧边栏分组返回页面及其功能；角色授权弹窗与维护页共用")
    public ApiResponse<List<FeaturePageView>> pages() {
        return ApiResponse.success("页面功能已加载", systemFeatureService.pages());
    }

    @GetMapping("/{id}")
    @Operation(summary = "页面功能详情", description = "返回单个功能及其绑定的接口")
    public ApiResponse<FeatureView> detail(@PathVariable Long id) {
        return ApiResponse.success("页面功能已加载", systemFeatureService.detail(id));
    }

    @GetMapping("/endpoint-catalog")
    @Operation(summary = "接口目录", description = "从运行时请求映射读取全部业务接口，附已绑定功能与未纳管写接口统计")
    public ApiResponse<FeatureEndpointCatalogView> endpointCatalog() {
        return ApiResponse.success("接口目录已加载", systemFeatureService.endpointCatalog());
    }

    @PostMapping
    @Operation(summary = "新建页面功能", description = "新建功能并绑定可访问接口；功能键由系统生成，无需填写权限码")
    public ApiResponse<FeatureView> create(@Valid @RequestBody FeatureSaveRequest request) {
        return ApiResponse.success("页面功能已创建", systemFeatureService.create(request));
    }

    @PutMapping("/{id}")
    @Operation(summary = "编辑页面功能", description = "修改功能名称、说明、启停与接口绑定")
    public ApiResponse<FeatureView> update(@PathVariable Long id,
                                           @Valid @RequestBody FeatureSaveRequest request) {
        return ApiResponse.success("页面功能已保存", systemFeatureService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除页面功能", description = "删除功能、接口绑定与角色授权；内置功能不允许删除")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        systemFeatureService.delete(id);
        return ApiResponse.success("页面功能已删除", null);
    }
}