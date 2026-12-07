package com.cornerstone.core.system.service;

import com.cornerstone.core.system.dto.FormConfigCreateRequest;
import com.cornerstone.core.system.dto.FormConfigDefinitionView;
import com.cornerstone.core.system.dto.FormConfigOptionView;
import com.cornerstone.core.system.dto.FormConfigStatusRequest;
import com.cornerstone.core.system.dto.FormConfigUpdateRequest;
import com.cornerstone.core.system.dto.FormConfigUsageView;
import com.cornerstone.core.system.dto.FormConfigView;
import java.util.List;
import java.util.Map;

public interface FormConfigService {

    /**
     * 管理页列表。keyword 同时匹配表单键与表单名称；resourceCode/mode/status 为空表示不过滤。
     */
    List<FormConfigView> listFormConfigs(String keyword, String resourceCode, String mode, String status);

    /** 按表单键批量取启用的运行时定义(未启用/不存在/停用的键不返回)。 */
    Map<String, FormConfigDefinitionView> getDefinitions(List<String> formKeys);

    /**
     * 启用中的表单选择项，供列表配置编辑器的 formKey 下拉使用。
     * 只返回元数据，不含 config_json，也不要求表单配置维护权限。
     */
    List<FormConfigOptionView> listFormOptions(String keyword);

    /** 扫描所有列表配置的 actions_json，找出引用该表单的按钮；结果为空表示可以安全删除。 */
    List<FormConfigUsageView> findUsages(Long id);

    FormConfigView createFormConfig(FormConfigCreateRequest request);

    FormConfigView updateFormConfig(Long id, FormConfigUpdateRequest request);

    /** 仅切换启用状态，走 version 条件更新，不重写表单配置内容。 */
    FormConfigView updateFormConfigStatus(Long id, FormConfigStatusRequest request);

    /** 删除；仍被列表动作引用时拒绝删除，避免页面动作运行时打不开表单。 */
    void deleteFormConfig(Long id);
}
