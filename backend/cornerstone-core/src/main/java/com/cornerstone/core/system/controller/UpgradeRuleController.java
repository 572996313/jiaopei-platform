package com.cornerstone.core.system.controller;

import com.cornerstone.core.common.api.ApiResponse;
import com.cornerstone.core.system.dto.UpgradeRuleSaveRequest;
import com.cornerstone.core.system.dto.UpgradeRuleView;
import com.cornerstone.core.system.dto.UpgradeSeedTableSaveRequest;
import com.cornerstone.core.system.dto.UpgradeSeedTableView;
import com.cornerstone.core.system.feature.FeatureManaged;
import com.cornerstone.core.system.service.UpgradeSupervisionService;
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
 * 升级治理三期：检查规则与种子表清单维护（规则数据化）。
 *
 * <p>本控制器的接口访问由功能权限链路判定（{@link FeatureManaged}）：平台管理员直通，
 * 其他角色需要在角色授权里获得「规则维护」页。接口绑定由
 * {@code UpgradeSupervisionFeatureRegistrar} 启动时幂等补齐。</p>
 */
@RestController
@RequestMapping("/api/system/upgrade-rules")
@Tag(name = "升级治理-规则维护", description = "检查规则启停与种子表清单维护")
@FeatureManaged
public class UpgradeRuleController {

    private final UpgradeSupervisionService supervisionService;

    public UpgradeRuleController(UpgradeSupervisionService supervisionService) {
        this.supervisionService = supervisionService;
    }

    @GetMapping
    @Operation(summary = "检查规则列表", description = "返回内置检查规则（按排序号），规则键与代码实现一一对应")
    public ApiResponse<List<UpgradeRuleView>> listRules() {
        return ApiResponse.success("检查规则已加载", supervisionService.listRules());
    }

    @PutMapping("/{id}")
    @Operation(summary = "维护检查规则", description = "修改规则名称、说明、严重度、启停、排序与备注（规则键不可改）")
    public ApiResponse<UpgradeRuleView> updateRule(@PathVariable Long id,
                                                   @Valid @RequestBody UpgradeRuleSaveRequest request) {
        return ApiResponse.success("检查规则已保存", supervisionService.updateRule(id, request));
    }

    @GetMapping("/seed-tables")
    @Operation(summary = "种子表清单列表", description = "返回种子表清单（按表名），扫描器运行期优先读这份清单")
    public ApiResponse<List<UpgradeSeedTableView>> listSeedTables() {
        return ApiResponse.success("种子表清单已加载", supervisionService.listSeedTables());
    }

    @PostMapping("/seed-tables")
    @Operation(summary = "新增种子表", description = "把承载项目定制的表加入种子表清单（表名唯一，统一转小写）")
    public ApiResponse<UpgradeSeedTableView> addSeedTable(@Valid @RequestBody UpgradeSeedTableSaveRequest request) {
        return ApiResponse.success("种子表已新增", supervisionService.addSeedTable(request));
    }

    @DeleteMapping("/seed-tables/{id}")
    @Operation(summary = "删除种子表", description = "从种子表清单移除（物理删除，删了可再建同名）")
    public ApiResponse<Void> deleteSeedTable(@PathVariable Long id) {
        supervisionService.deleteSeedTable(id);
        return ApiResponse.success("种子表已删除", null);
    }
}
