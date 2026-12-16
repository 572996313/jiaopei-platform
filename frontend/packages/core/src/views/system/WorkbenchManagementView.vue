<template>
  <section class="education-page">
    <article class="panel-card education-panel">
      <article v-if="pageError" class="education-empty">{{ pageError }}</article>
      <template v-else>
        <div class="table-toolbar">
          <el-button :icon="Refresh" circle :loading="loading" @click="loadWorkbenches" />
          <el-button
            v-if="permissions.canManageWorkbenches"
            type="primary"
            @click="openCreateDialog"
            >新增工作台</el-button
          >
          <div class="education-context-text">
            工作台是通用能力：一个工作台绑定一组角色，用户登录后按角色请求期解析出可用的工作台；
            卡片在搭建器里按组件面板拖拽编排、画布实时预览、右侧面板编辑取数与样式。
          </div>
        </div>

        <TableFillBox v-slot="{ height }">
          <el-table
            :data="records"
            border
            row-key="id"
            highlight-current-row
            v-loading="loading"
            :height="height"
          >
            <el-table-column label="工作台" min-width="200" show-overflow-tooltip>
              <template #default="{ row }">
                <div class="workbench-row-name">
                  <strong>{{ row.workbenchName }}</strong>
                  <el-tag v-if="row.isDefault" type="success" size="small">默认</el-tag>
                </div>
                <div class="workbench-row-code">{{ row.workbenchCode }}</div>
              </template>
            </el-table-column>
            <el-table-column
              prop="description"
              label="说明"
              min-width="220"
              show-overflow-tooltip
            />
            <el-table-column label="卡片" width="80">
              <template #default="{ row }">{{ row.cards?.length ?? 0 }} 张</template>
            </el-table-column>
            <el-table-column label="绑定角色" min-width="180" show-overflow-tooltip>
              <template #default="{ row }">{{ roleNames(row.roleIds) }}</template>
            </el-table-column>
            <el-table-column label="排序" width="80" prop="sortNo" sortable />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 'active' ? 'success' : 'info'" size="small">{{
                  row.status === 'active' ? '启用' : '停用'
                }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column
              v-if="permissions.canManageWorkbenches"
              label="操作"
              width="140"
              fixed="right"
            >
              <template #default="{ row }">
                <div class="system-operation-group">
                  <el-button text type="primary" @click="openEditDialog(row)">编辑</el-button>
                  <el-button
                    text
                    type="danger"
                    :disabled="row.isDefault === true"
                    :title="
                      row.isDefault === true
                        ? '默认工作台不允许删除，请先把其他工作台设为默认'
                        : '删除工作台'
                    "
                    @click="handleDelete(row)"
                    >删除</el-button
                  >
                </div>
              </template>
            </el-table-column>
          </el-table>
        </TableFillBox>
      </template>
    </article>

    <!-- 工作台搭建器：顶部工具条 + 折叠基础信息 + 左组件面板 + 中可拖拽画布 + 右属性面板 -->
    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增工作台' : '编辑工作台'"
      width="96vw"
      top="2vh"
      destroy-on-close
      class="workbench-config-dialog workbench-builder-dialog"
    >
      <el-alert
        v-if="dialogError"
        :title="dialogError"
        type="error"
        show-icon
        :closable="false"
        class="education-alert"
      />

      <div class="builder-toolbar">
        <div class="builder-toolbar-main">
          <div class="builder-toolbar-title">
            <span class="builder-toolbar-kicker">{{
              dialogMode === 'create' ? '新建工作台' : '搭建工作台'
            }}</span>
            <el-input
              v-model="form.workbenchName"
              class="builder-name-input"
              maxlength="80"
              placeholder="工作台名称"
            />
            <el-tag v-if="form.isDefault" type="success" size="small">默认</el-tag>
            <el-tag :type="form.status === 'active' ? 'success' : 'info'" size="small">{{
              form.status === 'active' ? '启用' : '停用'
            }}</el-tag>
          </div>
          <div class="builder-toolbar-meta">
            <span class="builder-code">{{ form.workbenchCode || '未填写编码' }}</span>
            <span>·</span>
            <span>{{ form.cards.length }} 张卡片</span>
            <span>·</span>
            <span v-if="form.roleIds.length">已绑定 {{ form.roleIds.length }} 个角色</span>
            <span v-else>未绑定角色（回退默认工作台）</span>
          </div>
        </div>
        <div class="builder-toolbar-actions">
          <el-button @click="basicVisible = !basicVisible">{{
            basicVisible ? '收起基础设置' : '基础设置'
          }}</el-button>
          <el-button :type="builderPreview ? 'warning' : 'default'" @click="toggleBuilderPreview">
            {{ builderPreview ? '退出预览' : '预览' }}
          </el-button>
          <el-button type="primary" :loading="submitting" @click="submit">{{
            dialogMode === 'create' ? '创建工作台' : '保存'
          }}</el-button>
        </div>
      </div>

      <div v-if="basicVisible" class="workbench-basic-panel">
        <div class="workbench-base-grid">
          <div class="workbench-field">
            <label class="workbench-field-label">工作台编码</label>
            <el-input
              v-model="form.workbenchCode"
              :disabled="dialogMode === 'edit'"
              placeholder="如 today-education，小写字母/数字/中划线，建后不可改"
            />
          </div>
          <div class="workbench-field">
            <label class="workbench-field-label">工作台名称</label>
            <el-input v-model="form.workbenchName" maxlength="80" placeholder="如 今日教务" />
          </div>
          <div class="workbench-field">
            <label class="workbench-field-label">状态</label>
            <el-select v-model="form.status">
              <el-option label="启用" value="active" />
              <el-option label="停用" value="disabled" />
            </el-select>
          </div>
          <div class="workbench-field">
            <label class="workbench-field-label">排序号</label>
            <el-input-number
              v-model="form.sortNo"
              :min="0"
              :max="9999"
              controls-position="right"
            />
          </div>
        </div>
        <div class="workbench-base-grid">
          <div class="workbench-field">
            <label class="workbench-field-label">默认工作台</label>
            <div class="workbench-switch-row">
              <el-switch v-model="form.isDefault" />
              <span class="workbench-switch-tip">未绑定角色时回退默认；同一时间只一个默认</span>
            </div>
          </div>
          <div class="workbench-field workbench-field-span3">
            <label class="workbench-field-label">绑定角色</label>
            <el-select
              v-model="form.roleIds"
              multiple
              filterable
              placeholder="选择一个或多个角色；不绑定时仅靠默认工作台兜底"
            >
              <el-option
                v-for="role in roleOptions"
                :key="role.id"
                :label="roleOptionLabel(role)"
                :value="role.id"
              />
            </el-select>
          </div>
        </div>
        <div class="workbench-base-grid">
          <div class="workbench-field workbench-field-span2">
            <label class="workbench-field-label">工作台说明</label>
            <el-input
              v-model="form.description"
              maxlength="500"
              placeholder="选填，说明这个工作台面向哪类角色、放什么内容"
            />
          </div>
          <div class="workbench-field workbench-field-span2">
            <label class="workbench-field-label">备注</label>
            <el-input v-model="form.remark" maxlength="500" placeholder="选填" />
          </div>
        </div>
      </div>

      <div
        class="workbench-builder-layout"
        :class="{ 'is-preview': builderPreview, 'has-basic': basicVisible && !builderPreview }"
      >
        <!-- 左：组件面板 -->
        <aside v-if="!builderPreview" class="builder-palette">
          <div class="builder-pane-head">
            <div class="builder-pane-title">组件面板</div>
            <span class="builder-pane-sub">{{ form.cards.length }} 张已用</span>
          </div>
          <el-input
            v-model="paletteKeyword"
            size="small"
            clearable
            :prefix-icon="Search"
            placeholder="搜索组件"
            class="builder-palette-search"
          />
          <div class="builder-palette-scroll">
            <div
              v-for="group in paletteGroups"
              :key="group.label"
              class="builder-palette-group"
            >
              <div class="builder-palette-group-title">{{ group.label }}</div>
              <div class="builder-palette-grid">
                <button
                  v-for="item in group.items"
                  :key="item.type"
                  type="button"
                  class="builder-palette-item"
                  draggable="true"
                  :title="item.description || item.label"
                  @dragstart="onPaletteDragStart(item.type, $event)"
                  @dragend="onBuilderDragEnd"
                  @click="addCardOfType(item.type)"
                >
                  <span class="builder-palette-icon">
                    <el-icon v-if="item.icon"><component :is="item.icon" /></el-icon>
                    <span v-else>{{ item.name.slice(0, 1) }}</span>
                  </span>
                  <span class="builder-palette-label">{{ item.name }}</span>
                  <span class="builder-palette-plus">+</span>
                </button>
              </div>
            </div>
            <div v-if="!paletteGroups.length" class="builder-hint">没有匹配的卡片组件</div>
          </div>
          <div class="builder-palette-foot">拖到画布任意位置，或点击直接追加到末尾</div>
        </aside>

        <!-- 中：所见即所得画布 -->
        <section class="builder-canvas-pane">
          <div class="builder-canvas-bar">
            <div class="builder-canvas-bar-title">
              <span class="builder-pane-title">{{ builderPreview ? '预览模式' : '画布' }}</span>
              <span class="builder-pane-sub">
                {{
                  builderPreview
                    ? '按当前配置与示例数据渲染，隐藏编辑控件'
                    : '拖动卡片调整位置，拖组件面板到画布任意位置插入'
                }}
              </span>
            </div>
            <div class="builder-canvas-bar-actions">
              <el-tag size="small" effect="plain">{{ form.cards.length }} 张</el-tag>
              <el-button
                v-if="!builderPreview && form.cards.length"
                size="small"
                text
                type="primary"
                @click="addCard()"
                >+ 空白卡片</el-button
              >
            </div>
          </div>

          <div
            class="dashboard-grid builder-canvas"
            :class="{ 'is-preview': builderPreview, 'is-empty': !form.cards.length }"
            @dragover.prevent="onCanvasDragOver"
            @drop.prevent="onCanvasDrop()"
          >
            <template v-if="!form.cards.length">
              <div class="builder-canvas-empty">
                <div class="builder-empty-icon">＋</div>
                <div class="builder-empty-title">从左侧拖入组件开始搭建</div>
                <div class="builder-hint">
                  也可以点击左侧组件卡片，或点上方「空白卡片」手动配置
                </div>
              </div>
            </template>
            <template v-else>
              <article
                v-for="(card, index) in form.cards"
                :key="index"
                class="panel-card workbench-card builder-canvas-card"
                :class="[
                  {
                    'panel-card-wide': card.span === '2',
                    'panel-card-span3': card.span === '3',
                    'panel-card-full': card.span === 'full',
                    'workbench-card-stat': card.cardType === 'stat',
                    'is-selected': !builderPreview && selectedCardIndex === index,
                    'is-dragging': builderDraggingIndex === index,
                    'is-drop-before':
                      builderDropIndex === index && builderDropPosition === 'before',
                    'is-drop-after':
                      builderDropIndex === index && builderDropPosition === 'after',
                  },
                  cardSizeClassOf(card.settings?.size),
                ]"
                :title="
                  `${card.cardKey || '未设置卡片键'} · ${cardTypeLabel(card.cardType)} · ${spanLabel(card.span)} · ${cardSizeLabelOf(card.settings?.size)}`
                "
                :draggable="builderPreview ? 'false' : 'true'"
                @click="selectCard(index)"
                @dragstart="onCanvasCardDragStart(index, $event)"
                @dragover.prevent="onCanvasCardDragOver(index, $event)"
                @drop.prevent.stop="onCanvasCardDrop(index, $event)"
                @dragend="onBuilderDragEnd"
              >
                <div class="workbench-section-head builder-canvas-card-head">
                  <div class="builder-card-title-wrap">
                    <div class="panel-title">{{ card.cardName || '未命名卡片' }}</div>
                    <div v-if="previewHintOf(card)" class="education-context-text">
                      {{ previewHintOf(card) }}
                    </div>
                  </div>
                  <div class="workbench-card-actions" @click.stop>
                    <template v-if="builderPreview">
                      <el-button v-if="card.entryTo" link type="primary">{{
                        card.entryLabel || '查看'
                      }}</el-button>
                    </template>
                    <template v-else>
                      <el-button
                        text
                        circle
                        size="small"
                        title="编辑卡片"
                        :icon="Edit"
                        @click="selectCard(index)"
                      />
                      <el-button
                        text
                        circle
                        size="small"
                        type="danger"
                        title="删除卡片"
                        :icon="Delete"
                        @click="removeCard(index)"
                      />
                    </template>
                  </div>
                </div>
                <div
                  v-if="previewComponentOf(card)"
                  class="workbench-card-body builder-canvas-card-body"
                >
                  <component
                    :is="previewComponentOf(card)"
                    :data="previewDataOf(card)"
                    :config="previewConfigOf(card)"
                    :entry="previewEntryOf(card)"
                  />
                </div>
                <div v-else class="education-empty">
                  未登记的卡片类型：{{ card.cardType || '未选择' }}
                </div>
                <div v-if="!builderPreview" class="builder-card-foot">
                  <span class="builder-card-data-mode"
                    >{{ spanLabel(card.span) }} · {{ dataModeLabel(card.dataMode) }}</span
                  >
                  <span v-if="card.dataMode === 'adapter'" class="builder-card-source">
                    {{ card.adapter || '未选取数器' }}
                  </span>
                  <span v-else-if="card.dataMode === 'request'" class="builder-card-source">
                    {{ (card.method || 'GET').toUpperCase() }} {{ card.endpointe || '未填接口' }}
                  </span>
                  <span v-else class="builder-card-source">不请求数据</span>
                  <span class="builder-card-count">#{{ index + 1 }}</span>
                </div>
              </article>
              <div
                v-if="!builderPreview && !!builderDragSource"
                class="builder-canvas-drop-tail"
                :class="{ 'is-active': builderDropIndex === form.cards.length }"
                @dragover.prevent="onTailDragOver"
                @drop.prevent.stop="onCanvasDrop()"
              >
                拖到这里追加到末尾
              </div>
            </template>
          </div>
        </section>

        <!-- 右：属性面板 -->
        <aside v-if="!builderPreview" class="builder-inspector">
          <div class="builder-pane-head">
            <div>
              <div class="builder-pane-title">
                {{ hasSelectedCard ? '卡片属性' : '属性面板' }}
              </div>
              <span class="builder-pane-sub">
                {{
                  hasSelectedCard
                    ? (edingCard.cardName || edingCard.cardKey || '未命名卡片') + ' · ' + cardTypeLabel(edingCard.cardType)
                    : '选中画布中的卡片后在这里编辑'
                }}
              </span>
            </div>
            <div v-if="hasSelectedCard" class="builder-inspector-head-actions">
              <el-button
                text
                size="small"
                :disabled="selectedCardIndex === 0"
                @click="moveCard(selectedCardIndex, -1)"
                >前移</el-button
              >
              <el-button
                text
                size="small"
                :disabled="selectedCardIndex >= form.cards.length - 1"
                @click="moveCard(selectedCardIndex, 1)"
                >后移</el-button
              >
              <el-tag size="small" effect="plain">{{ spanLabel(edingCard.span) }}</el-tag>
            </div>
          </div>

          <div v-if="hasSelectedCard" class="builder-inspector-scroll">
            <div class="workbench-preview-summary builder-card-summary">
              {{ cardSummary(edingCard) }}
            </div>

            <!-- 基础 -->
            <div class="workbench-editor-section">
              <div class="workbench-editor-section-title">卡片基础</div>
              <div class="workbench-card-grid">
                <div class="workbench-field">
                  <label class="workbench-field-label">卡片键</label>
                  <el-input v-model="edingCard.cardKey" placeholder="唯一键，如 today-lessons" />
                </div>
                <div class="workbench-field">
                  <label class="workbench-field-label">卡片名称</label>
                  <el-input v-model="edingCard.cardName" placeholder="展示标题" />
                </div>
                <div class="workbench-field">
                  <label class="workbench-field-label">卡片类型</label>
                  <el-select
                    :model-value="edingCard.cardType"
                    @update:model-value="(value: string) => changeCardType(edingCard, value)"
                  >
                    <el-option
                      v-for="option in cardTypeChoices"
                      :key="option.value"
                      :label="option.label"
                      :value="option.value"
                    />
                  </el-select>
                </div>
                <div class="workbench-field">
                  <label class="workbench-field-label">默认宽度档</label>
                  <el-select v-model="edingCard.span">
                    <el-option label="单列（1/4 行）" value="1" />
                    <el-option label="双列（半行）" value="2" />
                    <el-option label="三列（3/4 行）" value="3" />
                    <el-option label="整行（满宽）" value="full" />
                  </el-select>
                </div>
                <div class="workbench-field">
                  <label class="workbench-field-label">状态</label>
                  <el-select v-model="edingCard.status">
                    <el-option label="启用" value="active" />
                    <el-option label="停用" value="disabled" />
                  </el-select>
                </div>
                <div class="workbench-field">
                  <label class="workbench-field-label">排序号</label>
                  <el-input-number
                    v-model="edingCard.sortNo"
                    :min="0"
                    :max="9999"
                    controls-position="right"
                  />
                </div>
              </div>
              <div v-if="edingCard.configError" class="workbench-card-tips is-error">
                原配置 JSON 不合法（{{ edingCard.configError }}），保存时会按当前可视图表单重建。
              </div>
            </div>

            <!-- 样式专属设置 -->
            <div class="workbench-editor-section">
              <div class="workbench-editor-section-title">卡片样式设置 settings</div>
              <div class="workbench-card-tips">{{ cardTypeDescriptionOf(edingCard) }}</div>
              <div v-if="!cardTypeFieldsOf(edingCard).length" class="workbench-card-tips">
                该卡片类型没有专属 settings 字段。
              </div>
              <div v-else class="workbench-settings-grid">
                <div
                  v-for="field in cardTypeFieldsOf(edingCard)"
                  :key="field.key"
                  class="workbench-field"
                  :class="{
                    'workbench-field-wide': field.kind === 'textarea' || field.kind === 'items',
                  }"
                >
                  <label class="workbench-field-label">{{ field.label }}</label>
                  <el-input
                    v-if="field.kind === 'text'"
                    :model-value="settingTextOf(edingCard, field.key)"
                    :placeholder="field.placeholder || ''"
                    @update:model-value="
                      (value: string) => setSettingValue(edingCard, field.key, value)
                    "
                  />
                  <el-input
                    v-else-if="field.kind === 'textarea'"
                    type="textarea"
                    :rows="3"
                    :model-value="settingTextOf(edingCard, field.key)"
                    :placeholder="field.placeholder || ''"
                    @update:model-value="
                      (value: string) => setSettingValue(edingCard, field.key, value)
                    "
                  />
                  <el-input-number
                    v-else-if="field.kind === 'number'"
                    :model-value="settingNumberOf(edingCard, field.key)"
                    :placeholder="field.placeholder || ''"
                    @update:model-value="
                      (value: number) => setSettingValue(edingCard, field.key, value)
                    "
                  />
                  <el-switch
                    v-else-if="field.kind === 'switch'"
                    :model-value="settingSwitchOf(edingCard, field.key)"
                    @update:model-value="
                      (value: boolean) => setSettingValue(edingCard, field.key, value)
                    "
                  />
                  <el-select
                    v-else-if="field.kind === 'select'"
                    :model-value="settingTextOf(edingCard, field.key)"
                    clearable
                    @update:model-value="
                      (value: string) => setSettingValue(edingCard, field.key, value)
                    "
                  >
                    <el-option
                      v-for="option in field.options || []"
                      :key="option.value"
                      :label="option.label"
                      :value="option.value"
                    />
                  </el-select>
                  <div v-else-if="field.kind === 'items'" class="workbench-items-editor">
                    <div
                      v-if="settingItemsOf(edingCard, field.key).length === 0"
                      class="workbench-card-tips"
                    >
                      {{ field.placeholder || '还没有条目' }}
                    </div>
                    <div v-else class="workbench-items-list">
                      <div
                        v-for="(item, itemIndex) in settingItemsOf(edingCard, field.key)"
                        :key="itemIndex"
                        class="workbench-item-edit"
                      >
                        <div class="workbench-item-edit-head">
                          <strong
                            >条目 {{ itemIndex + 1 }}：{{
                              item.label || item.to || '未配置'
                            }}</strong
                          >
                          <div class="workbench-card-edit-actions">
                            <el-button
                              text
                              size="small"
                              :disabled="itemIndex === 0"
                              @click="moveSettingItem(edingCard, field.key, itemIndex, -1)"
                              >上移</el-button
                            >
                            <el-button
                              text
                              size="small"
                              :disabled="
                                itemIndex >= settingItemsOf(edingCard, field.key).length - 1
                              "
                              @click="moveSettingItem(edingCard, field.key, itemIndex, 1)"
                              >下移</el-button
                            >
                            <el-button
                              text
                              type="danger"
                              size="small"
                              @click="removeSettingItem(edingCard, field.key, itemIndex)"
                              >删除</el-button
                            >
                          </div>
                        </div>
                        <div class="workbench-item-fields">
                          <div
                            v-for="itemField in itemFieldsOf(field)"
                            :key="itemField.key"
                            class="workbench-field"
                          >
                            <label class="workbench-field-label">{{ itemField.label }}</label>
                            <el-input
                              v-if="itemField.kind !== 'select'"
                              :model-value="
                                settingItemFieldTextOf(
                                  edingCard,
                                  field.key,
                                  itemIndex,
                                  itemField.key
                                )
                              "
                              :placeholder="itemField.placeholder || ''"
                              @update:model-value="
                                (value: string) =>
                                  setSettingItemField(
                                    edingCard,
                                    field.key,
                                    itemIndex,
                                    itemField.key,
                                    value
                                  )
                              "
                            />
                            <el-select
                              v-else
                              :model-value="
                                settingItemFieldTextOf(
                                  edingCard,
                                  field.key,
                                  itemIndex,
                                  itemField.key
                                )
                              "
                              @update:model-value="
                                (value: string) =>
                                  setSettingItemField(
                                    edingCard,
                                    field.key,
                                    itemIndex,
                                    itemField.key,
                                    value
                                  )
                              "
                            >
                              <el-option
                                v-for="option in itemField.options || []"
                                :key="option.value"
                                :label="option.label"
                                :value="option.value"
                              />
                            </el-select>
                          </div>
                        </div>
                      </div>
                    </div>
                    <el-button
                      size="small"
                      type="primary"
                      plain
                      @click="addSettingItem(edingCard, field)"
                      >添加条目</el-button
                    >
                  </div>
                </div>
              </div>
            </div>

            <!-- 数据来源 -->
            <div class="workbench-editor-section">
              <div class="workbench-editor-section-title">数据来源 data</div>
              <div class="workbench-field">
                <label class="workbench-field-label">取数方式 data.mode</label>
                <el-radio-group v-model="edingCard.dataMode" size="small">
                  <el-radio value="none">静态（不请求数据）</el-radio>
                  <el-radio value="adapter">命名取数器</el-radio>
                  <el-radio value="request">站内接口请求</el-radio>
                </el-radio-group>
                <div class="workbench-card-tips">
                  静态：卡片直接画 settings 里的内容；命名取数器：业务模块注册的聚合取数能力；
                  站内接口请求：填接口路径与参数，返回体原样交给卡片。
                </div>
              </div>

              <template v-if="edingCard.dataMode === 'adapter'">
                <div class="workbench-field">
                  <label class="workbench-field-label">取数器 data.adapter</label>
                  <el-select
                    :model-value="edingCard.adapter"
                    filterable
                    clearable
                    placeholder="选择模块注册的取数器"
                    @update:model-value="(value: string) => setAdapterOf(edingCard, value)"
                  >
                    <el-option
                      v-for="option in adapterChoices"
                      :key="option.value"
                      :label="option.label"
                      :value="option.value"
                    />
                  </el-select>
                  <div v-if="adapterDefinitionOf(edingCard)" class="workbench-adapter-info">
                    <div class="workbench-adapter-name">
                      {{ adapterDefinitionOf(edingCard)?.label }}（{{
                        adapterDefinitionOf(edingCard)?.name
                      }}）
                    </div>
                    <div class="workbench-card-tips">
                      {{ adapterDefinitionOf(edingCard)?.description || '' }}
                    </div>
                    <div v-if="adapterParamsOf(edingCard).length" class="workbench-card-tips">
                      取数器声明参数：{{ adapterParamsLine(edingCard) }}
                    </div>
                  </div>
                </div>
              </template>

              <template v-else-if="edingCard.dataMode === 'request'">
                <div class="workbench-card-grid">
                  <div class="workbench-field workbench-field-span2">
                    <label class="workbench-field-label">接口路径 data.endpointe</label>
                    <el-input
                      v-model="edingCard.endpointe"
                      placeholder="/education/classes/count"
                    />
                    <div class="workbench-card-tips">
                      站内相对路径（相对 /api），必须以 / 开头；后端校验合法性。
                    </div>
                  </div>
                  <div class="workbench-field">
                    <label class="workbench-field-label">请求方法 data.method</label>
                    <el-select v-model="edingCard.method">
                      <el-option label="GET" value="GET" />
                      <el-option label="POST" value="POST" />
                    </el-select>
                  </div>
                </div>
              </template>

              <div v-if="edingCard.dataMode !== 'none'" class="workbench-field">
                <div class="workbench-params-head">
                  <label class="workbench-field-label">取数参数 data.params</label>
                  <el-button text type="primary" size="small" @click="addDataParam(edingCard)"
                    >+ 添加参数</el-button
                  >
                </div>
                <div v-if="edingCard.dataParams.length === 0" class="workbench-card-tips">
                  还没有参数；取数器参数可点下方快捷项补齐，也可以手填任意参数。
                </div>
                <div v-else class="workbench-param-rows">
                  <div
                    v-for="(pair, pairIndex) in edingCard.dataParams"
                    :key="pairIndex"
                    class="workbench-kv-row"
                  >
                    <el-input v-model="pair.key" size="small" placeholder="参数名，如 date" />
                    <el-input v-model="pair.value" size="small" placeholder="值或占位" />
                    <el-button
                      text
                      type="danger"
                      size="small"
                      @click="removeDataParam(edingCard, pairIndex)"
                      >删除</el-button
                    >
                  </div>
                </div>
                <div
                  v-if="paramsSuggestionsOf(edingCard).length"
                  class="workbench-param-suggestions"
                >
                  <span class="workbench-card-tips">取数器参数：</span>
                  <el-button
                    v-for="suggestion in paramsSuggestionsOf(edingCard)"
                    :key="suggestion.name"
                    text
                    plain
                    size="small"
                    @click="addParamSuggestion(edingCard, suggestion)"
                    >+ {{ suggestion.name }}（{{ suggestion.label }}）</el-button
                  >
                </div>
                <div class="workbench-card-tips">{{ contextParamTip }}</div>
              </div>
            </div>

            <!-- 跳转入口 -->
            <div class="workbench-editor-section">
              <div class="workbench-editor-section-title">跳转入口 entry</div>
              <div class="workbench-card-grid">
                <div class="workbench-field workbench-field-span2">
                  <label class="workbench-field-label">入口按钮文案 entry.label</label>
                  <el-input
                    v-model="edingCard.entryLabel"
                    placeholder="如 去处理；留空则用默认「查看」"
                  />
                </div>
                <div class="workbench-field">
                  <label class="workbench-field-label">跳转路径 entry.to</label>
                  <el-input v-model="edingCard.entryTo" placeholder="如 /schedule" />
                </div>
              </div>
              <div class="workbench-field">
                <div class="workbench-params-head">
                  <label class="workbench-field-label">跳转查询参数 entry.query</label>
                  <el-button text type="primary" size="small" @click="addEntryQuery(edingCard)"
                    >+ 添加查询参数</el-button
                  >
                </div>
                <div v-if="edingCard.entryQuery.length === 0" class="workbench-card-tips">
                  没有查询参数；路径可直接跳转。
                </div>
                <div v-else class="workbench-param-rows">
                  <div
                    v-for="(pair, pairIndex) in edingCard.entryQuery"
                    :key="pairIndex"
                    class="workbench-kv-row"
                  >
                    <el-input v-model="pair.key" size="small" placeholder="参数名，如 tab" />
                    <el-input v-model="pair.value" size="small" placeholder="值或占位" />
                    <el-button
                      text
                      type="danger"
                      size="small"
                      @click="removeEntryQuery(edingCard, pairIndex)"
                      >删除</el-button
                    >
                  </div>
                </div>
              </div>
              <div class="workbench-card-tips">
                卡片头部右上角会按这里生成入口按钮；列表条目的 to / query 优先于卡片入口。
              </div>
            </div>
          </div>
          <div v-else class="builder-inspector-empty">
            <div class="education-empty">
              点击画布中的卡片查看和编辑内容；也可以从左侧拖入新组件。
            </div>
          </div>
        </aside>
      </div>

      <template #footer>
        <div class="builder-footer">
          <span class="builder-footer-tip"
            >保存后立即对绑定角色生效；用户个人布局会按卡片键自动对齐，新增卡片会追加显示。</span
          >
          <div class="builder-footer-actions">
            <el-button @click="dialogVisible = false">取消</el-button>
            <el-button type="primary" :loading="submitting" @click="submit">{{
              dialogMode === 'create' ? '创建工作台' : '保存编辑'
            }}</el-button>
          </div>
        </div>
      </template>
    </el-dialog>
  </section>
