package com.cornerstone.core.system.service;

import com.cornerstone.core.system.dto.DynamicColumnView;
import com.cornerstone.core.system.dto.DynamicTableAvailableView;
import com.cornerstone.core.system.dto.DynamicTableCreateRequest;
import com.cornerstone.core.system.dto.DynamicTableStatusRequest;
import com.cornerstone.core.system.dto.DynamicTableUpdateRequest;
import com.cornerstone.core.system.dto.DynamicTableView;
import java.util.List;

/** 动态单表登记维护：登记哪张物理表可以用通用单表接口。 */
public interface DynamicTableService {

    List<DynamicTableView> list();

    List<DynamicTableAvailableView> availableTables();

    List<DynamicColumnView> columns(Long id);

    DynamicTableView create(DynamicTableCreateRequest request);

    DynamicTableView update(Long id, DynamicTableUpdateRequest request);

    DynamicTableView updateStatus(Long id, DynamicTableStatusRequest request);

    void delete(Long id);
}
