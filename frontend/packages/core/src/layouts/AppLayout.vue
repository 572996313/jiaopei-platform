<template>
  <div
    class="app-shell"
    :class="[shellClass, { 'is-resizing': railResizing || recentResizing }]"
    :style="{ '--nav-col': navColWidth }"
  >
    <!-- ============ 横幅:全站唯一一条深色带,品牌 / 当前页 / 搜索 / 机构 / 账号 ============ -->
    <header class="shell-banner">
      <div class="banner-brand" :title="brandTagline">
        <span v-if="brandMark" class="banner-mark">{{ brandMark }}</span>
        <div class="banner-brand-text">
          <b>{{ brandName }}</b>
          <span v-if="bannerMode === 'classic' && brandTagline">{{ brandTagline }}</span>
        </div>
      </div>

      <div class="banner-ctx">
        <div class="banner-crumb">{{ crumbText }}</div>
        <span v-if="bannerMode === 'light' && crumbText" class="banner-crumb-sep" aria-hidden="true">/</span>
        <h1 class="banner-title">{{ pageTitle }}</h1>
      </div>

      <div class="banner-actions">
        <!-- 业务登记的顶栏全局入口（公告铃铛一类），排在底座那几个固定项之前；没装业务模块这段就是空的 -->
        <component v-for="action in bannerActions" :is="action.component" :key="action.key" />

        <!-- 窄栏把二级页收进悬停浮层了,搜索是它的兜底入口,所以不做成可关掉的装饰 -->
        <button
          type="button"
          class="banner-search"
          aria-label="搜页面（Ctrl K）"
          title="搜页面（Ctrl K）"
          @click="searchOpen = true"
        >
          <el-icon><Search /></el-icon>
          <template v-if="bannerMode === 'classic'">
            <span>搜页面</span>
            <kbd>Ctrl K</kbd>
          </template>
        </button>

        <!-- 经典横幅保留原来的外观三档；轻量横幅把它收进「界面偏好」弹窗 -->
        <div v-if="bannerMode === 'classic'" class="banner-theme" role="group" aria-label="页面外观">
          <button
            v-for="option in THEME_OPTIONS"
            :key="option.mode"
            type="button"
            class="banner-theme-btn"
            :class="{ 'is-active': themeMode === option.mode }"
            :title="option.label"
            :aria-label="option.label"
            :aria-pressed="themeMode === option.mode"
            @click="setTheme(option.mode)"
          >
            <el-icon><component :is="THEME_ICONS[option.mode]" /></el-icon>
          </button>
        </div>

        <div v-if="institutionStore.isSingleInstitution" class="banner-chip banner-chip-static">
          {{ institutionStore.currentInstitutionName }}
        </div>
        <div v-else-if="institutionStore.hasInstitutions" class="banner-chip">
          <el-select
            :model-value="institutionStore.currentInstitutionId"
            placeholder="选择机构"
            filterable
            @change="institutionStore.setInstitution($event as string)"
          >
            <el-option
              v-for="org in institutionStore.institutions"
              :key="org.id"
              :label="org.orgName || org.shortName || org.orgCode || `机构 #${org.id}`"
              :value="org.id"
            />
          </el-select>
        </div>
        <div v-else class="banner-chip banner-chip-static is-warn">未选择机构</div>

        <!-- 业务登记的范围芯片（校区一类跟着机构走的工作范围），紧跟机构芯片、读起来是「机构 / 校区」一组 -->
        <component v-for="chip in bannerChips" :is="chip.component" :key="chip.key" />

        <el-dropdown trigger="click" @command="handleUserCommand">
          <div class="banner-chip banner-user" :title="auth.displayName">
            <UserAvatar
              class="banner-user-avatar"
              :file-id="auth.currentUser?.avatarFileId"
              :name="auth.displayName"
              :size="bannerMode === 'classic' ? 25 : 22"
            />
            <div v-if="bannerMode === 'classic'" class="banner-user-info">
              <div class="banner-user-name">{{ auth.displayName }}</div>
              <div class="banner-user-meta">{{ roleSummary }}</div>
            </div>
            <el-icon class="banner-user-caret"><ArrowDown /></el-icon>
          </div>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item disabled>
                <div class="banner-user-menu-head">
                  <b>{{ auth.displayName }}</b>
                  <span>{{ roleSummary }}</span>
                </div>
              </el-dropdown-item>
              <el-dropdown-item command="preferences" divided>界面偏好…</el-dropdown-item>
              <el-dropdown-item command="profile">个人信息</el-dropdown-item>
              <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </header>
    <div class="banner-seam" />

    <div class="shell-body">
      <!-- ============ 完整导航(宽模式) ============ -->
      <aside v-if="navMode === 'full'" class="app-nav is-full">
        <nav class="nav-groups">
          <section v-for="group in navGroups" :key="group.key" class="nav-group">
            <div v-if="!isGroupTitleRedundant(group)" class="nav-group-title">{{ group.label }}</div>
            <div class="nav-list">
              <template v-for="item in group.items" :key="item.key">
                <div v-if="visibleChildren(item).length" class="nav-parent">
                  <button
                    type="button"
                    class="nav-item nav-toggle"
                    :class="{ 'is-active': isNavItemActive(item), 'is-open': isGroupOpen(item) }"
                    @click="toggleGroup(item)"
                  >
                    <el-icon v-if="item.icon" class="nav-item-icon"
                      ><component :is="item.icon"
                    /></el-icon>
                    <span class="nav-item-label">{{ displayLabel(item) }}</span>
                    <el-icon class="nav-caret"><ArrowDown /></el-icon>
                  </button>
                  <div v-show="isGroupOpen(item)" class="nav-children">
                    <div
                      v-for="childGroup in visibleChildGroups(item)"
                      :key="childGroup.key"
                      class="nav-subgroup"
                      :class="{
                        'is-open': isSubGroupOpen(item, childGroup),
                        'has-active': subgroupHasActive(childGroup),
                      }"
                    >
                      <button
                        v-if="showSubgroupHeader(item, childGroup)"
                        type="button"
                        class="nav-subgroup-toggle"
                        :aria-expanded="isSubGroupOpen(item, childGroup)"
                        @click="toggleSubGroup(item, childGroup)"
                      >
                        <span class="nav-subgroup-name">{{ childGroup.label }}</span>
                        <span class="nav-subgroup-count">{{ childGroup.pages.length }}</span>
                        <span
                          class="nav-subgroup-dot"
                          title="当前页在此分组"
                          aria-hidden="true"
                        ></span>
                        <el-icon class="nav-subgroup-caret"><ArrowDown /></el-icon>
                      </button>
                      <div
                        v-show="!showSubgroupHeader(item, childGroup) || isSubGroupOpen(item, childGroup)"
                        class="nav-children nav-subgroup-children"
                      >
                        <RouterLink
                          v-for="child in childGroup.pages"
                          :key="child.key"
                          :to="child.to"
                          class="nav-item nav-child-item"
                          :class="{ 'is-active': isChildActive(child) }"
                        >
                          <el-icon v-if="child.icon" class="nav-item-icon nav-item-icon-sub"
                            ><component :is="child.icon"
                          /></el-icon>
                          <span class="nav-item-label">{{ child.label }}</span>
                        </RouterLink>
                      </div>
                    </div>
                  </div>
                </div>
                <RouterLink
                  v-else
                  :to="item.to"
                  class="nav-item"
                  :class="{ 'is-active': isNavItemActive(item) }"
                >
                  <el-icon v-if="item.icon" class="nav-item-icon"
                    ><component :is="item.icon"
                  /></el-icon>
                  <span class="nav-item-label">{{ displayLabel(item) }}</span>
                </RouterLink>
              </template>
            </div>
          </section>
        </nav>
      </aside>

      <!--
        图标导航(窄模式 / rail)：只放「常用 + 收藏」，不再铺全部分组。
        常用是最近点过的页面（位置进去就固定，不随点击重排），收藏是在「全部功能」面板里点星加进来的，
        收藏项可以上下拖动调整顺序。
        每一项都是可直达的叶子页面，**悬停只弹一个页面名**（不弹二级页清单）：
        不少菜单没配图标、图标长得一样，名字是唯一的辨识手段，所以用 0 延迟的 tooltip 而不是
        浏览器原生 title（原生要悬停一秒才出，客户等不到）。系统里还有什么，走列首那颗「全部功能」。
      -->
      <aside
        v-else
        class="app-nav is-rail"
        :class="{ 'is-labeled': railDisplay === 'label' }"
      >
        <!--
          右缘的拖动把手：拖动改列宽，双击复位，左右方向键也能调。
          把手绝对定位在 aside 内、压着右边框，不占网格列——否则最窄的 68px 图标列会被它撑宽。
        -->
        <div
          class="rail-resizer"
          role="separator"
          aria-orientation="vertical"
          aria-label="拖动调整导航栏宽度"
          :aria-valuenow="railWidth"
          :aria-valuemin="railDisplay === 'label' ? RAIL_WIDTH_MIN_LABEL : RAIL_WIDTH_MIN_ICON"
          :aria-valuemax="RAIL_WIDTH_MAX"
          :aria-valuetext="`${railWidth} 像素`"
          tabindex="0"
          @pointerdown="onRailResizeStart"
          @dblclick="resetRailWidth"
          @keydown="onRailResizeKeydown"
        />
        <!--
          列首的「全部功能」：左侧不再铺全部分组，这里是"看全貌"的唯一入口。
          - 钉在滚动区之外：常用/收藏再多，滚动的是下面那截，这颗始终在列首可见；
          - 放在最上面是照着"展开/找全部"的点击习惯——用户先往列首找入口，
            而不是先滑到底（列底只留显示偏好，见 .rail-tail）；
          - 顶部一条分隔线把它和业务入口隔开，读起来是"全貌 / 常用 / 收藏"。
        -->
        <div class="rail-head">
          <el-tooltip v-bind="RAIL_TIP" content="全部功能" :disabled="railDisplay === 'label'">
            <button
              type="button"
              class="rail-trigger"
              aria-label="全部功能"
              @click="allPagesOpen = true"
            >
              <el-icon class="rail-icon"><Grid /></el-icon>
              <span v-if="railDisplay === 'label'" class="rail-label">全部功能</span>
            </button>
          </el-tooltip>
        </div>

        <nav class="rail-nav" @scroll.passive="railMenu = null">
          <div
            v-if="recentRailPages.length"
            ref="recentGroupRef"
            class="rail-group-items rail-recent-group"
            :style="recentGroupStyle"
          >
            <div class="rail-section-label">常用</div>
            <el-tooltip
              v-for="page in recentRailPages"
              :key="page.to"
              v-bind="RAIL_TIP"
              :content="page.label"
              :disabled="railDisplay === 'label'"
            >
              <RouterLink
                :to="page.to"
                class="rail-trigger"
                :class="{ 'is-active': isPagePathActive(page.to) }"
                :aria-label="page.label"
                @contextmenu.prevent="openRailMenu($event, page, 'recent')"
              >
                <el-icon class="rail-icon"><component :is="page.icon || Document" /></el-icon>
                <span v-if="railDisplay === 'label'" class="rail-label">{{ page.label }}</span>
              </RouterLink>
            </el-tooltip>
          </div>

          <!--
            常用 / 收藏之间的短横线兼作竖向拖动把手：收藏多的人把常用压矮，收藏就都露出来了。
            双击（或聚焦后回车）恢复按内容撑开。
          -->
          <div
            v-if="recentRailPages.length"
            class="rail-group-splitter"
            role="separator"
            aria-orientation="horizontal"
            aria-label="拖动调整常用区高度"
            :aria-valuenow="railPreferences.recentHeight ?? recentGroupHeight"
            :aria-valuemin="RAIL_RECENT_HEIGHT_MIN"
            :aria-valuemax="RAIL_RECENT_HEIGHT_MAX"
            :aria-valuetext="`${railPreferences.recentHeight ?? recentGroupHeight} 像素`"
            tabindex="0"
            @pointerdown="onRecentResizeStart"
            @dblclick="resetRecentHeight"
            @keydown="onRecentResizeKeydown"
          />

          <div class="rail-group-items">
            <div class="rail-section-label">收藏</div>
            <!--
              收藏项可上下拖动排序。外层只负责拖拽命中区和插入线，里面仍然是原来的直达链接：
              锚点显式 draggable="false"，否则浏览器原生的"拖链接"会抢走手势，拖出来是一个网址
              而不是这颗图标。拖动中把 tooltip 关掉，免得名称标签跟着插入线一起闪。
            -->
            <div
              v-for="(page, index) in favoriteRailPages"
              :key="page.to"
              class="rail-drag-item"
              :class="{
                'is-dragging': dragFavoriteIndex === index,
                'is-drop-before': dropFavoriteIndex === index,
                'is-drop-after':
                  index === favoriteRailPages.length - 1 &&
                  dropFavoriteIndex === favoriteRailPages.length,
              }"
              draggable="true"
              @dragstart="onFavoriteDragStart(index, $event)"
              @dragover.prevent="onFavoriteDragOver(index, $event)"
              @drop.prevent="onFavoriteDrop"
              @dragend="onFavoriteDragEnd"
            >
              <el-tooltip
                v-bind="RAIL_TIP"
                :content="page.label"
                :disabled="dragFavoriteIndex !== null || railDisplay === 'label'"
              >
                <RouterLink
                  :to="page.to"
                  class="rail-trigger"
                  :class="{ 'is-active': isPagePathActive(page.to) }"
                  :aria-label="page.label"
                  draggable="false"
                  @contextmenu.prevent="openRailMenu($event, page, 'favorite')"
                >
                  <el-icon class="rail-icon"><component :is="page.icon || Document" /></el-icon>
                  <span v-if="railDisplay === 'label'" class="rail-label">{{ page.label }}</span>
                </RouterLink>
              </el-tooltip>
            </div>
            <el-tooltip
              v-bind="RAIL_TIP"
              :content="favoriteRailPages.length ? '管理收藏' : '还没有收藏，点这里挑页面'"
              :disabled="railDisplay === 'label'"
            >
              <button
                type="button"
                class="rail-trigger rail-add"
                aria-label="管理收藏"
                @click="allPagesOpen = true"
              >
                <el-icon class="rail-icon"><Plus /></el-icon>
                <span v-if="railDisplay === 'label'" class="rail-label">管理收藏</span>
              </button>
            </el-tooltip>
          </div>
        </nav>

        <!--
          列底的图标 / 文字切换：显示偏好不是导航入口，留在列底、和业务入口分开。
          文字模式下列宽才放得下名字，所以切成文字时顺带把列宽撑到至少能容纳两三个字的宽度。
        -->
        <div class="rail-tail">
          <el-tooltip
            v-bind="RAIL_TIP"
            :content="railDisplay === 'label' ? '只显示图标' : '显示图标和文字'"
            :disabled="railDisplay === 'label'"
          >
            <button
              type="button"
              class="rail-trigger rail-display-toggle"
              :aria-label="railDisplay === 'label' ? '只显示图标' : '显示图标和文字'"
              :aria-pressed="railDisplay === 'label'"
              @click="toggleRailDisplay"
            >
              <el-icon class="rail-icon">
                <component :is="railDisplay === 'label' ? Fold : Expand" />
              </el-icon>
              <span v-if="railDisplay === 'label'" class="rail-label">收起文字</span>
            </button>
          </el-tooltip>
        </div>
      </aside>

      <div class="app-main">
        <!-- 只认强制改密总开关的生效值(auth.mustChangePassword)。
             passwordResetRequired 是库里"初始密码未轮换"的原始事实,不受总开关控制;
             拿它兜底会让"关闭总开关后仍挂着初始化密码横幅"永远关不掉。 -->
        <el-alert
          v-if="auth.mustChangePassword"
          class="app-alert"
          type="error"
          show-icon
          :closable="false"
          title="当前账号已被强制跳转至改密流程,完成修改前不能进入业务首页。"
        />

        <!-- 内容卡里第一行是页签:标题在横幅上,页签只负责"开着哪几页"和切换 -->
        <div class="app-tabbar">
          <nav ref="tabStripRef" class="app-tab-strip" @scroll="tabMenu = null">
            <div
              v-for="(tab, index) in tabs.tabs"
              :key="tab.path"
              class="app-tab"
              :class="{
                'is-active': tab.path === tabs.activePath,
                'is-dragging': draggingIndex === index,
                'is-pined': tabs.isPined(tab.path),
              }"
              :draggable="tabs.isPined(tab.path) ? 'false' : 'true'"
              @click="activateTab(tab.path)"
              @auxclick="onTabAuxClick(tab.path, $event)"
              @contextmenu.prevent="openTabMenu(tab, $event)"
              @dragstart="onTabDragStart(index, $event)"
              @dragover.prevent
              @drop.prevent="onTabDrop(index)"
              @dragend="draggingIndex = null"
            >
              <span class="app-tab-label">{{ tab.label || tab.path }}</span>
              <!-- 固定页签（首页）不给关闭按钮，右键菜单与批量关闭也关不掉 -->
              <el-icon
                v-if="!tabs.isPined(tab.path) && tabs.closable"
                class="app-tab-action"
                title="关闭页签"
                @click.stop="closeTab(tab.path)"
              >
                <Close />
              </el-icon>
            </div>
          </nav>

          <!-- 最近查看固定在行尾,不跟页签一起滚:页签被上限挤掉时靠它找回去,滚走了就本末倒置 -->
          <button
            ref="historyButtonRef"
            type="button"
            class="app-tab-history"
            :class="{ 'is-open': !!historyMenu }"
            title="最近查看的页面"
            @click="toggleHistoryMenu"
          >
            最近查看
          </button>
        </div>

        <main class="app-content">
          <RouterView v-slot="{ Component }">
            <!--
            按页签换 key:同一页面切回来命中缓存(现场不丢),刷新或关掉重开时 key 变了,
            重新挂一个干净实例。没走 include 是因为 include 认组件 name,而路由组件是懒加载的,
            页签只拿得到路径;遗留的失活实例交给 max 按 LRU 挤出。
          -->
            <KeepAlive :max="cacheLimit">
              <component :is="Component" v-if="Component" :key="tabs.cacheKey(route.path)" />
            </KeepAlive>
          </RouterView>
        </main>
      </div>
    </div>

    <!-- ============ 横幅全局搜索 ============ -->
    <NavSearchPalette v-model="searchOpen" :items="searchablePages" />

    <!-- ============ 页签右键菜单 ============ -->
    <div
      v-if="tabMenu"
      class="tab-context-menu"
      :style="{ left: `${tabMenu.x}px`, top: `${tabMenu.y}px` }"
    >
      <button
        v-for="item in tabMenuActions"
        :key="item.action"
        type="button"
        class="tab-context-item"
        :class="{ 'is-divided': item.action === 'single' }"
        :disabled="!item.enabled"
        @click="runTabMenu(item.action)"
      >
        {{ item.label }}
      </button>
    </div>

    <!-- ============ 最近查看 ============ -->
    <div
      v-if="historyMenu"
      class="tab-context-menu app-history-menu"
      :style="{ left: `${historyMenu.x}px`, top: `${historyMenu.y}px` }"
    >
      <button
        v-for="item in tabs.history"
        :key="item.path"
        type="button"
        class="tab-context-item app-history-item"
        :class="{ 'is-opened': openedPaths.has(item.path) }"
        :title="item.fullPath"
        @click="goVisited(item)"
      >
        {{ item.label || item.path }}
      </button>
      <div v-if="!tabs.history.length" class="app-history-empty">还没有访问记录</div>
    </div>

    <!-- ============ 窄栏图标右键菜单：常用里收藏、收藏里取消/上移/下移 ============ -->
    <div
      v-if="railMenu"
      class="tab-context-menu rail-context-menu"
      :style="{ left: `${railMenu.x}px`, top: `${railMenu.y}px` }"
    >
      <div class="rail-context-title">{{ railMenu.page.label }}</div>
      <button type="button" class="tab-context-item" @click="runRailMenuAction">
        {{ railMenuActionLabel }}
      </button>
      <!--
        收藏可拖动排序，这里补一条不依赖拖拽的路径：触控板不好拖、键盘用户用不了拖拽。
        菜单不自动关，连点可以一格一格挪。
      -->
      <template v-if="railMenu.kind === 'favorite'">
        <button
          type="button"
          class="tab-context-item"
          :disabled="railFavoriteIndex <= 0"
          @click="moveRailFavorite(-1)"
        >
          上移
        </button>
        <button
          type="button"
          class="tab-context-item"
          :disabled="railFavoriteIndex < 0 || railFavoriteIndex >= favoriteRailPages.length - 1"
          @click="moveRailFavorite(1)"
        >
          下移
        </button>
      </template>
    </div>

    <!-- ============ 界面偏好：导航 / 横幅 / 主题 / 组展开策略 ============ -->
    <el-dialog v-model="preferencesVisible" title="界面偏好" width="460px">
      <p class="menu-pref-tip">偏好仅保存在当前浏览器，不随账号同步。</p>
      <div class="menu-pref-group">
        <div class="menu-pref-label">导航模式</div>
        <el-radio-group
          :model-value="navMode"
          class="menu-pref-options"
          @update:model-value="setNavMode($event as NavMode)"
        >
          <el-radio value="rail">图标导航：左侧窄栏，把宽度留给宽表</el-radio>
          <el-radio value="full">完整导航：左侧宽栏，展开分组看全貌</el-radio>
        </el-radio-group>
      </div>
      <div class="menu-pref-group">
        <div class="menu-pref-label">横幅</div>
        <el-radio-group
          :model-value="bannerMode"
          class="menu-pref-options"
          @update:model-value="setBannerMode($event as BannerMode)"
        >
          <el-radio value="light">轻量：44px，只留当前页与常用入口</el-radio>
          <el-radio value="classic">经典：64px，恢复副标题、搜索框与外观控件</el-radio>
        </el-radio-group>
      </div>
      <div class="menu-pref-group">
        <div class="menu-pref-label">主题</div>
        <el-radio-group
          :model-value="themeMode"
          class="menu-pref-options"
          @update:model-value="setTheme($event as ThemeMode)"
        >
          <el-radio v-for="option in THEME_OPTIONS" :key="option.mode" :value="option.mode">
            {{ option.label }}
          </el-radio>
        </el-radio-group>
      </div>
      <div class="menu-pref-group">
        <div class="menu-pref-label">组展开策略（完整导航）</div>
        <el-radio-group v-model="menuPreferences.groupExpand" class="menu-pref-options">
          <el-radio value="smart"
            >智能：自动展开当前组，可手动收起，点击页面其他区域自动收起</el-radio
          >
          <el-radio value="classic">经典：进入子页面后父组保持展开，无法收起</el-radio>
          <el-radio value="manual">手动：仅点击展开，不自动展开</el-radio>
        </el-radio-group>
      </div>
      <template #footer>
        <el-button @click="preferencesVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <!-- ============ 个人信息：常用资料 + 换头像 + 快捷改密 ============ -->
    <UserProfileDialog v-model="profileDialogVisible" />

    <!-- ============ 全部功能：可拖可缩的大面板，收藏也在这里点 ============ -->
    <AllPagesDialog v-model="allPagesOpen" />

    <!-- 通用表单运行时：sys_form_config 里的详情/审批/跨资源表单都从这里打开 -->
    <ConfigurableFormSurfaceHost />
  </div>