</template>


<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Delete, Edit, Refresh, Search } from '@element-plus/icons-vue'
import TableFillBox from '@cornerstone/core/components/TableFillBox.vue'
import {
  createWorkbench,
  deleteWorkbench,
  fetchSystemRoles,
  fetchWorkbenches,
  updateWorkbench,
} from '@cornerstone/core/api/system'
import type {
  SystemRoleSummary,
  WorkbenchCardPayload,
  WorkbenchCardSummary,
  WorkbenchSummary,
} from '@cornerstone/core/api/system'
import {
  contributedWorkbenchContextParams,
  getWorkbenchCardType,
  getWorkbenchDataAdapter,
  workbenchCardTypeChoices,
  workbenchCardTypeDefinitions,
  workbenchDataAdapterChoices,
} from '@cornerstone/core/extension/module-extensions'
import type {
  WorkbenchCardTypeDefinition,
  WorkbenchDataAdapterDefinition,
} from '@cornerstone/core/extension/module-extensions'
// 副作用 import：登记底座内置的八种卡片样式，类型下拉、组件面板与预览才有可选值
import '@cornerstone/core/views/workbench/workbenchCardTypes'
import {
  cardSizeClassOf,
  cardSizeLabelOf,
} from '@cornerstone/core/views/workbench/workbenchDisplay'
import { toMessage, trimToUndefined, useSystemPermissions } from './shared'

