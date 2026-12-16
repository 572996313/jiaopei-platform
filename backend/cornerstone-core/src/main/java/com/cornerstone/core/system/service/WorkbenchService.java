package com.cornerstone.core.system.service;

import com.cornerstone.core.system.dto.WorkbenchCreateRequest;
import com.cornerstone.core.system.dto.WorkbenchLayoutRequest;
import com.cornerstone.core.system.dto.WorkbenchMineView;
import com.cornerstone.core.system.dto.WorkbenchUpdateRequest;
import com.cornerstone.core.system.dto.WorkbenchView;
import java.util.List;

public interface WorkbenchService {

    /** 管理侧：全部工作台(含卡片与角色绑定) */
    List<WorkbenchView> listWorkbenches();

    WorkbenchView getWorkbench(Long id);

    WorkbenchView createWorkbench(WorkbenchCreateRequest request);

    WorkbenchView updateWorkbench(Long id, WorkbenchUpdateRequest request);

    void deleteWorkbench(Long id);

    /** 用户侧：按当前用户角色请求期解析可用工作台,带卡片与本人布局 */
    List<WorkbenchMineView> mine();

    /** 用户侧：按编码取可访问工作台的完整定义 */
    WorkbenchView getByCodeForCurrentUser(String workbenchCode);

    /** 用户侧：保存本人布局 */
    String saveMyLayout(String workbenchCode, WorkbenchLayoutRequest request);
}