</template>

<script setup lang="ts">
import {
  computed,
  nextTick,
  onMounted,
  onUnmounted,
  ref,
  watch,
  type Component,
} from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  ArrowDown,
  Close,
  Document,
  Expand,
  Fold,
  Grid,
  Monitor,
  Moon,
  Plus,
  Search,
  Sunny,
} from '@element-plus/icons-vue'
import AllPagesDialog from './AllPagesDialog.vue'
import NavSearchPalette from './NavSearchPalette.vue'
import ConfigurableFormSurfaceHost from '@cornerstone/core/components/ConfigurableFormSurface/index.vue'
import UserAvatar from '@cornerstone/core/components/UserAvatar.vue'
import UserProfileDialog from '@cornerstone/core/components/UserProfileDialog.vue'
import {
  contributedBannerActions,
  contributedBannerChips,
  contributedHomePages,
} from '@cornerstone/core/extension/module-extensions'
import { useBranding } from '@cornerstone/core/composables/use-branding'
import { useFavoritePages } from '@cornerstone/core/composables/use-favorites'
import { useTheme, type ThemeMode } from '@cornerstone/core/composables/use-theme'
import {
  findMenuNode,
  pathMatchesPrefix,
  useNavModel,
  type SearchablePage,
  type SidebarChildDefinition,
  type SidebarChildGroup,
  type SidebarDefinition,
} from '@cornerstone/core/composables/use-nav-model'
import { useAuthStore } from '@cornerstone/core/stores/auth'
import { useInstitutionStore } from '@cornerstone/core/stores/institution'
import {
  cachedPageLimit,
  useTabsStore,
  type PageTab,
  type TabCloseMode,
  type VisitedPage,
} from '@cornerstone/core/stores/tabs'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const institutionStore = useInstitutionStore()