/**
 * 工作台配置管理页：平台管理员维护工作台、卡片与角色绑定。
 *
 * <p>使用拖拽搭建器：左侧组件面板按卡片类型注册的 group/icon 分组，中间画布按运行时同一套
 * 四列网格与 span 档位渲染真实卡片，支持从面板拖入、画布内拖拽排序、编辑/删除与宽度标识，
 * 右侧属性面板按类型 fields 自动生成 settings 表单并配置 data/entry，顶部可切换纯预览模式。
 * 保存时由表单值重新组装成 configJson，并保留原配置未知字段。</p>
 */

interface KeyValueRow {
  key: string
  value: string
}

interface CardEditItem {
  cardKey: string
  cardName: string
  cardType: string
  span: string
  sortNo: number
  status: string
  remark: string
  /** 可视化编辑中的 settings 草稿（含原配置未识别字段，保存时保留） */
  settings: Record<string, any>
  dataMode: string
  adapter: string
  endpointe: string
  method: string
  dataParams: KeyValueRow[]
  entryLabel: string
  entryTo: string
  entryQuery: KeyValueRow[]
  /** 原配置对象：保留未知的顶层/data/entry 字段，避免可视化编辑丢配置 */
  originalConfig: Record<string, any>
  originalData: Record<string, any>
  originalEntry: Record<string, any>
  /** 原 configJson 解析失败时的提示（打开旧坏配置时显示，保存会按表单重建） */
  configError: string
}

