package com.cornerstone.core.system.service;

import com.cornerstone.core.system.dto.DictUsageView;
import java.util.List;

/**
 * 字典引用索引：扫描列表配置、通用表单与选项数据源，回答「这个字典类型被哪里在用」。
 *
 * <p>只读运行时配置，不扫描业务表数据；Redis / 前端代码里写死的字典编码由各自模块
 * 自行保证，不在此处推断。删除字典类型前用它做守卫，避免留下失效 dictType。</p>
 */
public interface DictUsageService {

    /** 按字典类型编码列出引用位置；编码为空返回空数组 */
    List<DictUsageView> listUsages(String typeCode);
}