// 第三方账号绑定完成会带回 ?identityBound=渠道；提示一次后从地址里清掉，刷新不再重复弹
watch(
  () => route.query.identityBound,
  (value) => {
    if (typeof value !== 'string' || !value) {
      return
    }
    ElMessage.success('第三方账号已绑定')
    const query = { ...route.query }
    delete query.identityBound
    router.replace({ path: route.path, query })
  },
  { immediate: true }
)

/** 顶栏胶囊只放得下一行：优先角色中文名，接口没给名称时回落角色码 */
const roleSummary = computed(() => {
  const names = auth.currentUser?.roleNames
  if (names?.length) {
    return names.join(' / ')
  }
  return auth.currentUser?.roles?.join(' / ') || '未分配角色'
})

/** 品牌文案来自系统参数 brand.*：直接刷新进后台时也要拉一次，登录页拉过则复用同一份请求 */
const { brandName, brandTagline, brandMark, loadBranding } = useBranding()

onMounted(() => {
  institutionStore.loadInstitutions()
  loadBranding()
})

/** ================= 外观档位（明亮/夜晚/跟随系统） ================= */
/** 轻量横幅把外观三档收进「界面偏好」弹窗；经典横幅仍保留横幅上的分段控件 */
const { themeMode, setTheme, THEME_OPTIONS } = useTheme()

const THEME_ICONS: Record<ThemeMode, Component> = {
  light: Sunny,
  dark: Moon,
  system: Monitor,
}

/** ================= 组展开策略(本机 localStorage,不同操作习惯可自选;在「界面偏好」弹窗里维护) ================= */

/** 宽栏组展开策略:classic=路由命中强制展开(旧行为),smart=自动展开当前组+可收起+开一收其余+点侧栏外自动收起,manual=纯手动点击展开 */
type GroupExpandMode = 'classic' | 'smart' | 'manual'

interface MenuPreferences {
  groupExpand: GroupExpandMode
}

const MENU_PREFS_STORAGE_KEY = 'cornerstone-menu-preferences'
const defaultMenuPreferences: MenuPreferences = { groupExpand: 'smart' }

function pickValue<T extends string>(value: unknown, allowed: readonly T[], fallback: T): T {
  return allowed.includes(value as T) ? (value as T) : fallback
}