interface WorkbenchForm {
  id: string
  workbenchCode: string
  workbenchName: string
  description: string
  isDefault: boolean
  status: string
  sortNo: number
  remark: string
  roleIds: string[]
  cards: CardEditItem[]
}

interface SettingItemFieldDefinition {
  key: string
  label: string
  kind: string
  options?: Array<{ label: string; value: string }>
  placeholder?: string
}

const permissions = useSystemPermissions()

const records = ref<WorkbenchSummary[]>([])
const loading = ref(false)
const pageError = ref('')
const roleOptions = ref<SystemRoleSummary[]>([])

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const dialogError = ref('')
const submitting = ref(false)
const selectedCardIndex = ref(-1)

/* ---------------- 搭建器状态（组件面板 / 画布拖拽 / 预览） ---------------- */

interface PaletteItem {
  type: string
  name: string
  label: string
  group: string
  description?: string
  icon?: any
}

interface PaletteGroup {
  label: string
  items: PaletteItem[]
}

type BuilderDragPayload =
  | { source: 'palette'; cardType: string }
  | { source: 'card'; index: number }

const DRAG_PAYLOAD_MIME = 'application/x-workbench-card'
const PALETTE_GROUP_ORDER = ['图表组件', '功能组件']

const basicVisible = ref(false)
const builderPreview = ref(false)
const paletteKeyword = ref('')
const builderDragSource = ref<BuilderDragPayload | null>(null)
const builderDraggingIndex = ref(-1)
const builderDropIndex = ref(-1)
const builderDropPosition = ref<'before' | 'after'>('before')

function emptyForm(): WorkbenchForm {
  return {
    id: '',
    workbenchCode: '',
    workbenchName: '',
    description: '',
    isDefault: false,
    status: 'active',
    sortNo: 10,
    remark: '',
    roleIds: [],
    cards: [],
  }
}

const form = ref<WorkbenchForm>(emptyForm())

const cardTypeChoices = computed(() => workbenchCardTypeChoices())
const adapterChoices = computed(() => workbenchDataAdapterChoices())

/** 组件面板展示名：去掉 label 里的英文类型后缀（如「指标卡 stat」→「指标卡」） */
function paletteNameOf(definition: WorkbenchCardTypeDefinition): string {
  const raw = (definition.label || definition.type || '').trim()
  const first = raw.split(/\s+/)[0]
  return first || raw
}

const paletteGroups = computed<PaletteGroup[]>(() => {
  const keyword = paletteKeyword.value.trim().toLowerCase()
  const groups = new Map<string, PaletteItem[]>()
  for (const definition of workbenchCardTypeDefinitions()) {
    const group = (definition.group || '通用卡片').trim() || '通用卡片'
    const text = [definition.label, definition.type, definition.description, group]
      .filter(Boolean)
      .join(' ')
      .toLowerCase()
    if (keyword && !text.includes(keyword)) {
      continue
    }
    const items = groups.get(group) || []
    items.push({
      type: definition.type,
      name: paletteNameOf(definition),
      label: definition.label,
      group,
      description: definition.description,
      icon: definition.icon,
    })
    groups.set(group, items)
  }
  const groupOrderOf = (label: string) => {
    const index = PALETTE_GROUP_ORDER.indexOf(label)
    return index < 0 ? 100 : index
  }
  return Array.from(groups.entries())
    .sort((a, b) => groupOrderOf(a[0]) - groupOrderOf(b[0]))
    .map(([label, items]) => ({ label, items }))
})

/** 未选中卡片时的兜底对象：模板统一按非空字段取，避免每处都写空值分支 */
const EMPTY_CARD: CardEditItem = {
  cardKey: '',
  cardName: '',
  cardType: '',
  span: '1',
  sortNo: 0,
  status: 'active',
  remark: '',
  settings: {},
  dataMode: 'none',
  adapter: '',
  endpointe: '',
  method: 'GET',
  dataParams: [],
  entryLabel: '',
  entryTo: '',
  entryQuery: [],
  originalConfig: {},
  originalData: {},
  originalEntry: {},
  configError: '',
}

const hasSelectedCard = computed(
  () => selectedCardIndex.value >= 0 && selectedCardIndex.value < form.value.cards.length
)

const edingCard = computed<CardEditItem>(
  () => form.value.cards[selectedCardIndex.value] || EMPTY_CARD
)

const contextParamTip = computed(() => {
  const items: Array<{ name: string; label: string }> = [
    { name: 'today', label: '今天日期（yyYY-MM-dd）' },
    { name: 'institutionId', label: '当前机构 id' },
    { name: 'userId', label: '当前账号 id' },
  ]
  for (const definition of contributedWorkbenchContextParams()) {
    items.push({ name: definition.name, label: definition.label })
  }
  const names = items.map((item) => `${item.name}（${item.label}）`).join('、')
  return `可用上下文占位（写在值里，运行时替换；格式为双大括号包裹参数名）：${names}`
})

async function loadWorkbenches() {
  loading.value = true
  pageError.value = ''
  try {
    records.value = await fetchWorkbenches()
  } catch (error) {
    records.value = []
    pageError.value = toMessage(error, '工作台配置加载失败')
  } finally {
    loading.value = false
  }
}

async function loadRoles() {
  try {
    roleOptions.value = await fetchSystemRoles()
  } catch {
    roleOptions.value = []
  }
}

function roleOptionLabel(role: SystemRoleSummary) {
  return role.roleName ? `${role.roleName}（${role.roleCode}）` : role.roleCode
}

function roleNames(roleIds: string[]) {
  if (!roleIds || roleIds.length === 0) {
    return '未绑定（回退默认工作台）'
  }
  return roleIds
    .map((id) => {
      const role = roleOptions.value.find((item) => String(item.id) === String(id))
      return role ? role.roleName || role.roleCode : `角色 #${id}`
    })
    .join('、')
}

/* ---------------- 配置对象与草稿互转 ---------------- */

function asObject(value: unknown): Record<string, any> {
  return value && typeof value === 'object' && !Array.isArray(value)
    ? (value as Record<string, any>)
    : {}
}

function parseConfigText(text?: string | null): {
  config: Record<string, any> | null
  error: string
} {
  if (!text || !text.trim()) {
    return { config: {}, error: '' }
  }
  try {
    const parsed = JSON.parse(text)
    if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
      return { config: parsed as Record<string, any>, error: '' }
    }
  } catch {
    /* 下方统一返回错误 */
  }
  return { config: null, error: '不是合法的 JSON 对象' }
}

function toKeyValueRows(value: unknown): KeyValueRow[] {
  const rows: KeyValueRow[] = []
  if (!value || typeof value !== 'object' || Array.isArray(value)) {
    return rows
  }
  for (const [key, item] of Object.entries(value as Record<string, unknown>)) {
    const text =
      item === null || item === undefined
        ? ''
        : typeof item === 'object'
          ? JSON.stringify(item)
          : String(item)
    rows.push({ key, value: text })
  }
  return rows
}

function rowsToObject(rows: KeyValueRow[]): Record<string, any> {
  const result: Record<string, any> = {}
  for (const row of rows || []) {
    const key = (row.key || '').trim()
    if (key) {
      result[key] = row.value ?? ''
    }
  }
  return result
}

function cardDraftFromSummary(card: WorkbenchCardSummary): CardEditItem {
  const parsed = parseConfigText(card.configJson)
  const originalConfig = parsed.config || {}
  const definition = getWorkbenchCardType(card.cardType)
  const defaults = definition?.defaultSettings ? definition.defaultSettings() : {}
  const settings = { ...defaults, ...asObject(originalConfig.settings) }
  const data = asObject(originalConfig.data)
  const entry = asObject(originalConfig.entry)
  const rawMode = typeof data.mode === 'string' && data.mode ? data.mode : 'none'
  const dataMode = ['none', 'adapter', 'request'].includes(rawMode) ? rawMode : 'none'
  const rawEndpoint =
    typeof data.endpointe === 'string'
      ? data.endpointe
      : typeof data.endpoint === 'string'
        ? data.endpoint
        : ''
  return {
    cardKey: card.cardKey,
    cardName: card.cardName,
    cardType: card.cardType,
    span: card.span || '1',
    sortNo: Number(card.sortNo ?? 0),
    status: card.status || 'active',
    remark: card.remark || '',
    settings,
    dataMode,
    adapter: typeof data.adapter === 'string' ? data.adapter : '',
    endpointe: rawEndpoint,
    method:
      typeof data.method === 'string' && data.method ? data.method.toUpperCase() : 'GET',
    dataParams: toKeyValueRows(data.params),
    entryLabel: typeof entry.label === 'string' ? entry.label : '',
    entryTo: typeof entry.to === 'string' ? entry.to : '',
    entryQuery: toKeyValueRows(entry.query),
    originalConfig,
    originalData: data,
    originalEntry: entry,
    configError: parsed.error,
  }
}

function newCardDraft(type = 'stat'): CardEditItem {
  const definition = getWorkbenchCardType(type)
  const settings = definition?.defaultSettings ? definition.defaultSettings() : {}
  const sameTypeCount = form.value.cards.filter((card) => card.cardType === type).length
  const cardName = definition ? `${paletteNameOf(definition)} ${sameTypeCount + 1}` : '新卡片'
  const defaultSpan =
    type === 'bar' || type === 'line' || type === 'pie' || type === 'timeline' ? '2' : '1'
  return {
    cardKey: nextCardKey(),
    cardName,
    cardType: type,
    span: defaultSpan,
    sortNo: 10,
    status: 'active',
    remark: '',
    settings,
    dataMode: 'none',
    adapter: '',
    endpointe: '',
    method: 'GET',
    dataParams: [],
    entryLabel: '',
    entryTo: '',
    entryQuery: [],
    originalConfig: {},
    originalData: {},
    originalEntry: {},
    configError: '',
  }
}

