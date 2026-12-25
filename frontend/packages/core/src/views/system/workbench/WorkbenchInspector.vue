<template>
  <aside class="builder-inspector">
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
          :disabled="selectedIndex === 0"
          @click="emit('move', -1)"
          >前移</el-button
        >
        <el-button
          text
          size="small"
          :disabled="selectedIndex >= cardCount - 1"
          @click="emit('move', 1)"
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
              @update:model-value="(value: string) => setSettingValue(edingCard, field.key, value)"
            />
            <el-input
              v-else-if="field.kind === 'textarea'"
              type="textarea"
              :rows="3"
              :model-value="settingTextOf(edingCard, field.key)"
              :placeholder="field.placeholder || ''"
              @update:model-value="(value: string) => setSettingValue(edingCard, field.key, value)"
            />
            <el-input-number
              v-else-if="field.kind === 'number'"
              :model-value="settingNumberOf(edingCard, field.key)"
              :placeholder="field.placeholder || ''"
              @update:model-value="(value: number) => setSettingValue(edingCard, field.key, value)"
            />
            <el-switch
              v-else-if="field.kind === 'switch'"
              :model-value="settingSwitchOf(edingCard, field.key)"
              @update:model-value="(value: boolean) => setSettingValue(edingCard, field.key, value)"
            />
            <el-select
              v-else-if="field.kind === 'select'"
              :model-value="settingTextOf(edingCard, field.key)"
              clearable
              @update:model-value="(value: string) => setSettingValue(edingCard, field.key, value)"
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
                        :disabled="itemIndex >= settingItemsOf(edingCard, field.key).length - 1"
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
                          settingItemFieldTextOf(edingCard, field.key, itemIndex, itemField.key)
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
                          settingItemFieldTextOf(edingCard, field.key, itemIndex, itemField.key)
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
              <el-button size="small" type="primary" plain @click="addSettingItem(edingCard, field)"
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
              <el-input v-model="edingCard.endpointe" placeholder="/education/classes/count" />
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
          <div v-if="paramsSuggestionsOf(edingCard).length" class="workbench-param-suggestions">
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
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { contributedWorkbenchContextParams } from '@cornerstone/core/extension/module-extensions'
import { EMPTY_CARD } from '@cornerstone/core/views/system/workbench/workbenchModel'
import type { CardEditItem } from '@cornerstone/core/views/system/workbench/workbenchModel'
import {
  addDataParam,
  addEntryQuery,
  addParamSuggestion,
  addSettingItem,
  adapterDefinitionOf,
  adapterParamsLine,
  adapterParamsOf,
  cardSummary,
  cardTypeDescriptionOf,
  cardTypeFieldsOf,
  cardTypeLabel,
  changeCardType,
  itemFieldsOf,
  moveSettingItem,
  paramsSuggestionsOf,
  removeDataParam,
  removeEntryQuery,
  removeSettingItem,
  setAdapterOf,
  setSettingItemField,
  setSettingValue,
  settingItemFieldTextOf,
  settingItemsOf,
  settingNumberOf,
  settingSwitchOf,
  settingTextOf,
  spanLabel,
} from '@cornerstone/core/views/system/workbench/cardEditing'

/**
 * 工作台搭建器右侧属性面板：编辑当前选中卡片的基础信息、样式 settings、数据来源与跳转入口。
 *
 * <p>从 WorkbenchBuilderDialog.vue 拆出。卡片对象来自父级草稿列表，草稿字段通过
 * cardEditing.ts 的辅助函数写回；前移/后移只发 move 事件，顺序由父级统一重排。</p>
 */

const props = defineProps<{
  card: CardEditItem | null
  selectedIndex: number
  cardCount: number
  cardTypeChoices: Array<{ value: string; label: string }>
  adapterChoices: Array<{ value: string; label: string }>
}>()

const emit = defineEmits<{
  (e: 'move', offset: -1 | 1): void
}>()

const hasSelectedCard = computed(() => props.card !== null)
const edingCard = computed<CardEditItem>(() => props.card ?? EMPTY_CARD)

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
</script>

<style scoped>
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

.builder-inspector-head-actions {
  display: flex;
  align-items: center;
  flex: none;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 2px;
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

.workbench-field {
  min-width: 0;
  margin-bottom: 12px;
}

.workbench-field-wide {
  grid-column: 1 / -1;
}

.workbench-field-span2 {
  grid-column: span 2;
}

.workbench-field-label {
  display: block;
  margin-bottom: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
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
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 12px;
}

.workbench-settings-grid {
  display: grid;
  grid-template-columns: 1fr;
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

.workbench-card-edit-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
  flex: none;
}

.workbench-item-fields {
  display: grid;
  grid-template-columns: 1fr;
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

.workbench-card-tips {
  margin-top: 6px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-muted);
}

.workbench-card-tips.is-error {
  color: var(--el-color-danger);
}
</style>