function readStoredMenuPreferences(): MenuPreferences {
  if (typeof window === 'undefined') {
    return { ...defaultMenuPreferences }
  }
  try {
    const stored: Partial<MenuPreferences> = JSON.parse(
      window.localStorage.getItem(MENU_PREFS_STORAGE_KEY) || '{}'
    )
    return {
      groupExpand: pickValue(
        stored.groupExpand,
        ['classic', 'smart', 'manual'] as const,
        defaultMenuPreferences.groupExpand
      ),
    }
  } catch {
    return { ...defaultMenuPreferences }
  }
}

const menuPreferences = ref<MenuPreferences>(readStoredMenuPreferences())
const preferencesVisible = ref(false)
const profileDialogVisible = ref(false)
const searchOpen = ref(false)
/** 「全部功能」大面板：左侧窄栏看全貌的唯一入口，也是收藏页面的地方 */
const allPagesOpen = ref(false)

/** 顶栏业务入口：现算而不是加载时取快照，登记晚于外壳挂载也要出现 */
const bannerActions = computed(() => contributedBannerActions())
/** 顶栏范围芯片（校区一类），落在机构芯片右侧 */
const bannerChips = computed(() => contributedBannerChips())

watch(
  menuPreferences,
  (prefs) => {
    window.localStorage.setItem(MENU_PREFS_STORAGE_KEY, JSON.stringify(prefs))
  },
  { deep: true }
)

/** ================= 导航数据模型(宽窄两态共用) ================= */

/**
 * 菜单树 → 分组 → 页面的推导整体收在 `composables/use-nav-model.ts`。
 * 「全部功能」面板(AllPagesDialog)、Ctrl+K 搜索、窄栏的常用/收藏渲染的都是同一份数据——
 * 各算一遍就会出现"目录里有的页面侧边栏没有、或者顺序不一致"，那正是前端第二份导航事实源的老毛病。
 */
const {
  sidebarDefinitions,
  navGroups,
  searchablePages,
  pageByPath,
  resolveVisibleChildren,
  resolveVisibleChildGroups,
  hasVisibleChild,
  displayLabel,
  isGroupTitleRedundant,
} = useNavModel()

/** ================= 横幅上下文(当前页在导航里的位置) ================= */

/** 当前路由命中的导航位置:子页优先,其次顶层直达项;都没命中就是空,由 pageTitle 兜底 */
const currentPageTrail = computed(() => {
  for (const group of navGroups.value) {
    for (const item of group.items) {
      const child = resolveVisibleChildren(item).find((entry) => isNavItemActive(entry))
      if (child) {
        return { groupLabel: group.label, parentLabel: displayLabel(item), label: child.label }
      }
      if (isNavItemActive(item)) {
        // 顶层节点自己就是一张页面时（如公告中心），组名与页名同源，来路不再重复一遍
        return {
          groupLabel: isGroupTitleRedundant(group) ? '' : group.label,
          parentLabel: '',
          label: displayLabel(item),
        }
      }
    }
  }
  return { groupLabel: '', parentLabel: '', label: '' }
})

/** 面包屑只装"来路",末级名已经在横幅大标题上,不重复第三遍;组名与目录名同名时只留一处 */
const crumbText = computed(() => {
  const trail = currentPageTrail.value
  return [...new Set([trail.groupLabel, trail.parentLabel].filter(Boolean))].join(' / ')
})

/**
 * 页签标题与横幅标题的取值：带 meta.ownTitle 的页面（如列表配置编辑页）由页面自己按数据
 * 改写页签名（tabs.setLabel），不走菜单前缀匹配——否则 /system/list-configs/edit/1 会被
 * 前缀匹配成「列表配置」，和列表页签同名。
 */
function isOwnTitleRoute(meta: unknown): boolean {
  return Boolean((meta as { ownTitle?: boolean } | null | undefined)?.ownTitle)
}

const pageTitle = computed(() => {
  const tabLabel = tabs.tabs.find((tab) => tab.path === route.path)?.label
  if (route.meta.ownTitle) {
    return tabLabel || (route.meta.title as string | undefined) || brandName.value
  }
  return (
    currentPageTrail.value.label ||
    tabLabel ||
    titleOfPath(route.path) ||
    // 不在菜单树里的固定页自带 meta.title，别让它显示成产品名
    (route.meta.title as string | undefined) ||
    brandName.value
  )
})

/** ================= 当前页匹配(页签标题 / 高亮) ================= */

/**
 * 路径 → 菜单节点标题(子项优先于父项)。菜单树还没就绪时返回 null,
 * 由调用方回退到页签登记时记下的标题。
 */
function titleOfPath(path: string): string | null {
  for (const item of sidebarDefinitions.value) {
    for (const child of resolveVisibleChildren(item)) {
      if (child.prefixes.some((prefix) => pathMatchesPrefix(path, prefix))) {
        return child.title
      }
    }
  }
  const matched = sidebarDefinitions.value.find((item) =>
    item.prefixes.some((prefix) => pathMatchesPrefix(path, prefix))
  )
  if (!matched) {
    return null
  }
  // 带 menuCode 的顶层项与目录子项同口径:标题跟着菜单节点走,后台改名页签同步
  const nodeName = matched.menuCode
    ? findMenuNode(auth.currentMenus, matched.menuCode)?.menuName
    : null
  return nodeName || matched.title
}

/** ================= 多页签(切页不丢现场) ================= */

const tabs = useTabsStore()

/** keep-alive 缓存上限随打开的页签数增长（页签不再设上限淘汰，打开的都该能切回来） */
const cacheLimit = computed(() => cachedPageLimit(tabs.tabs.length))

/**
 * 固定页签（首页）：由壳工程在装配清单经 registerHomePage 登记，底座不写死 /dashboard。
 * 即使还没访问过，也要先补在页签栏最前，且任何关闭方式都带不走。
 */
tabs.setPinedPaths(contributedHomePages())

function ensurePinedTabs() {
  tabs.ensurePined(
    contributedHomePages().map((path) => ({
      path,
      fullPath: path,
      label: titleOfPath(path) || '',
    }))
  )
}

/** 路由落定即登记页签;纯 redirect 记录没有组件,不占页签 */
watch(
  () => route.fullPath,
  () => {
    if (!route.name) {
      return
    }
    const metaTitle = route.meta.title as string | undefined
    const ownTitle = isOwnTitleRoute(route.meta)
    const existing = tabs.tabs.find((item) => item.path === route.path)
    const page = {
      path: route.path,
      fullPath: route.fullPath,
      // ownTitle 页（如列表配置编辑）标题由页面按数据改写，已开着时保留当前标题，
      // 不能被 meta.title 覆盖回「编辑列表配置」；其余页面取菜单名，不在菜单树里的用路由自带标题
      label: ownTitle
        ? existing?.label || metaTitle || ''
        : titleOfPath(route.path) || metaTitle || '',
    }
    tabs.open(page)
    if (!route.meta.hideInHistory) {
      tabs.rememberVisit(page)
    }
    if (auth.currentUser) {
      ensurePinedTabs()
    }
  },
  { immediate: true }
)

/** 登录完成（含退出后重新登录）把固定页签补回栏内 */
watch(
  () => auth.currentUser,
  (user) => {
    if (user) {
      ensurePinedTabs()
    }
  }
)

/** 菜单树晚到或后台改过菜单名:所有页签(含未激活的)按最新菜单重算标题 */
watch(
  () => auth.currentMenus,
  () => {
    for (const tab of tabs.tabs) {
      // 页面自己管标题的页签（ownTitle）不能被菜单前缀匹配改写回「列表配置」
      if (isOwnTitleRoute(router.resolve(tab.path).meta)) {
        continue
      }
      const title = titleOfPath(tab.path)
      if (title) {
        tab.label = title
      }
    }
    tabs.renameVisits(titleOfPath)
    if (auth.currentUser) {
      ensurePinedTabs()
    }
  }
)

/** 本机页签偏好:与界面偏好一样只存当前浏览器,不随账号同步 */
watch(
  () => tabs.tabs,
  () => tabs.persist(),
  { deep: true }
)

/**
 * 切换/重置机构后让全部页签换 key:失活页面的 watch 在缓存期间不会补跑,
 * 光靠它们自己拉数会把上一个机构的数据留在页签里。
 */
watch(
  () => institutionStore.currentInstitutionId,
  (id, prevId) => {
    if (prevId && id !== prevId) {
      tabs.refreshAll()
    }
  }
)

/** 恢复出来的页签/历史记录可能指向已卸载模块的路由,进不去就不留着 */
function isReachable(path: string): boolean {
  return router.resolve(path).matched.some((record) => record.name)
}

onMounted(() => {
  for (const tab of [...tabs.tabs]) {
    if (!isReachable(tab.path)) {
      tabs.closeGroup('single', tab.path)
    }
  }
  tabs.pruneHistory(isReachable)
})

function activateTab(path: string) {
  const tab = tabs.tabs.find((item) => item.path === path)
  if (!tab || path === route.path) {
    return
  }
  router.push(tab.fullPath)
}