function cleanedSettings(card: CardEditItem): Record<string, any> {
  const result: Record<string, any> = {}
  for (const [key, value] of Object.entries(card.settings || {})) {
    if (value === null || value === undefined) {
      continue
    }
    if (typeof value === 'string') {
      if (value.trim()) {
        result[key] = value.trim()
      }
      continue
    }
    if (Array.isArray(value)) {
      const items: Array<Record<string, any>> = []
      for (const rawItem of value as unknown[]) {
        if (!rawItem || typeof rawItem !== 'object' || Array.isArray(rawItem)) {
          continue
        }
        const item: Record<string, any> = {}
        for (const [itemKey, itemValue] of Object.entries(rawItem as Record<string, any>)) {
          if (itemValue === null || itemValue === undefined) {
            continue
          }
          if (typeof itemValue === 'string') {
            if (itemValue.trim()) {
              item[itemKey] = itemValue.trim()
            }
            continue
          }
          item[itemKey] = itemValue
        }
        if (Object.keys(item).length > 0) {
          items.push(item)
        }
      }
      result[key] = items
      continue
    }
    result[key] = value
  }
  return result
}

/** 把可视化表单重新组装成 configJson 对应的对象；保留原配置未知的字段 */
function buildCardConfig(card: CardEditItem): Record<string, any> {
  const settings = cleanedSettings(card)

  const data: Record<string, any> = { ...(card.originalData || {}) }
  delete data.endpointe
  delete data.endpoint
  delete data.adapter
  delete data.method
  delete data.params
  data.mode = card.dataMode || 'none'
  if (card.dataMode === 'adapter') {
    data.adapter = (card.adapter || '').trim()
    const parameters = rowsToObject(card.dataParams)
    if (Object.keys(parameters).length > 0) {
      data.params = parameters
    }
  } else if (card.dataMode === 'request') {
    data.endpointe = (card.endpointe || '').trim()
    data.method = (card.method || 'GET').toUpperCase()
    const parameters = rowsToObject(card.dataParams)
    if (Object.keys(parameters).length > 0) {
      data.params = parameters
    }
  }

  const entry: Record<string, any> = { ...(card.originalEntry || {}) }
  delete entry.label
  delete entry.to
  delete entry.query
  const label = (card.entryLabel || '').trim()
  const to = (card.entryTo || '').trim()
  const query = rowsToObject(card.entryQuery)
  if (label) {
    entry.label = label
  }
  if (to) {
    entry.to = to
  }
  if (Object.keys(query).length > 0) {
    entry.query = query
  }

  const config: Record<string, any> = {
    ...(card.originalConfig || {}),
    settings,
    data,
  }
  if (Object.keys(entry).length > 0) {
    config.entry = entry
  } else {
    delete config.entry
  }
  return config
}

function cardConfigJson(card: CardEditItem): string {
  return JSON.stringify(buildCardConfig(card))
}

/* ---------------- 设置字段可视化辅助 ---------------- */

function cardTypeFieldsOf(card: CardEditItem): any[] {
  return getWorkbenchCardType(card.cardType)?.fields || []
}

function cardTypeDescriptionOf(card: CardEditItem): string {
  const definition = getWorkbenchCardType(card.cardType)
  if (!definition) {
    return '未登记的卡片类型；请确认业务模块是否已装配。'
  }
  return `${definition.label}：${definition.description || ''}`
}

function cardTypeLabel(type: string): string {
  const definition = getWorkbenchCardType(type)
  return definition?.label || type || '未选择类型'
}

function spanLabel(span: string): string {
  if (span === '2') {
    return '双列'
  }
  if (span === '3') {
    return '三列'
  }
  if (span === 'full') {
    return '整行'
  }
  return '单列'
}

function dataModeLabel(mode: string): string {
  if (mode === 'adapter') {
    return '取数器'
  }
  if (mode === 'request') {
    return '接口请求'
  }
  return '静态'
}

function settingTextOf(card: CardEditItem, key: string): string {
  const value = (card.settings || {})[key]
  return value === null || value === undefined ? '' : String(value)
}

function settingNumberOf(card: CardEditItem, key: string): number {
  const value = Number((card.settings || {})[key] ?? 0)
  return Number.isFinite(value) ? value : 0
}

function settingSwitchOf(card: CardEditItem, key: string): boolean {
  return (card.settings || {})[key] === true
}

function setSettingValue(card: CardEditItem, key: string, value: unknown) {
  card.settings = { ...(card.settings || {}), [key]: value }
}

function settingItemsOf(card: CardEditItem, key: string): Array<Record<string, any>> {
  const raw = (card.settings || {})[key]
  return Array.isArray(raw) ? (raw as Array<Record<string, any>>) : []
}

function setSettingItems(card: CardEditItem, key: string, items: Array<Record<string, any>>) {
  card.settings = { ...(card.settings || {}), [key]: items }
}

function itemFieldsOf(field: unknown): SettingItemFieldDefinition[] {
  const raw = (field as { itemFields?: SettingItemFieldDefinition[] })?.itemFields
  return Array.isArray(raw) ? (raw as SettingItemFieldDefinition[]) : []
}

function settingItemFieldTextOf(
  card: CardEditItem,
  key: string,
  itemIndex: number,
  fieldKey: string
): string {
  const item = settingItemsOf(card, key)[itemIndex] || {}
  const value = item[fieldKey]
  return value === null || value === undefined ? '' : String(value)
}

function setSettingItemField(
  card: CardEditItem,
  key: string,
  itemIndex: number,
  fieldKey: string,
  value: string
) {
  const items = settingItemsOf(card, key).map((item) => ({ ...item }))
  if (!items[itemIndex]) {
    return
  }
  items[itemIndex] = { ...items[itemIndex], [fieldKey]: value }
  setSettingItems(card, key, items)
}

function addSettingItem(card: CardEditItem, field: unknown) {
  const definition = field as SettingItemFieldDefinition & {
    key: string
    itemFields?: SettingItemFieldDefinition[]
  }
  const empty: Record<string, any> = {}
  for (const itemField of itemFieldsOf(definition)) {
    empty[itemField.key] = ''
  }
  setSettingItems(card, definition.key, [...settingItemsOf(card, definition.key), empty])
}

function removeSettingItem(card: CardEditItem, key: string, itemIndex: number) {
  const items = [...settingItemsOf(card, key)]
  items.splice(itemIndex, 1)
  setSettingItems(card, key, items)
}

function moveSettingItem(
  card: CardEditItem,
  key: string,
  itemIndex: number,
  offset: -1 | 1
) {
  const items = [...settingItemsOf(card, key)]
  const target = itemIndex + offset
  if (target < 0 || target >= items.length) {
    return
  }
  const [moved] = items.splice(itemIndex, 1)
  items.splice(target, 0, moved)
  setSettingItems(card, key, items)
}

function changeCardType(card: CardEditItem, type: string) {
  if (!type || type === card.cardType) {
    return
  }
  const previous = card.settings || {}
  const definition = getWorkbenchCardType(type)
  const next: Record<string, any> = {}
  for (const field of definition?.fields || []) {
    if (field.key in previous) {
      next[field.key] = previous[field.key]
    }
  }
  const defaults = definition?.defaultSettings ? definition.defaultSettings() : {}
  card.cardType = type
  card.settings = { ...defaults, ...next }
}

/* ---------------- 取数配置可视化辅助 ---------------- */

function setAdapterOf(card: CardEditItem, value: string) {
  card.adapter = value
  if (value && card.dataParams.length === 0) {
    fillAdapterParams(card)
  }
}

function adapterDefinitionOf(card: CardEditItem): WorkbenchDataAdapterDefinition | null {
  if (!card.adapter) {
    return null
  }
  return getWorkbenchDataAdapter(card.adapter) || null
}

function adapterParamsOf(
  card: CardEditItem
): Array<{ name: string; label: string; placeholder?: string; defaultValue?: string }> {
  return adapterDefinitionOf(card)?.params || []
}

function adapterParamsLine(card: CardEditItem): string {
  return adapterParamsOf(card)
    .map((param) => `${param.name}（${param.label}）`)
    .join('、')
}

function paramsSuggestionsOf(
  card: CardEditItem
): Array<{ name: string; label: string; placeholder?: string; defaultValue?: string }> {
  if (card.dataMode !== 'adapter') {
    return []
  }
  const existing = new Set(
    card.dataParams.map((row) => (row.key || '').trim()).filter((key) => Boolean(key))
  )
  return adapterParamsOf(card).filter((param) => !existing.has(param.name))
}

function fillAdapterParams(card: CardEditItem) {
  const rows = [...card.dataParams]
  for (const param of adapterParamsOf(card)) {
    if (!rows.some((row) => (row.key || '').trim() === param.name)) {
      rows.push({
        key: param.name,
        value: param.defaultValue ?? param.placeholder ?? '',
      })
    }
  }
  card.dataParams = rows
}

function addParamSuggestion(
  card: CardEditItem,
  suggestion: { name: string; label: string; placeholder?: string; defaultValue?: string }
) {
  if (card.dataParams.some((row) => (row.key || '').trim() === suggestion.name)) {
    return
  }
  card.dataParams = [
    ...card.dataParams,
    {
      key: suggestion.name,
      value: suggestion.defaultValue ?? suggestion.placeholder ?? '',
    },
  ]
}

function addDataParam(card: CardEditItem) {
  card.dataParams = [...card.dataParams, { key: '', value: '' }]
}

function removeDataParam(card: CardEditItem, index: number) {
  const next = [...card.dataParams]
  next.splice(index, 1)
  card.dataParams = next
}

function addEntryQuery(card: CardEditItem) {
  card.entryQuery = [...card.entryQuery, { key: '', value: '' }]
}

function removeEntryQuery(card: CardEditItem, index: number) {
  const next = [...card.entryQuery]
  next.splice(index, 1)
  card.entryQuery = next
}

/* ---------------- 摘要、预览与校验 ---------------- */

function describeQuery(query?: Record<string, any> | null): string {
  if (!query || typeof query !== 'object') {
    return ''
  }
  const parts: string[] = []
  for (const [key, value] of Object.entries(query)) {
    parts.push(`${key}=${String(value ?? '')}`)
  }
  return parts.join('&')
}

