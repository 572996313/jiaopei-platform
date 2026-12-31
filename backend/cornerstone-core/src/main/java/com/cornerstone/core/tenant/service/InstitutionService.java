package com.cornerstone.core.tenant.service;

import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.core.tenant.dto.InstitutionCreateRequest;
import com.cornerstone.core.tenant.dto.InstitutionOptionView;
import com.cornerstone.core.tenant.dto.InstitutionTreeNodeView;
import com.cornerstone.core.tenant.dto.InstitutionUpdateRequest;
import java.util.List;

public interface InstitutionService {

    /** 机构列表：平台管理员看全量，其他账号只看本机构（机构芯片与各业务页取数用）。 */
    List<InstitutionEntity> listInstitutions();

    /**
     * 组织下拉选项：只返回下拉需要的 id/编码/名称，口径与 {@link #listInstitutions()} 一致，
     * 平台管理员看全量、其他账号只看本机构。作为「组织」通用数据源供各页面配置使用。
     */
    List<InstitutionOptionView> listInstitutionOptions(String keyword);

    /**
     * 组织架构树：平台管理员返回全量；其他账号只返回自己所在节点及其子树。
     * 组织维护只对平台管理员开放，普通账号拿到树也只用于展示，不能改。
     *
     * @param keyword 组织名称关键字；非空时只保留命中的节点及其祖先，保证树结构不断
     */
    List<InstitutionTreeNodeView> listInstitutionTree(String keyword);

    /** 兼容旧调用方：等价于 {@link #listInstitutionTree(String)} 传 null（不筛选）。 */
    default List<InstitutionTreeNodeView> listInstitutionTree() {
        return listInstitutionTree(null);
    }

    /**
     * 组织详情（编辑弹窗回填用）：平台管理员可查任意节点；
     * 其他账号只能查自己所在节点及其子树，口径与 {@link #listInstitutionTree(String)} 一致。
     */
    InstitutionEntity getInstitution(Long institutionId);

    InstitutionEntity createInstitution(InstitutionCreateRequest request);

    /** 组织架构页的节点编辑：改资料、换上级（移动子树）、调排序。 */
    InstitutionEntity updateInstitution(Long institutionId, InstitutionUpdateRequest request);

    /**
     * 删除组织节点（物理删除）。
     *
     * <p>存在下级组织、部门、用户或业务数据引用时拒绝；组织节点被唯一键和逻辑删除列
     * 共同约束，删除后可以重新创建同编码、同名称的组织。</p>
     */
    void deleteInstitution(Long institutionId);
}