/**
 * 关闭一组页签（× / 中键 / 右键菜单的关闭当前/其他/左侧/右侧共用）。
 *
 * 先逐条问被关页签登记的关闭前守卫（未保存的编辑页签）：任何一条拒绝就整个取消，
 * 页签与路由都不动。当前页会被带走时，先导航到幸存页签、导航成功后再真正删页签——
 * 老写法是先删页签再跳转，守卫拦下来时页签已经没了、当前页也会留在空壳上。
 */
async function closeTabs(mode: TabCloseMode, targetPath: string) {
  const closing = tabs.closingPaths(mode, targetPath)
  if (!closing.length) {
    return
  }
  for (const path of closing) {
    if (!(await tabs.confirmClose(path))) {
      return
    }
  }
  if (closing.includes(tabs.activePath)) {
    const fallback = tabs.fallbackAfterClose(mode, targetPath)
    if (fallback) {
      const failure = await router.push(fallback)
      if (failure) {
        return
      }
    }
  }
  const next = tabs.closeGroup(mode, targetPath)
  if (next) {
    router.push(next)
  }
}

/** 关闭一条:× 按钮、鼠标中键、右键菜单的"关闭当前"共用 */
function closeTab(path: string) {
  void closeTabs('single', path)
}

function onTabAuxClick(path: string, event: MouseEvent) {
  // 浏览器习惯:中键点页签即关闭；固定页签不带关闭
  if (event.button === 1 && tabs.closable && !tabs.isPined(path)) {
    closeTab(path)
  }
}

/** ================= 页签右键菜单 ================= */

/** 菜单里的动作:刷新不改页签列表,其余四种是按被右键页签算的关闭范围 */
type TabMenuAction = 'refresh' | TabCloseMode

const TAB_MENU_WIDTH = 152
const TAB_MENU_HEIGHT = 172

const tabMenu = ref<{ path: string; x: number; y: number } | null>(null)

/** 被右键页签的位置:左侧/右侧两项的可用范围按它算 */
const tabMenuIndex = computed(() =>
  tabMenu.value ? tabs.tabs.findIndex((item) => item.path === tabMenu.value?.path) : -1
)

const tabMenuActions = computed<Array<{ label: string; action: TabMenuAction; enabled: boolean }>>(
  () => {
    const index = tabMenuIndex.value
    const total = tabs.tabs.length
    const targetPined = tabMenu.value ? tabs.isPined(tabMenu.value.path) : false
    /** 可关闭的普通页签（固定页签任何模式都关不掉，不能为它点亮菜单项） */
    const closableOther = (from: number, to: number): boolean =>
      tabs.tabs.slice(from, to).some((item) => !tabs.isPined(item.path))
    const closableExceptTarget = tabs.tabs.some(
      (item) => item.path !== tabMenu.value?.path && !tabs.isPined(item.path)
    )
    return [
      { label: '刷新页面', action: 'refresh', enabled: true },
      { label: '关闭当前', action: 'single', enabled: total > 1 && !targetPined },
      { label: '关闭其他', action: 'others', enabled: closableExceptTarget },
      { label: '关闭左侧', action: 'left', enabled: index > 0 && closableOther(0, index) },
      {
        label: '关闭右侧',
        action: 'right',
        enabled: index >= 0 && index < total - 1 && closableOther(index + 1, total),
      },
    ]
  }
)

function openTabMenu(tab: PageTab, event: MouseEvent) {
  tabMenu.value = {
    path: tab.path,
    x: Math.max(8, Math.min(event.clientX, window.innerWidth - TAB_MENU_WIDTH - 8)),
    y: Math.max(8, Math.min(event.clientY, window.innerHeight - TAB_MENU_HEIGHT - 8)),
  }
}

async function runTabMenu(action: TabMenuAction) {
  const target = tabMenu.value
  tabMenu.value = null
  if (!target) {
    return
  }
  if (action === 'refresh') {
    // 刷新是重挂页面，未保存的编辑草稿会丢：先过一遍该页签的关闭前守卫
    if (!(await tabs.confirmClose(target.path))) {
      return
    }
    tabs.refresh(target.path)
    return
  }
  await closeTabs(action, target.path)
}

/** ================= 页签拖拽排序 ================= */

const draggingIndex = ref<number | null>(null)

function onTabDragStart(index: number, event: DragEvent) {
  if (tabs.tabs[index] && tabs.isPined(tabs.tabs[index].path)) {
    // 固定页签钉在栏最前，不参与拖拽排序
    return
  }
  draggingIndex.value = index
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'move'
    // Firefox 要求先 setData 才允许拖拽,值本身用不上
    event.dataTransfer.setData('text/plain', tabs.tabs[index]?.path ?? '')
  }
}

function onTabDrop(index: number) {
  if (draggingIndex.value !== null) {
    tabs.move(draggingIndex.value, index)
  }
  draggingIndex.value = null
}

/** ================= 最近查看 ================= */

/** 行尾那个入口的位置;菜单是右对齐挂在入口下面的 */
const HISTORY_MENU_WIDTH = 220

const historyButtonRef = ref<HTMLElement | null>(null)
const historyMenu = ref<{ x: number; y: number } | null>(null)

/** 已经开着的历史记录只是切过去,不另开页签,所以给个区别标记 */
const openedPaths = computed(() => new Set(tabs.tabs.map((tab) => tab.path)))

function toggleHistoryMenu() {
  if (historyMenu.value) {
    historyMenu.value = null
    return
  }
  const rect = historyButtonRef.value?.getBoundingClientRect()
  if (!rect) {
    return
  }
  tabMenu.value = null
  historyMenu.value = {
    x: Math.max(8, rect.right - HISTORY_MENU_WIDTH),
    y: rect.bottom + 6,
  }
}

/** 点历史记录:没开过就等于新开一页,开过就是切回它最近那次的位置 */
function goVisited(page: VisitedPage) {
  historyMenu.value = null
  if (page.path === route.path) {
    return
  }
  router.push(page.fullPath)
}

/** 页签多到溢出时,切过去的页签要自己滚进可视区(block: nearest 避免顺带把页面滚走) */
const tabStripRef = ref<HTMLElement | null>(null)

watch(
  () => tabs.activePath,
  async () => {
    await nextTick()
    tabStripRef.value
      ?.querySelector('.app-tab.is-active')
      ?.scrollIntoView({ inline: 'nearest', block: 'nearest' })
  }
)

function isNavItemActive(item: { prefixes: string[] }) {
  return item.prefixes.some((prefix) => pathMatchesPrefix(route.path, prefix))
}

function isChildActive(child: SidebarChildDefinition) {
  return child.prefixes.some((prefix) => pathMatchesPrefix(route.path, prefix))
}

/** 完整模式:可展开父菜单的展开态,策略由「界面偏好-组展开策略」控制 */
const openGroups = ref(new Set<string>())

/** 宽栏二级目录的分组展开态；key 为 `${顶层项 key}::${二级目录 key}` */
const openSubGroups = ref(new Set<string>())

function routeMatchesItem(item: { prefixes: string[] }) {
  return item.prefixes.some((prefix) => pathMatchesPrefix(route.path, prefix))
}

function isGroupOpen(item: SidebarDefinition) {
  if (menuPreferences.value.groupExpand === 'classic') {
    return openGroups.value.has(item.key) || routeMatchesItem(item)
  }
  return openGroups.value.has(item.key)
}

function toggleGroup(item: SidebarDefinition) {
  const key = item.key
  const next = new Set(openGroups.value)
  if (next.has(key)) {
    next.delete(key)
  } else {
    if (menuPreferences.value.groupExpand === 'smart') {
      // 手风琴:展开一个组时收起其余组
      next.clear()
    }
    next.add(key)
  }
  openGroups.value = next
}

function subGroupKey(item: SidebarDefinition, group: SidebarChildGroup) {
  return `${item.key}::${group.key}`
}

function visibleChildGroups(item: SidebarDefinition) {
  return resolveVisibleChildGroups(item)
}

/** 二级目录多于一个时才显示组头：单组直接平铺，不凭空多一层 */
function showSubgroupHeaders(item: SidebarDefinition) {
  return visibleChildGroups(item).length > 1
}

/**
 * 直属页面组（label 为空）没有组名可显示：不加折叠头、常驻展开，
 * 否则会在二级目录中间冒出一个只有数字角标的空按钮。
 */
function showSubgroupHeader(item: SidebarDefinition, group: SidebarChildGroup) {
  return showSubgroupHeaders(item) && Boolean(group.label)
}

function isSubGroupOpen(item: SidebarDefinition, group: SidebarChildGroup) {
  return openSubGroups.value.has(subGroupKey(item, group))
}

function subgroupHasActive(group: SidebarChildGroup) {
  return group.pages.some((child) => isChildActive(child))
}

function toggleSubGroup(item: SidebarDefinition, group: SidebarChildGroup) {
  const key = subGroupKey(item, group)
  const next = new Set(openSubGroups.value)

  if (next.has(key)) {
    next.delete(key)
    openSubGroups.value = next
    return
  }

  if (menuPreferences.value.groupExpand === 'smart') {
    // 与顶层一致：smart 下手风琴，展开一组收起同项的其余组
    for (const entry of visibleChildGroups(item)) {
      next.delete(subGroupKey(item, entry))
    }
  }
  next.add(key)
  openSubGroups.value = next
}