function cardSummary(card: CardEditItem): string {
  const parts: string[] = []
  const query = rowsToObject(card.entryQuery)
  const queryText = Object.keys(query).length > 0 ? `?${describeQuery(query)}` : ''
  if (card.dataMode === 'adapter') {
    const definition = adapterDefinitionOf(card)
    const parameters = rowsToObject(card.dataParams)
    const paramText =
      Object.keys(parameters).length > 0 ? ` · 参数 ${JSON.stringify(parameters)}` : ''
    parts.push(
      `取数：取数器 ${definition?.label || '未登记'}（${card.adapter || '未填'}）${paramText}`
    )
  } else if (card.dataMode === 'request') {
    const parameters = rowsToObject(card.dataParams)
    const paramText =
      Object.keys(parameters).length > 0 ? ` · 参数 ${JSON.stringify(parameters)}` : ''
    parts.push(
      `取数：请求 ${(card.method || 'GET').toUpperCase()} ${
        (card.endpointe || '').trim() || '未填'
      }${paramText}`
    )
  } else {
    parts.push('取数：静态（不请求接口）')
  }
  if ((card.entryTo || '').trim()) {
    const label = (card.entryLabel || '').trim()
    parts.push(`入口：${label ? `${label} → ` : ''}${card.entryTo.trim()}${queryText}`)
  } else {
    parts.push('入口：无页内跳转按钮')
  }
  return parts.join('　｜　')
}

function previewComponentOf(card: CardEditItem): any {
  return getWorkbenchCardType(card.cardType)?.component || null
}

function previewHintOf(card: CardEditItem): string {
  const description = (card.settings || {}).description
  return typeof description === 'string' ? description : ''
}

function previewConfigOf(card: CardEditItem): Record<string, any> {
  return buildCardConfig(card)
}

function previewEntryOf(card: CardEditItem): {
  label?: string
  to?: string
  query?: Record<string, any>
} {
  const entry: { label?: string; to?: string; query?: Record<string, any> } = {}
  if ((card.entryLabel || '').trim()) {
    entry.label = card.entryLabel.trim()
  }
  if ((card.entryTo || '').trim()) {
    entry.to = card.entryTo.trim()
  }
  const query = rowsToObject(card.entryQuery)
  if (Object.keys(query).length > 0) {
    entry.query = query
  }
  return entry
}

function sampleWithPath(path: string): Record<string, any> {
  const result: Record<string, any> = { hint: '示例说明（取数结果里的提示）' }
  const trimmed = (path || '').trim()
  if (!trimmed) {
    result.value = 12
    return result
  }
  const steps = trimmed.split('.')
  let current: Record<string, any> = result
  for (let i = 0; i < steps.length - 1; i++) {
    if (!current[steps[i]] || typeof current[steps[i]] !== 'object') {
      current[steps[i]] = {}
    }
    current = current[steps[i]] as Record<string, any>
  }
  current[steps[steps.length - 1]] = 12
  return result
}

function previewDataOf(card: CardEditItem): unknown {
  if (card.cardType === 'stat') {
    const valueField = (card.settings || {}).valueField
    return sampleWithPath(typeof valueField === 'string' ? valueField : '')
  }
  if (card.cardType === 'list') {
    return [
      {
        key: 'sample-1',
        title: '示例条目一',
        text: '条目的说明或进度由取数结果填入',
        meta: '去处理',
      },
      {
        key: 'sample-2',
        title: '示例条目二',
        text: '列表卡逐条展示，每项可带 to / query',
        meta: '查看',
      },
    ]
  }
  if (card.cardType === 'timeline') {
    return [
      {
        key: 'sample-1',
        time: '09:00-10:30',
        title: '示例课次',
        tag: { label: '已排课', type: 'warning' },
        text: '示例教师 / 示例教室',
        progress: '已点 2 / 应到 4',
      },
      {
        key: 'sample-2',
        time: '10:45-12:15',
        title: '示例课次二',
        tag: { label: '已结课', type: 'success' },
        text: '示例教师 / 示例教室',
        progress: '已点 4 / 应到 4',
      },
    ]
  }
  if (card.cardType === 'kv') {
    return [
      { key: 'sample-1', label: '示例指标一', value: '示例值' },
      { key: 'sample-2', label: '示例指标二', value: 12 },
    ]
  }
  if (card.cardType === 'bar') {
    return [
      { label: '示例分类 A', value: 32 },
      { label: '示例分类 B', value: 24 },
      { label: '示例分类 C', value: 18 },
      { label: '示例分类 D', value: 9 },
    ]
  }
  if (card.cardType === 'line') {
    return {
      labels: ['周一', '周二', '周三', '周四', '周五', '周六', '周日'],
      series: [
        { name: '序列一', values: [12, 18, 15, 22, 26, 20, 28] },
        { name: '序列二', values: [8, 12, 14, 18, 20, 19, 24] },
      ],
    }
  }
  if (card.cardType === 'pie') {
    return [
      { label: '已排课', value: 42 },
      { label: '待点名', value: 18 },
      { label: '已结课', value: 26 },
      { label: '已取消', value: 6 },
    ]
  }
  return null
}

/* ---------------- 打开 / 关闭 ---------------- */

function clearBuilderDrag() {
  builderDragSource.value = null
  builderDraggingIndex.value = -1
  builderDropIndex.value = -1
  builderDropPosition.value = 'before'
}

function resetBuilderState() {
  builderPreview.value = false
  paletteKeyword.value = ''
  clearBuilderDrag()
}

function openCreateDialog() {
  form.value = emptyForm()
  form.value.sortNo = (records.value.length + 1) * 10
  selectedCardIndex.value = -1
  dialogMode.value = 'create'
  dialogError.value = ''
  basicVisible.value = true
  resetBuilderState()
  dialogVisible.value = true
}

function openEditDialog(row: WorkbenchSummary) {
  form.value = {
    id: row.id,
    workbenchCode: row.workbenchCode,
    workbenchName: row.workbenchName,
    description: row.description || '',
    isDefault: row.isDefault === true,
    status: row.status || 'active',
    sortNo: Number(row.sortNo ?? 0),
    remark: row.remark || '',
    roleIds: (row.roleIds || []).map((id) => String(id)),
    cards: (row.cards || []).map(cardDraftFromSummary),
  }
  selectedCardIndex.value = form.value.cards.length > 0 ? 0 : -1
  dialogMode.value = 'edit'
  dialogError.value = ''
  basicVisible.value = false
  resetBuilderState()
  dialogVisible.value = true
}

function selectCard(index: number) {
  if (index >= 0 && index < form.value.cards.length) {
    selectedCardIndex.value = index
  }
}

function toggleBuilderPreview() {
  builderPreview.value = !builderPreview.value
  clearBuilderDrag()
}

/* ---------------- 卡片编排 ---------------- */

function nextCardKey(): string {
  let index = form.value.cards.length + 1
  while (form.value.cards.some((card) => card.cardKey === `card-${index}`)) {
    index++
  }
  return `card-${index}`
}

/** 顺序变化后按位置重排排序号（保存在提交时按这里的顺序写回库里） */
function applyCardOrder(cards: CardEditItem[]) {
  cards.forEach((card, cardIndex) => {
    card.sortNo = (cardIndex + 1) * 10
  })
  form.value.cards = cards
}

function insertCardAt(draft: CardEditItem, insertAt: number) {
  const next = [...form.value.cards]
  const index = Math.max(0, Math.min(insertAt, next.length))
  next.splice(index, 0, draft)
  applyCardOrder(next)
  selectedCardIndex.value = index
}

function addCardOfType(type: string) {
  if (!getWorkbenchCardType(type)) {
    return
  }
  const draft = newCardDraft(type)
  insertCardAt(draft, form.value.cards.length)
}

function addCard() {
  addCardOfType('stat')
}

function removeCard(index: number) {
  if (index < 0 || index >= form.value.cards.length) {
    return
  }
  const next = [...form.value.cards]
  next.splice(index, 1)
  applyCardOrder(next)
  if (next.length === 0) {
    selectedCardIndex.value = -1
  } else if (selectedCardIndex.value >= next.length) {
    selectedCardIndex.value = next.length - 1
  } else if (selectedCardIndex.value > index) {
    selectedCardIndex.value = selectedCardIndex.value - 1
  }
  clearBuilderDrag()
}

/** 上移/下移后顺带重排排序号，保存在提交时按这里的顺序写回库里 */
function moveCard(index: number, offset: -1 | 1) {
  const target = index + offset
  if (target < 0 || target >= form.value.cards.length) {
    return
  }
  const next = [...form.value.cards]
  const [moved] = next.splice(index, 1)
  next.splice(target, 0, moved)
  applyCardOrder(next)
  if (selectedCardIndex.value === index) {
    selectedCardIndex.value = target
  } else if (selectedCardIndex.value === target) {
    selectedCardIndex.value = index
  }
}

/* ---------------- 搭建器拖拽 ---------------- */

function writeDragPayload(event: DragEvent, payload: BuilderDragPayload) {
  builderDragSource.value = payload
  try {
    event.dataTransfer?.setData(DRAG_PAYLOAD_MIME, JSON.stringify(payload))
    event.dataTransfer?.setData('text/plain', JSON.stringify(payload))
  } catch {
    /* 个别环境不支持自定义 MIME，拖拽状态仍由内存中的 builderDragSource 兜底 */
  }
}

function onPaletteDragStart(cardType: string, event: DragEvent) {
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'copy'
  }
  writeDragPayload(event, { source: 'palette', cardType })
}

function onCanvasCardDragStart(index: number, event: DragEvent) {
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'move'
  }
  builderDraggingIndex.value = index
  writeDragPayload(event, { source: 'card', index })
}

function dropPositionOf(event: DragEvent, target: Element | null): 'before' | 'after' {
  if (!target) {
    return 'before'
  }
  const rect = target.getBoundingClientRect()
  const insideRow = event.clientY >= rect.top && event.clientY <= rect.bottom
  if (insideRow) {
    return event.clientX > rect.left + rect.width / 2 ? 'after' : 'before'
  }
  return event.clientY > rect.top + rect.height / 2 ? 'after' : 'before'
}

function onCanvasCardDragOver(index: number, event: DragEvent) {
  if (!builderDragSource.value) {
    return
  }
  builderDropIndex.value = index
  builderDropPosition.value = dropPositionOf(event, event.currentTarget as Element | null)
}

function onTailDragOver() {
  if (!builderDragSource.value) {
    return
  }
  builderDropIndex.value = form.value.cards.length
  builderDropPosition.value = 'before'
}

function onCanvasDragOver(event: DragEvent) {
  if (!builderDragSource.value) {
    return
  }
  if (event.target === event.currentTarget) {
    builderDropIndex.value = form.value.cards.length
    builderDropPosition.value = 'before'
  }
}

