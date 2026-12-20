package com.cornerstone.core.system.service;

import com.cornerstone.core.system.dto.JobTemplateSaveRequest;
import com.cornerstone.core.system.dto.JobTemplateScopeOptionView;
import com.cornerstone.core.system.dto.JobTemplateView;
import java.util.List;

/** 岗位模板：维护典型岗位的页面、功能与数据范围组合，并可一键套用到角色。 */
public interface JobTemplateService {

    /** 全部岗位模板（含内置与停用），按排序号排列。 */
    List<JobTemplateView> list();

    /** 模板详情。 */
    JobTemplateView detail(Long id);

    /** 模板编辑器可用的数据范围档位（只含不需要选择节点的档位）。 */
    List<JobTemplateScopeOptionView> scopeOptions();

    /** 新建模板。 */
    JobTemplateView create(JobTemplateSaveRequest request);

    /** 修改模板（内置模板可改配置，但不允许删除）。 */
    JobTemplateView update(Long id, JobTemplateSaveRequest request);

    /** 删除模板；内置模板拒绝删除。 */
    void delete(Long id);

    /**
     * 把模板套用到角色：整组替换页面、功能与方案内各维度的数据范围档位。
     * 页面/功能变化时失效该角色在线会话；数据范围实时生效无需踢会话。
     */
    void applyToRole(Long roleId, Long templateId, Long institutionId);
}