/**
 * 路由/菜单/偏好变化时同步二级分组：
 * - smart：只展开当前页所在组（不在任何组里时展开第一组）；
 * - classic：保证当前组展开，不收起用户自己展开的其他组；
 * - manual：保持用户手动状态。
 */
function syncSubGroupOpenState() {
  const mode = menuPreferences.value.groupExpand
  if (mode === 'manual') {
    return
  }
  const next = mode === 'smart' ? new Set<string>() : new Set(openSubGroups.value)
  const validKeys = new Set<string>()
  for (const item of sidebarDefinitions.value) {
    const groups = visibleChildGroups(item)
    if (!groups.length) {
      continue
    }
    for (const group of groups) {
      validKeys.add(subGroupKey(item, group))
    }
    const target = groups.find((group) => subgroupHasActive(group)) ?? groups[0]
    next.add(subGroupKey(item, target))
  }
  // 菜单改过之后清掉已经不存在的 key，避免 Set 越攒越大
  openSubGroups.value = new Set([...next].filter((key) => validKeys.has(key)))
}

/** smart 模式下 openGroups 是展开态唯一来源:路由切换/菜单树就绪时只展开当前页所在组 */
watch(
  [() => route.path, () => auth.currentMenus, () => menuPreferences.value.groupExpand],
  () => {
    if (menuPreferences.value.groupExpand === 'smart') {
      const activeParent = sidebarDefinitions.value.find(
        (item) => hasVisibleChild(item) && routeMatchesItem(item)
      )
      openGroups.value = activeParent ? new Set([activeParent.key]) : new Set()
    }
    syncSubGroupOpenState()
  },
  { immediate: true }
)

function visibleChildren(item: SidebarDefinition) {
  return resolveVisibleChildren(item)
}

/** ================= 导航模式(完整 / 图标窄栏) ================= */

const NAV_MODE_STORAGE_KEY = 'cornerstone-nav-mode'
type NavMode = 'full' | 'rail'

/** 默认走图标导航:横幅已经给出当前页与来路,宽栏那 232px 留给内容表 */
function readStoredNavMode(): NavMode {
  if (typeof window === 'undefined') {
    return 'rail'
  }
  return window.localStorage.getItem(NAV_MODE_STORAGE_KEY) === 'full' ? 'full' : 'rail'
}

const navMode = ref<NavMode>(readStoredNavMode())

/** ================= 横幅模式(轻量 44px / 经典 64px) ================= */

const BANNER_MODE_STORAGE_KEY = 'cornerstone-banner-mode'
type BannerMode = 'light' | 'classic'

/** 默认轻量横幅；经典横幅把原来的 64px 大横幅整套尺寸还回来，页签样式不变 */
function readStoredBannerMode(): BannerMode {
  if (typeof window === 'undefined') {
    return 'light'
  }
  return window.localStorage.getItem(BANNER_MODE_STORAGE_KEY) === 'classic' ? 'classic' : 'light'
}

const bannerMode = ref<BannerMode>(readStoredBannerMode())

const shellClass = computed(() => ({
  'is-rail': navMode.value === 'rail',
  'is-full': navMode.value === 'full',
  'is-banner-classic': bannerMode.value === 'classic',
}))

function setNavMode(mode: NavMode) {
  navMode.value = mode
  window.localStorage.setItem(NAV_MODE_STORAGE_KEY, mode)
}

function setBannerMode(mode: BannerMode) {
  bannerMode.value = mode
  window.localStorage.setItem(BANNER_MODE_STORAGE_KEY, mode)
}

/** ================= 图标导航：列宽拖动 + 图标/文字切换 ================= */

/**
 * 窄栏的本机偏好（只存本机，不随账号同步，和组展开策略同一口径）：
 * - `iconWidth` / `labelWidth`：两种显示模式各记一档列宽，切换模式时直接换成目标档。
 *   不是拿当前宽度去钳：拖到 200px 的图标栏切成文字不该被压回 132，切回来也不该丢掉 200。
 *   图标模式 68~240px（44px 图标格 + 两侧留白），文字模式 132~240px（放得下四五个字的页名）；
 * - `railDisplay`：`icon` 只显示图标（默认，窄栏的本意），`label` 图标 + 页名；
 * - `recentHeight`：常用段的高度上限（px），`null` 表示按内容撑开。
 *   收藏多的人不想让常用占满整列，在常用/收藏之间的短横线上拖一把就能压矮，常用在框内自己滚。
 */
type RailDisplay = 'icon' | 'label'

interface RailPreferences {
  railDisplay: RailDisplay
  iconWidth: number
  labelWidth: number
  recentHeight: number | null
}

const RAIL_PREFS_STORAGE_KEY = 'cornerstone-rail-prefs'
const RAIL_WIDTH_MIN_ICON = 68
const RAIL_WIDTH_MIN_LABEL = 132
/** 文字模式的默认档：132 只是下限（四五个字），168 才能让多数页名整行露出 */
const RAIL_WIDTH_DEFAULT_LABEL = 168
const RAIL_WIDTH_MAX = 240
/** 常用段至少留一行图标 + 小标题，再矮就没法点了 */
const RAIL_RECENT_HEIGHT_MIN = 72
const RAIL_RECENT_HEIGHT_MAX = 600

const defaultRailPreferences: RailPreferences = {
  railDisplay: 'icon',
  iconWidth: RAIL_WIDTH_MIN_ICON,
  labelWidth: RAIL_WIDTH_DEFAULT_LABEL,
  recentHeight: null,
}

/** 列宽按显示模式钳制：图标模式的 68px 放不下页名，文字模式的下限是 132px */
function clampRailWidth(width: number, display: RailDisplay): number {
  const min = display === 'label' ? RAIL_WIDTH_MIN_LABEL : RAIL_WIDTH_MIN_ICON
  return Math.min(RAIL_WIDTH_MAX, Math.max(min, Math.round(width)))
}

function clampRecentHeight(height: number): number {
  return Math.min(RAIL_RECENT_HEIGHT_MAX, Math.max(RAIL_RECENT_HEIGHT_MIN, Math.round(height)))
}

function readStoredRailPreferences(): RailPreferences {
  if (typeof window === 'undefined') {
    return { ...defaultRailPreferences }
  }
  try {
    const stored = JSON.parse(
      window.localStorage.getItem(RAIL_PREFS_STORAGE_KEY) || '{}'
    ) as Partial<RailPreferences & { railWidth: number }>
    const display = pickValue(
      stored.railDisplay,
      ['icon', 'label'] as const,
      defaultRailPreferences.railDisplay
    )
    const readNumber = (value: unknown): number | null =>
      typeof value === 'number' && Number.isFinite(value) ? value : null
    // 旧版本只存一档 railWidth：归到当时所在模式的档位，另一档用默认值
    const legacyWidth = readNumber(stored.railWidth)
    const iconWidth = clampRailWidth(
      readNumber(stored.iconWidth) ?? (display === 'icon' ? legacyWidth : null) ?? RAIL_WIDTH_MIN_ICON,
      'icon'
    )
    const labelWidth = clampRailWidth(
      readNumber(stored.labelWidth) ??
        (display === 'label' ? legacyWidth : null) ??
        RAIL_WIDTH_DEFAULT_LABEL,
      'label'
    )
    const recentHeight = readNumber(stored.recentHeight)
    return {
      railDisplay: display,
      iconWidth,
      labelWidth,
      recentHeight: recentHeight === null ? null : clampRecentHeight(recentHeight),
    }
  } catch {
    return { ...defaultRailPreferences }
  }
}

const railPreferences = ref<RailPreferences>(readStoredRailPreferences())
const railDisplay = computed(() => railPreferences.value.railDisplay)
/** 当前模式记着的那一档列宽 */
const railWidth = computed(() =>
  railDisplay.value === 'label' ? railPreferences.value.labelWidth : railPreferences.value.iconWidth
)
const railResizing = ref(false)
const recentResizing = ref(false)
/** 常用段容器，拖动起点要读它的实际高度（还没手动压过时 recentHeight 是 null） */
const recentGroupRef = ref<HTMLElement | null>(null)
/** 常用段的实测高度：没手动压过时偏好是 null，无障碍读数仍要给出当前值 */
const recentGroupHeight = ref(0)

/** 常用段的高度上限；null 时不设上限，按内容撑开 */
const recentGroupStyle = computed(() =>
  railPreferences.value.recentHeight === null
    ? undefined
    : { maxHeight: `${railPreferences.value.recentHeight}px` }
)

/**
 * 量出常用段的实际高度给 `aria-valuenow` 用。没手动压过时是"按内容撑开"，
 * 高度随常用页数量变化，只能靠 ResizeObserver 跟着更新。
 */
let recentGroupObserver: ResizeObserver | null = null
watch(recentGroupRef, (el) => {
  recentGroupObserver?.disconnect()
  recentGroupObserver = null
  if (!el) {
    return
  }
  recentGroupHeight.value = Math.round(el.getBoundingClientRect().height)
  recentGroupObserver = new ResizeObserver(() => {
    recentGroupHeight.value = Math.round(el.getBoundingClientRect().height)
  })
  recentGroupObserver.observe(el)
})