function applyDropAt(targetIndex: number, position: 'before' | 'after') {
  const payload = builderDragSource.value
  if (!payload) {
    return
  }
  const cards = [...form.value.cards]
  const insertAt =
    targetIndex < 0 || targetIndex >= cards.length
      ? cards.length
      : position === 'after'
        ? targetIndex + 1
        : targetIndex

  if (payload.source === 'palette') {
    if (!getWorkbenchCardType(payload.cardType)) {
      clearBuilderDrag()
      return
    }
    const draft = newCardDraft(payload.cardType)
    cards.splice(Math.max(0, Math.min(insertAt, cards.length)), 0, draft)
    applyCardOrder(cards)
    selectedCardIndex.value = Math.max(0, Math.min(insertAt, cards.length - 1))
    clearBuilderDrag()
    return
  }

  const from = payload.index
  if (from < 0 || from >= cards.length) {
    clearBuilderDrag()
    return
  }
  let target = insertAt
  if (from < target) {
    target -= 1
  }
  if (target === from) {
    selectedCardIndex.value = from
    clearBuilderDrag()
    return
  }
  const [moved] = cards.splice(from, 1)
  cards.splice(target, 0, moved)
  applyCardOrder(cards)
  selectedCardIndex.value = target
  clearBuilderDrag()
}

function onCanvasCardDrop(index: number, event: DragEvent) {
  const position = dropPositionOf(event, event.currentTarget as Element | null)
  applyDropAt(index, position)
}

/** 拖到画布空白处或末尾追加区：统一追加到末尾 */
function onCanvasDrop() {
  applyDropAt(form.value.cards.length, 'before')
}

function onBuilderDragEnd() {
  clearBuilderDrag()
}

/* ---------------- 校验与提交 ---------------- */

const CODE_PATTERN = /^[a-z0-9][a-z0-9-]{0,62}$/

function validationError(): string | null {
  const code = form.value.workbenchCode.trim()
  if (dialogMode.value === 'create') {
    if (!code) {
      return '请填写工作台编码'
    }
    if (!CODE_PATTERN.test(code)) {
      return '工作台编码仅支持小写字母、数字和中划线，且以字母或数字开头'
    }
  }
  if (!form.value.workbenchName.trim()) {
    return '请填写工作台名称'
  }
  const keys = new Set<string>()
  for (let i = 0; i < form.value.cards.length; i++) {
    const card = form.value.cards[i]
    const key = (card.cardKey || '').trim()
    if (!key) {
      return `第 ${i + 1} 张卡片的卡片键不能为空`
    }
    if (!CODE_PATTERN.test(key)) {
      return `第 ${i + 1} 张卡片的卡片键不合法：${key}（仅支持小写字母、数字和中划线）`
    }
    if (keys.has(key)) {
      return `卡片键在同一工作台内不能重复：${key}`
    }
    keys.add(key)
    if (!(card.cardName || '').trim()) {
      return `第 ${i + 1} 张卡片的名称不能为空`
    }
    if (!(card.cardType || '').trim()) {
      return `第 ${i + 1} 张卡片的类型不能为空`
    }
    if (card.dataMode === 'adapter' && !(card.adapter || '').trim()) {
      return `第 ${i + 1} 张卡片选了取数器模式，必须选择取数器 data.adapter`
    }
    if (card.dataMode === 'request') {
      const endpointe = (card.endpointe || '').trim()
      if (!endpointe) {
        return `第 ${i + 1} 张卡片选了接口请求模式，接口路径不能为空`
      }
      if (!endpointe.startsWith('/') || endpointe.startsWith('//')) {
        return `第 ${i + 1} 张卡片的接口路径必须是以 / 开头的站内相对路径`
      }
      const method = (card.method || 'GET').toUpperCase()
      if (method !== 'GET' && method !== 'POST') {
        return `第 ${i + 1} 张卡片的请求方法只支持 GET / POST`
      }
    }
    const entryTo = (card.entryTo || '').trim()
    if (entryTo && !entryTo.startsWith('/')) {
      return `第 ${i + 1} 张卡片的跳转路径必须是以 / 开头的站内路径`
    }
  }
  return null
}

function cardPayload(card: CardEditItem): WorkbenchCardPayload {
  return {
    cardKey: card.cardKey.trim(),
    cardName: card.cardName.trim(),
    cardType: card.cardType.trim(),
    span: card.span || '1',
    configJson: cardConfigJson(card),
    sortNo: Number(card.sortNo ?? 0) || 0,
    status: card.status || 'active',
    remark: trimToUndefined(card.remark),
  }
}

async function submit() {
  const error = validationError()
  if (error) {
    dialogError.value = error
    return
  }
  submitting.value = true
  dialogError.value = ''
  const common = {
    workbenchName: form.value.workbenchName.trim(),
    description: trimToUndefined(form.value.description),
    isDefault: form.value.isDefault === true,
    status: form.value.status || 'active',
    sortNo: Number(form.value.sortNo ?? 0) || 0,
    remark: trimToUndefined(form.value.remark),
    cards: form.value.cards.map(cardPayload),
    roleIds: form.value.roleIds.map((item) => String(item)),
  }
  try {
    if (dialogMode.value === 'create') {
      await createWorkbench({
        ...common,
        workbenchCode: form.value.workbenchCode.trim(),
      })
      ElMessage.success('工作台已创建')
    } else {
      await updateWorkbench(form.value.id, common)
      ElMessage.success('工作台已更新')
    }
    dialogVisible.value = false
    await loadWorkbenches()
  } catch (error) {
    dialogError.value = toMessage(
      error,
      dialogMode.value === 'create' ? '创建工作台失败' : '保存工作台失败'
    )
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: WorkbenchSummary) {
  try {
    await ElMessageBox.confirm(
      `确定删除工作台「${row.workbenchName}」吗？它的卡片与角色绑定会一起清掉。`,
      '删除确认',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }
  try {
    await deleteWorkbench(row.id)
    ElMessage.success('工作台已删除')
    await loadWorkbenches()
  } catch (error) {
    ElMessage.error(toMessage(error, '删除工作台失败'))
  }
}

onMounted(() => {
  void Promise.allSettled([loadWorkbenches(), loadRoles()])
})
</script>

<style scoped>
.workbench-config-dialog {
  max-width: 96vw;
}

.workbench-row-name {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--text-primary);
}

.workbench-row-code {
  margin-top: 2px;
  font-size: 12px;
  color: var(--text-muted);
  font-family: var(--el-font-family-mono, monospace);
  word-break: break-all;
}

.workbench-base-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 0 14px;
}

.workbench-field {
  min-width: 0;
  margin-bottom: 12px;
}

.workbench-field-wide {
  grid-column: span 2;
}

.workbench-field-span2 {
  grid-column: span 2;
}

.workbench-field-span3 {
  grid-column: span 3;
}

.workbench-field-label {
  display: block;
  margin-bottom: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
}

.workbench-switch-row {
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 36px;
}

.workbench-switch-tip {
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-muted);
}

.workbench-cards-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin: 8px 0 10px;
}

.workbench-cards-head .panel-title {
  margin-bottom: 0;
}

.workbench-editor-layout {
  display: grid;
  grid-template-columns: 230px minmax(0, 1fr) 330px;
  gap: 14px;
  align-items: start;
}

.workbench-card-list-pane,
.workbench-card-edit-pane,
.workbench-preview-pane {
  min-width: 0;
  padding: 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
  background: var(--subtle-bg);
}

.workbench-editor-panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
}

.workbench-pane-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
}

.workbench-card-list {
  display: grid;
  gap: 8px;
  max-height: 520px;
  overflow-y: auto;
}

.workbench-card-list-item {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 8px 10px;
  border: 1px solid var(--border);
  border-radius: 10px;
  background: var(--card-bg);
  cursor: pointer;
}

.workbench-card-list-item:hover {
  border-color: var(--hover-line);
}

.workbench-card-list-item.is-active {
  border-color: var(--el-color-primary);
  box-shadow: 0 0 0 1px var(--el-color-primary);
}

.workbench-card-list-index {
  flex: none;
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: var(--tint-bg);
  color: var(--tint-ink);
  font-size: 12px;
  line-height: 20px;
  text-align: center;
}

.workbench-card-list-main {
  min-width: 0;
  display: grid;
  gap: 4px;
}

.workbench-card-list-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.workbench-card-list-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.workbench-card-edit-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
  flex: none;
}

.workbench-editor-scroll {
  max-height: 520px;
  overflow-y: auto;
  padding-right: 4px;
}

.workbench-editor-section {
  padding: 10px 0;
  border-top: 1px dashed var(--border);
}

.workbench-editor-section:first-child {
  padding-top: 0;
  border-top: none;
}

.workbench-editor-section-title {
  margin-bottom: 8px;
  font-size: 13px;
  font-weight: 700;
  color: var(--tint-ink);
}

.workbench-card-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0 12px;
}

.workbench-settings-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 12px;
}

.workbench-items-editor {
  display: grid;
  gap: 8px;
}

.workbench-items-list {
  display: grid;
  gap: 8px;
}

.workbench-item-edit {
  padding: 8px 10px;
  border: 1px solid var(--border);
  border-radius: 10px;
  background: var(--card-bg);
}

.workbench-item-edit-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
  font-size: 12.5px;
  color: var(--text-primary);
}

.workbench-item-fields {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 0 8px;
}

.workbench-adapter-info {
  margin-top: 8px;
  padding: 8px 10px;
  border-radius: 8px;
  background: var(--tint-bg);
}

.workbench-adapter-name {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--tint-ink);
}

.workbench-params-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.workbench-params-head .workbench-field-label {
  margin-bottom: 0;
}

.workbench-param-rows {
  display: grid;
  gap: 6px;
  margin-top: 6px;
}

.workbench-kv-row {
  display: grid;
  grid-template-columns: 1fr 1.4fr auto;
  gap: 6px;
  align-items: center;
}

.workbench-param-suggestions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
  margin-top: 6px;
}

.workbench-preview-frame {
  pointer-events: none;
}

.workbench-preview-card {
  padding: 14px;
}

.workbench-preview-card.workbench-preview-card-stat {
  padding: 10px 12px;
}

.workbench-preview-card.workbench-preview-card-stat .panel-title {
  margin-bottom: 0;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
}

.workbench-preview-card .workbench-section-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 10px;
}

.workbench-preview-card .panel-title {
  margin-bottom: 0;
  font-size: 16px;
}

.workbench-preview-body {
  max-height: 300px;
  overflow: hidden;
}

.workbench-preview-summary {
  margin-top: 10px;
  padding: 8px 10px;
  border-radius: 8px;
  background: var(--tint-bg);
  color: var(--tint-ink);
  font-size: 12px;
  line-height: 1.6;
  word-break: break-all;
}

.workbench-empty-pane {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 240px;
}

