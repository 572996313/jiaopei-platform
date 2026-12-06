package com.cornerstone.core.tenant.service;

import com.cornerstone.core.tenant.domain.InstitutionEntity;
import com.cornerstone.core.tenant.dto.CurrentInstitutionUpdateRequest;
import com.cornerstone.core.tenant.dto.CurrentInstitutionView;
import com.cornerstone.core.tenant.dto.InstitutionCreateRequest;
import com.cornerstone.core.tenant.dto.InstitutionTreeNodeView;
import com.cornerstone.core.tenant.dto.InstitutionUpdateRequest;
import java.util.List;

public interface InstitutionService {

    /** 机构列表：平台管理员看全量，其他账号只看本机构（机构芯片与各业务页取数用）。 */
    List<InstitutionEntity> listInstitutions();

    /**
     * 组织架构树：平台管理员返回全量；其他账号只返回自己所在节点及其子树。
     * 组织维护只对平台管理员开放，普通账号拿到树也只用于展示，不能改。
     */
    List<InstitutionTreeNodeView> listInstitutionTree();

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

    CurrentInstitutionView getCurrentInstitution(Long institutionId);

    CurrentInstitutionView updateCurrentInstitution(Long institutionId, CurrentInstitutionUpdateRequest request);
}