/**
 * 网格列宽。完整导航固定 232px（那一栏的内容宽度是设计好的，不开放拖动）；
 * 图标导航用本机偏好里的宽度，`--nav-col` 在根元素上内联覆盖样式表里的默认值。
 */
const navColWidth = computed(() =>
  navMode.value === 'rail' ? `${railWidth.value}px` : '232px'
)

watch(
  railPreferences,
  (prefs) => {
    window.localStorage.setItem(RAIL_PREFS_STORAGE_KEY, JSON.stringify(prefs))
  },
  { deep: true }
)

/** 改当前模式的列宽，只写当前模式那一档 */
function setRailWidth(width: number) {
  const next = clampRailWidth(width, railDisplay.value)
  railPreferences.value =
    railDisplay.value === 'label'
      ? { ...railPreferences.value, labelWidth: next }
      : { ...railPreferences.value, iconWidth: next }
}

/** 切换图标/文字：列宽跟着换成目标模式记着的那一档（图标 68 / 文字 168 起） */
function toggleRailDisplay() {
  railPreferences.value = {
    ...railPreferences.value,
    railDisplay: railPreferences.value.railDisplay === 'label' ? 'icon' : 'label',
  }
}

/** 双击把手：当前模式回到默认宽度（图标 68 / 文字 168），另一档不受影响 */
function resetRailWidth() {
  setRailWidth(railDisplay.value === 'label' ? RAIL_WIDTH_DEFAULT_LABEL : RAIL_WIDTH_MIN_ICON)
}

/**
 * 拖动把手改列宽。用 pointer 事件而不是 mouse：触控板/触屏同一套代码。
 * 监听挂在 window 上而不是把手上——指针拖出 10px 的命中区（甚至拖出窗口）时
 * 仍能收到 pointermove / pointerup，不会出现"松了手列宽还在跟着鼠标走"。
 * 指针捕获只是锦上添花：某些环境（合成事件、已释放的指针）会抛 NotFoundError，
 * 拿不到就算了，window 监听已经把拖动兜住了。
 * 拖动中给根元素挂 `is-resizing` 关掉列宽的过渡动画——带过渡拖起来是"追着鼠标跑"。
 */
let railResizeStartX = 0
let railResizeStartWidth = 0

function onRailResizeStart(event: PointerEvent) {
  if (event.button !== 0) {
    return
  }
  const handle = event.currentTarget as HTMLElement
  try {
    handle.setPointerCapture(event.pointerId)
  } catch {
    /* 没有可捕获的活动指针，靠下面的 window 监听照常拖 */
  }
  railResizeStartX = event.clientX
  railResizeStartWidth = railWidth.value
  railResizing.value = true
  window.addEventListener('pointermove', onRailResizeMove)
  window.addEventListener('pointerup', onRailResizeEnd)
  window.addEventListener('pointercancel', onRailResizeEnd)
  event.preventDefault()
}

function onRailResizeMove(event: PointerEvent) {
  if (!railResizing.value) {
    return
  }
  setRailWidth(railResizeStartWidth + (event.clientX - railResizeStartX))
}

function onRailResizeEnd() {
  window.removeEventListener('pointermove', onRailResizeMove)
  window.removeEventListener('pointerup', onRailResizeEnd)
  window.removeEventListener('pointercancel', onRailResizeEnd)
  railResizing.value = false
}

/** 键盘可调：把手可聚焦，左右方向键 ±8px（Shift 加速到 24px），回车/空格复位 */
function onRailResizeKeydown(event: KeyboardEvent) {
  const step = event.shiftKey ? 24 : 8
  if (event.key === 'ArrowLeft' || event.key === 'ArrowRight') {
    event.preventDefault()
    const delta = event.key === 'ArrowLeft' ? -step : step
    setRailWidth(railWidth.value + delta)
    return
  }
  if (event.key === 'Enter' || event.key === ' ') {
    event.preventDefault()
    resetRailWidth()
  }
}

/** 双击分隔线 / 键盘回车：常用段恢复按内容撑开 */
function resetRecentHeight() {
  railPreferences.value = { ...railPreferences.value, recentHeight: null }
}

/**
 * 常用 / 收藏之间的短横线是竖向拖动把手：往上拖压矮常用，往下拖放开。
 * 常用段本身 `overflow-y: auto`，压矮后在里面自己滚，收藏永远够得着。
 * 拖动起点取容器的实际高度而不是偏好值——还没手动压过时偏好是 null（按内容撑开），
 * 这时得先从 DOM 量出当前撑开的高度，否则第一拖会从 0 开始跳。
 */
let recentResizeStartY = 0
let recentResizeStartHeight = 0

function onRecentResizeStart(event: PointerEvent) {
  if (event.button !== 0) {
    return
  }
  const handle = event.currentTarget as HTMLElement
  try {
    handle.setPointerCapture(event.pointerId)
  } catch {
    /* 同右缘把手：没有可捕获的指针也不影响 window 监听兜底 */
  }
  recentResizeStartY = event.clientY
  recentResizeStartHeight =
    recentGroupRef.value?.getBoundingClientRect().height ??
    railPreferences.value.recentHeight ??
    RAIL_RECENT_HEIGHT_MIN
  recentResizing.value = true
  window.addEventListener('pointermove', onRecentResizeMove)
  window.addEventListener('pointerup', onRecentResizeEnd)
  window.addEventListener('pointercancel', onRecentResizeEnd)
  event.preventDefault()
}

function onRecentResizeMove(event: PointerEvent) {
  if (!recentResizing.value) {
    return
  }
  railPreferences.value = {
    ...railPreferences.value,
    recentHeight: clampRecentHeight(recentResizeStartHeight + (event.clientY - recentResizeStartY)),
  }
}

function onRecentResizeEnd() {
  window.removeEventListener('pointermove', onRecentResizeMove)
  window.removeEventListener('pointerup', onRecentResizeEnd)
  window.removeEventListener('pointercancel', onRecentResizeEnd)
  recentResizing.value = false
}

/** 键盘可调：上下方向键 ±16px（Shift 48px），回车/空格恢复按内容撑开 */
function onRecentResizeKeydown(event: KeyboardEvent) {
  const step = event.shiftKey ? 48 : 16
  if (event.key === 'ArrowUp' || event.key === 'ArrowDown') {
    event.preventDefault()
    const base =
      railPreferences.value.recentHeight ??
      recentGroupRef.value?.getBoundingClientRect().height ??
      RAIL_RECENT_HEIGHT_MIN
    railPreferences.value = {
      ...railPreferences.value,
      recentHeight: clampRecentHeight(base + (event.key === 'ArrowUp' ? -step : step)),
    }
    return
  }
  if (event.key === 'Enter' || event.key === ' ') {
    event.preventDefault()
    resetRecentHeight()
  }
}

/**
 * 窄栏的 常用 + 收藏。
 *
 * - 常用：最近点过的页面（`stores/tabs.ts` 的 history 决定谁进谁出），**位置进去就固定**，
 *   不按最后访问时间重排；
 * - 收藏：在「全部功能」面板里点星加进来的，新的追加在末尾，可上下拖动排序。
 *
 * 两边都只存路径，名称与图标从 `pageByPath` 实时取——菜单改名、换图标就跟着变；
 * 查不到（授权被收回、页面下线）就不渲染。收藏优先：同一页同时在这两段里时只留在收藏段，
 * 免得窄栏里挂两颗一样的图标。
 */
const MAX_RECENT_RAIL_PAGES = 6

/**
 * 窄栏悬停名称的统一参数。用 Element Plus tooltip 而不是原生 `title`：
 * - `showAfter: 0`：原生 title 要悬停约一秒才冒出来，客户等不到；图标没配或长得一样时，
 *   名字是唯一的辨识手段，必须"放上去就看见"；
 * - `hideAfter: 0`：相邻图标之间移动时不让上一条继续悬着，避免两个标签同时出现；
 * - `enterable: false`：它只是一个名称标签，不该能移进去停留。
 */
const RAIL_TIP = {
  placement: 'right' as const,
  effect: 'light' as const,
  popperClass: 'rail-tip',
  showAfter: 0,
  hideAfter: 0,
  enterable: false,
}

const { favoritePaths, toggleFavorite, moveFavorite } = useFavoritePages()

/**
 * 常用栏的位置存本机：只存"图标按什么顺序排"，名称与图标仍从菜单树实时取。
 * 换账号后成员按新的浏览历史重算，旧顺序里查不到的路径自然被丢掉。
 */
const RECENT_ORDER_STORAGE_KEY = 'cornerstone-rail-recent-order'

function readStoredRecentOrder(): string[] {
  if (typeof window === 'undefined') {
    return []
  }
  try {
    const stored = JSON.parse(window.localStorage.getItem(RECENT_ORDER_STORAGE_KEY) || '[]')
    return Array.isArray(stored)
      ? stored.filter((item): item is string => typeof item === 'string')
      : []
  } catch {
    return []
  }
}

const recentOrder = ref<string[]>(readStoredRecentOrder())

/**
 * 常用的成员：最近点过的几个页面（去掉已收藏的，同一页只在收藏段出现一次）。
 * **谁进谁出**照旧按最近访问算——最久没点的那个让位给新页面。
 */
