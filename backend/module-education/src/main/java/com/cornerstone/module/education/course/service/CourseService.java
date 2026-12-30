package com.cornerstone.module.education.course.service;

import com.cornerstone.module.education.course.dto.CourseCreateRequest;
import com.cornerstone.module.education.course.dto.CourseUpdateRequest;
import com.cornerstone.module.education.domain.entity.CourseEntity;
import java.util.List;

public interface CourseService {

    List<CourseEntity> listCourses(Long institutionId, Long categoryId);

    CourseEntity createCourse(CourseCreateRequest request);

    CourseEntity updateCourse(Long id, CourseUpdateRequest request);

    void deleteCourse(Long id);

    /** 批量删除：逐条复用单删守卫，任一失败整批回滚 */
    void deleteBatch(List<Long> ids);
}