.workbench-card-tips {
  margin-top: 6px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-muted);
}

.workbench-card-tips.is-error {
  color: var(--el-color-danger);
}

@media (max-width: 1080px) {
  .workbench-base-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .workbench-field-span3 {
    grid-column: span 2;
  }

  .workbench-editor-layout {
    grid-template-columns: 1fr;
  }

  .workbench-card-grid,
  .workbench-settings-grid,
  .workbench-item-fields {
    grid-template-columns: 1fr;
  }

  .workbench-field-wide,
  .workbench-field-span2 {
    grid-column: auto;
  }
}
/* ---------------- 搭建器样式 ---------------- */

.builder-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 10px 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
  background: var(--card-bg);
}

.builder-toolbar-main {
  min-width: 0;
}

.builder-toolbar-title {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.builder-toolbar-kicker {
  font-size: 12px;
  font-weight: 600;
  color: var(--tint-ink);
  letter-spacing: 0.04em;
}

.builder-name-input {
  width: 240px;
}

.builder-toolbar-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 4px;
  font-size: 12px;
  color: var(--text-muted);
}

.builder-code {
  font-family: var(--el-font-family-mono, monospace);
  word-break: break-all;
}

.builder-toolbar-actions {
  display: flex;
  align-items: center;
  flex: none;
  gap: 8px;
}

.workbench-basic-panel {
  margin-top: 12px;
  padding: 14px 14px 2px;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
  background: var(--subtle-bg);
}

.workbench-builder-layout {
  display: grid;
  grid-template-columns: 190px minmax(0, 1fr) 330px;
  gap: 10px;
  align-items: stretch;
  height: clamp(460px, calc(86vh - 180px), 640px);
  margin-top: 12px;
}

.workbench-builder-layout.is-preview {
  grid-template-columns: minmax(0, 1fr);
}

.workbench-builder-layout.has-basic {
  height: clamp(420px, calc(86vh - 360px), 560px);
}

.builder-palette,
.builder-inspector,
.builder-canvas-pane {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  overflow: hidden;
  border: 1px solid var(--border);
  border-radius: var(--radius-block);
  background: var(--subtle-bg);
}

.builder-canvas-pane {
  background: var(--subtle-bg);
}

.builder-pane-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
  padding: 10px 12px 8px;
}

.builder-inspector .builder-pane-head {
  padding-bottom: 10px;
  border-bottom: 1px solid var(--border);
}

.builder-inspector-head-actions {
  display: flex;
  align-items: center;
  flex: none;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 2px;
}

.builder-pane-title {
  font-size: 13.5px;
  font-weight: 700;
  color: var(--text-primary);
}

.builder-pane-sub {
  font-size: 11.5px;
  line-height: 1.5;
  color: var(--text-muted);
}

.builder-hint {
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-muted);
}

.builder-palette-search {
  width: auto;
  margin: 0 12px 8px;
}

.builder-palette-scroll {
  display: grid;
  flex: 1 1 auto;
  gap: 12px;
  align-content: start;
  min-height: 0;
  overflow-y: auto;
  padding: 0 12px 10px;
}

.builder-palette-group-title {
  margin-bottom: 6px;
  font-size: 11.5px;
  font-weight: 600;
  color: var(--text-muted);
  letter-spacing: 0.04em;
}

.builder-palette-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 6px;
}

.builder-palette-item {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 5px;
  min-width: 0;
  padding: 9px 4px;
  border: 1px solid var(--border);
  border-radius: 9px;
  background: var(--card-bg);
  color: var(--text-primary);
  text-align: center;
  cursor: grab;
  transition: border-color 0.15s, box-shadow 0.15s, transform 0.15s;
}

.builder-palette-item:hover {
  border-color: var(--el-color-primary);
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.06);
  transform: translateY(-1px);
}

.builder-palette-item:active {
  cursor: grabbing;
}

.builder-palette-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: none;
  width: 26px;
  height: 26px;
  border-radius: 8px;
  background: var(--tint-bg);
  color: var(--tint-ink);
  font-size: 15px;
}

.builder-palette-label {
  max-width: 100%;
  overflow: hidden;
  font-size: 12px;
  font-weight: 600;
  line-height: 1.2;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.builder-palette-plus {
  position: absolute;
  top: 2px;
  right: 4px;
  font-size: 12px;
  line-height: 1;
  color: var(--el-color-primary);
  opacity: 0;
  transition: opacity 0.15s;
}

.builder-palette-item:hover .builder-palette-plus {
  opacity: 1;
}

.builder-palette-foot {
  padding: 8px 12px;
  border-top: 1px dashed var(--border);
  font-size: 11.5px;
  line-height: 1.5;
  color: var(--text-muted);
}

.builder-canvas-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 10px 12px;
  border-bottom: 1px solid var(--border);
  background: var(--card-bg);
}

.builder-canvas-bar-title {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 8px;
  min-width: 0;
}

.builder-canvas-bar-actions {
  display: flex;
  align-items: center;
  flex: none;
  gap: 6px;
}

.builder-canvas {
  flex: 1 1 auto;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
  align-content: start;
  min-height: 0;
  overflow-y: auto;
  padding: 10px;
}

.builder-canvas.is-empty {
  display: flex;
  align-items: center;
  justify-content: center;
}

.builder-canvas.is-preview {
  align-content: start;
}

.builder-canvas-empty {
  padding: 48px 24px;
  border: 1.5px dashed var(--border);
  border-radius: 14px;
  text-align: center;
  width: 100%;
}

.builder-empty-icon {
  margin-bottom: 6px;
  font-size: 34px;
  line-height: 1;
  color: var(--tint-ink);
}

.builder-empty-title {
  margin-bottom: 4px;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-secondary);
}

.builder-canvas-card {
  position: relative;
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: var(--workbench-card-min-height, 0);
  padding: var(--workbench-card-padding, 14px);
  cursor: grab;
  transition: border-color 0.15s, box-shadow 0.15s, opacity 0.15s;
}

.builder-canvas-card:hover {
  border-color: var(--hover-line);
}

.builder-canvas-card.is-selected {
  border-color: var(--el-color-primary);
  box-shadow: 0 0 0 1px var(--el-color-primary);
}

.builder-canvas-card.is-dragging {
  opacity: 0.45;
}

.builder-canvas-card.is-drop-before::before,
.builder-canvas-card.is-drop-after::after {
  position: absolute;
  top: 6px;
  bottom: 6px;
  width: 3px;
  border-radius: 999px;
  background: var(--el-color-primary);
  content: '';
  z-index: 2;
}

.builder-canvas-card.is-drop-before::before {
  left: -7px;
}

.builder-canvas-card.is-drop-after::after {
  right: -7px;
}

.builder-canvas.is-preview .builder-canvas-card {
  cursor: default;
}

.builder-canvas-card.workbench-card-stat {
  padding: var(--workbench-card-padding, 10px 14px);
}

.builder-canvas-card.workbench-card-stat .builder-canvas-card-head {
  margin-bottom: 4px;
}

.builder-canvas-card.workbench-card-stat .panel-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
}

.builder-canvas-card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 4px;
  margin-bottom: 8px;
}

.builder-canvas-card-head .panel-title {
  margin-bottom: 0;
  overflow: hidden;
  font-size: 15px;
  line-height: 1.35;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.builder-card-title-wrap {
  flex: 1 1 auto;
  min-width: 0;
}

.builder-card-title-wrap .education-context-text {
  display: -webkit-box;
  margin-top: 2px;
  overflow: hidden;
  font-size: 11px;
  line-height: 1.4;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.builder-canvas-card .workbench-card-meta {
  display: inline-block;
  margin-left: 6px;
  font-size: 11.5px;
  font-weight: 400;
  color: var(--text-muted);
}

.builder-canvas-card .workbench-card-actions {
  display: flex;
  align-items: center;
  flex: none;
  flex-wrap: wrap;
  gap: 4px;
}

.builder-canvas-card-body {
  flex: 1 1 auto;
  min-height: 0;
  max-height: var(--workbench-card-body-max, 220px);
  overflow-y: auto;
  pointer-events: none;
}

.builder-canvas.is-preview .builder-canvas-card-body {
  max-height: var(--workbench-card-body-max, 340px);
}

.builder-card-foot {
  display: flex;
  align-items: center;
  gap: 4px;
  margin-top: 8px;
  padding-top: 6px;
  border-top: 1px dashed var(--border);
  font-size: 11px;
  color: var(--text-muted);
}

.builder-card-data-mode {
  flex: none;
  padding: 1px 5px;
  border-radius: 999px;
  background: var(--tint-bg);
  color: var(--tint-ink);
  font-weight: 600;
  white-space: nowrap;
}

.builder-card-source {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.builder-card-count {
  flex: none;
  margin-left: auto;
}

.builder-canvas-drop-tail {
  grid-column: 1 / -1;
  padding: 10px;
  border: 1.5px dashed var(--border);
  border-radius: 10px;
  color: var(--text-muted);
  font-size: 12px;
  text-align: center;
  transition: border-color 0.15s, background 0.15s, color 0.15s;
}

.builder-canvas-drop-tail.is-active {
  border-color: var(--el-color-primary);
  background: var(--tint-bg);
  color: var(--tint-ink);
}

.builder-inspector-scroll {
  flex: 1 1 auto;
  min-height: 0;
  overflow-y: auto;
  padding: 10px 12px 14px;
}

.builder-inspector-empty {
  display: flex;
  flex: 1 1 auto;
  align-items: center;
  justify-content: center;
  padding: 20px 12px;
}

.builder-card-summary {
  margin-top: 0;
  margin-bottom: 10px;
}

.builder-inspector .workbench-card-grid {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.builder-inspector .workbench-settings-grid {
  grid-template-columns: 1fr;
}

.builder-inspector .workbench-item-fields {
  grid-template-columns: 1fr;
}

.builder-inspector .workbench-field-wide {
  grid-column: 1 / -1;
}

.builder-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.builder-footer-tip {
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-muted);
  text-align: left;
}

.builder-footer-actions {
  display: flex;
  flex: none;
  align-items: center;
  gap: 8px;
}

@media (max-width: 1180px) {
  .workbench-builder-layout {
    grid-template-columns: 176px minmax(0, 1fr) 300px;
  }
}

@media (max-width: 860px) {
  .workbench-builder-layout {
    grid-template-columns: 1fr;
    height: auto;
  }

  .builder-palette,
  .builder-canvas-pane,
  .builder-inspector {
    max-height: 480px;
  }

  .builder-footer {
    flex-direction: column;
    align-items: stretch;
  }

  .builder-footer-actions {
    justify-content: flex-end;
  }
}
</style>