const recentMembers = computed<SearchablePage[]>(() => {
  const favoriteSet = new Set(favoritePaths.value)
  const pages: SearchablePage[] = []
  for (const item of tabs.history) {
    if (pages.length >= MAX_RECENT_RAIL_PAGES) {
      break
    }
    if (favoriteSet.has(item.path)) {
      continue
    }
    const page = pageByPath.value.get(item.path)
    if (page) {
      pages.push(page)
    }
  }
  return pages
})

/**
 * 常用栏的位置一旦定下就不再动：新进列表的排在末尾，其余保持原位。
 *
 * 以前直接按"最后访问时间"排，每点一个页面整列就重排一次——鼠标底下那颗图标刚认熟就换了
 * 位置，客户的原话是"跳来跳去看不懂"。位置稳定比"最近的在最上面"重要得多：
 * 频繁用的页面靠"不会被挤出去"留在常用里，而不是靠往上跳。
 */
const recentRailPages = computed<SearchablePage[]>(() => {
  const members = recentMembers.value
  const byPath = new Map(members.map((page) => [page.to, page]))
  const ordered: SearchablePage[] = []
  for (const path of recentOrder.value) {
    const page = byPath.get(path)
    if (page) {
      ordered.push(page)
    }
  }
  const placed = new Set(ordered.map((page) => page.to))
  for (const page of members) {
    if (!placed.has(page.to)) {
      ordered.push(page)
    }
  }
  return ordered
})

// 把算出来的顺序写回本机：只在成员真的增删时写，日常导航不碰存储
watch(
  recentRailPages,
  (pages) => {
    const next = pages.map((page) => page.to)
    const changed =
      next.length !== recentOrder.value.length ||
      next.some((path, index) => path !== recentOrder.value[index])
    if (changed) {
      recentOrder.value = next
      if (typeof window !== 'undefined') {
        window.localStorage.setItem(RECENT_ORDER_STORAGE_KEY, JSON.stringify(next))
      }
    }
  },
  { immediate: true }
)

const favoriteRailPages = computed<SearchablePage[]>(() =>
  favoritePaths.value
    .map((path) => pageByPath.value.get(path))
    .filter((page): page is SearchablePage => Boolean(page))
)

/**
 * 收藏拖动排序。目标是"插到哪一格之前"，不是两两交换——交换在长列表里对不准，
 * 插入线能直接看见落点。`dropFavoriteIndex` 取 0..length，等于 length 表示落到最后。
 * 拖动结束浏览器不会再补发 click（指针移动过的话），所以不会误打开页面。
 */
const dragFavoriteIndex = ref<number | null>(null)
const dropFavoriteIndex = ref<number | null>(null)

function onFavoriteDragStart(index: number, event: DragEvent) {
  dragFavoriteIndex.value = index
  dropFavoriteIndex.value = null
  // Firefox 必须往 dataTransfer 里放点东西拖拽才会真正开始
  event.dataTransfer?.setData('text/plain', favoriteRailPages.value[index]?.to ?? '')
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'move'
  }
}

/** 指针在目标图标上半区就插到它前面，下半区就插到它后面 */
function onFavoriteDragOver(index: number, event: DragEvent) {
  if (dragFavoriteIndex.value === null) {
    return
  }
  const box = (event.currentTarget as HTMLElement).getBoundingClientRect()
  const next = event.clientY > box.top + box.height / 2 ? index + 1 : index
  // 落回原位（自己前面/后面）不算移动：不画插入线，免得指向一个松手什么都不变的位置
  dropFavoriteIndex.value =
    next === dragFavoriteIndex.value || next === dragFavoriteIndex.value + 1 ? null : next
}

function onFavoriteDrop() {
  if (dragFavoriteIndex.value === null || dropFavoriteIndex.value === null) {
    return
  }
  moveFavorite(dragFavoriteIndex.value, dropFavoriteIndex.value)
  dragFavoriteIndex.value = null
  dropFavoriteIndex.value = null
}

/** 拖到列表外松手、或按 Esc 取消：清掉拖拽态，插入线不能留在那 */
function onFavoriteDragEnd() {
  dragFavoriteIndex.value = null
  dropFavoriteIndex.value = null
}

/** 页面级高亮：`/schedule` 命中 `/schedule` 与 `/schedule/xxx`，但不会串到 `/schedule-xxx` */
function isPagePathActive(path: string) {
  return pathMatchesPrefix(route.path, path)
}

/**
 * 窄栏图标的右键菜单：在「常用」里右键收藏、在「收藏」里右键取消收藏。
 *
 * 为什么用右键而不是"拖到收藏区"：68px 宽的列里拖拽既难瞄准又和点击打开抢手势，
 * 而且拖拽没有键盘路径；右键菜单是这个后台既有的一套交互（页签、最近查看都用它），
 * 客户不用重新学。发现成本靠「全部功能」面板顶部那句提示补上。
 */
/** 与 `.rail-context-menu` 的 width 保持一致，钳制右边界时按它算 */
const RAIL_MENU_WIDTH = 168

const railMenu = ref<{
  x: number
  y: number
  page: SearchablePage
  kind: 'recent' | 'favorite'
} | null>(null)

function openRailMenu(event: MouseEvent, page: SearchablePage, kind: 'recent' | 'favorite') {
  railMenu.value = {
    x: Math.max(8, Math.min(event.clientX, window.innerWidth - RAIL_MENU_WIDTH - 8)),
    y: Math.max(8, Math.min(event.clientY, window.innerHeight - 96)),
    page,
    kind,
  }
}

/** 菜单里那一条动作的文案：常用里是收藏，收藏里是取消 */
const railMenuActionLabel = computed(() =>
  railMenu.value?.kind === 'favorite' ? '取消收藏' : '收进收藏'
)

/** 右键的收藏项当前排在第几位：按路径实时算，拖动过、或别处删过收藏也能跟上 */
const railFavoriteIndex = computed(() =>
  railMenu.value?.kind === 'favorite'
    ? favoriteRailPages.value.findIndex((page) => page.to === railMenu.value?.page.to)
    : -1
)

/** 菜单里的上移/下移：`to` 是插入位，往下挪一档等于插到下一项的后面 */
function moveRailFavorite(offset: -1 | 1) {
  const index = railFavoriteIndex.value
  if (index < 0) {
    return
  }
  moveFavorite(index, offset < 0 ? index - 1 : index + 2)
}

function runRailMenuAction() {
  if (!railMenu.value) {
    return
  }
  toggleFavorite(railMenu.value.page.to)
  railMenu.value = null
}

/** 点击侧边栏之外的区域:收起 smart 模式下展开的组,以及页签右键菜单 */
function handleDocumentClick(event: MouseEvent) {
  const target = event.target as HTMLElement | null
  if (tabMenu.value && !target?.closest('.tab-context-menu')) {
    tabMenu.value = null
  }
  // 入口自身那一击交给 toggleHistoryMenu 处理,否则点了打不开
  if (historyMenu.value && !target?.closest('.app-history-menu, .app-tab-history')) {
    historyMenu.value = null
  }
  // 窄栏图标的右键菜单：点菜单本身要能执行动作，点别处才收起
  if (railMenu.value && !target?.closest('.rail-context-menu')) {
    railMenu.value = null
  }
  const insideNav = !!target?.closest('.app-nav')
  if (menuPreferences.value.groupExpand === 'smart' && !insideNav && openGroups.value.size) {
    openGroups.value = new Set()
  }
}

function handleDocumentKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') {
    tabMenu.value = null
    historyMenu.value = null
    railMenu.value = null
    searchOpen.value = false
    return
  }
  // Ctrl/⌘+K：不打开「全部功能」面板也能直接跳页，习惯键盘的人不必点两次
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    tabMenu.value = null
    historyMenu.value = null
    searchOpen.value = !searchOpen.value
  }
}

onMounted(() => {
  document.addEventListener('click', handleDocumentClick)
  document.addEventListener('keydown', handleDocumentKeydown)
})

onUnmounted(() => {
  document.removeEventListener('click', handleDocumentClick)
  document.removeEventListener('keydown', handleDocumentKeydown)
  // 拖动中切走页面时 window 上的监听要一并摘掉，否则会一直跟着指针改列宽/常用高度
  onRailResizeEnd()
  onRecentResizeEnd()
  recentGroupObserver?.disconnect()
  recentGroupObserver = null
})

/** ================= 顶栏用户操作 ================= */

function handleUserCommand(command: string | number | object) {
  if (command === 'preferences') {
    preferencesVisible.value = true
  } else if (command === 'profile') {
    profileDialogVisible.value = true
  } else if (command === 'logout') {
    handleLogout()
  }
}

async function handleLogout() {
  await auth.logout()
  institutionStore.reset()
  // 页签属于上一个账号的浏览现场,连同缓存一起清掉
  tabs.clear()
  router.push('/login')
}
</script>

<style scoped>
.menu-pref-tip {
  margin: 0 0 12px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.menu-pref-group {
  margin-bottom: 16px;
}

.menu-pref-label {
  margin-bottom: 6px;
  font-weight: 600;
}

.menu-pref-options {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
}
</style>
