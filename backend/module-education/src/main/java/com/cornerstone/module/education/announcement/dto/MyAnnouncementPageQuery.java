package com.cornerstone.module.education.announcement.dto;

import com.cornerstone.core.common.model.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 收件箱分页查询参数，GET /api/education/announcements/mine/page 使用。
 * 用户与机构条件不在这里：一律取登录态；排序固定为置顶+发布时间倒序，不开放自定义排序。
 */
@Schema(description = "我收到的公告分页查询参数")
public class MyAnnouncementPageQuery extends PageQuery {

    @Schema(description = "只看未读(true/false),缺省 false")
    private Boolean unreadOnly;

    public Boolean getUnreadOnly() {
        return unreadOnly;
    }

    public void setUnreadOnly(Boolean unreadOnly) {
        this.unreadOnly = unreadOnly;
    }
}
