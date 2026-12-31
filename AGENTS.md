# 项目开发约定（唯一事实源）

本文件是仓库开发约定的**唯一事实源**。`CLAUDE.md` 只做指引，不再单独维护内容；新增约定一律写在本文件，改完不需要两边同步。

## 项目概述

JiaoPei 是线下班课为主的教培管理平台，多模块单体仓库：

- `backend/` — Spring Boot 3.5 / Java 21 / MyBatis-Plus / Flyway / MySQL 8 / Redis，Maven 聚合工程（见「后端模块划分」）
- `frontend/` — Vue 3 + Vite + TypeScript + Element Plus 管理端
- `miniapp/` — uni-app（Vue 3）微信小程序 + H5
- `docker/`、`docs/` — 容器编排、交付/架构文档（原顶层 `db/` 只放过一个占位迁移，已随阶段二B 删除，迁移统一在 `backend/app/src/main/resources/db/migration`）

UI 文案、接口文档、数据库注释、代码注释**统一使用中文**（见「注释与文案语言规范」）。

## 注释与文案语言规范

1. 新增的**代码注释、日志文案、异常消息、`@Operation`/`@Schema` 说明、SQL COMMENT** 一律使用中文。
2. 存量英文注释/异常消息不强制回改，改到该文件时顺手转中文。
3. 变量/类/方法名仍用英文，不要中英混合命名。
4. **异常消息面向操作员，不许拼雪花主键**：指认实体一律用业务编号（班级编码/学号/教师编码/校区编码…）或名称，操作员在列表里看得到编号、看不懂 19 位主键；实体拿不到时（「X 不存在」类，手里只有入参 ID）才允许留主键。「X 已存在」类冲突提示拼的是**冲突的那个值**（编码/名称/手机号/单号，取请求或已查出的 existing 实体），不是机构、校区这类范围 ID——范围 ID 对操作员没有信息量。实体没有编号字段的（如排课计划）用它挂的班级编码等业务标识指认。

## 本地环境与常用命令

### 编译环境：必须 JDK 21

本机系统默认 `java`/`mvn` 很可能是 JDK 1.8（`mvn -v` 可见），编译前先导出环境：

```bash
java -version                     # 不是 21 就导出环境变量
export JAVA_HOME="C:/Users/57299/.posh_sdk/java/21.0.9-oracle"
export PATH="$JAVA_HOME/bin:$PATH"
```

> 走 `scripts/ci-check.sh` 或 `scripts/restart-backend.sh` 时**不需要**手动导出：两个脚本共用 `scripts/lib/jdk21.sh` 自动定位 JDK 21。上面这组命令只在直接敲 `mvn` 时需要。

### 后端模块划分（阶段二B 起为 Maven 多模块）

`backend/` 是聚合工程（`jiaopei-platform-backend-parent`，`packaging=pom`，groupId `com.cornerstone`），四个子模块：

| 模块 | artifactId | Java 包根（阶段四起） | 内容 | 依赖方向 |
| --- | --- | --- | --- | --- |
| `cornerstone-core/` | `cornerstone-core` | `com.cornerstone.core.*` | 底座：`auth` / `system` / `common` / `config` / `tenant` / `audit` / `file`（通用文件上传/元数据/下载/孤儿清理）+ 全部第三方 starter | 不依赖任何业务模块 |
| `module-organization/` | `module-organization` | `com.cornerstone.module.organization.*` | 业务：校区/教室/学期/时间段 | → core |
| `module-education/` | `module-education` | `com.cornerstone.module.education.*` | 业务：教师/学员/班级/课程/排课/考勤/公告/收费/消息/小程序，**包按功能域分**（见「模块划分与持久化」） | → core、→ organization |
| `app/` | `jiaopei-platform-backend` | `com.cornerstone`（仅主类 `CornerstoneApplication`） | 组装启动：主类、`application.yml`、Flyway 迁移、全量测试、`spring-boot-maven-plugin` | → 上面三块 |

- **包根即模块身份**：底座类只能在 `com.cornerstone.core.*`，业务模块在 `com.cornerstone.module.<name>.*`；`ArchitectureRulesTest` 的包白名单按此约束，新增顶层包要同步。artifactId、jar 名、数据库库名、容器与镜像名**保持 jiaopei 不变**（那是本项目的部署标识，不属于底座身份）。表前缀属另一码事：底座表 `sys_`、业务表 `jp_`，阶段五-0b 已把底座四张表从 `jp_` 改到 `sys_`。
- **只有 `app/` 产出可执行 jar**，artifactId 保持 `jiaopei-platform-backend`，故 jar 文件名不变，落在 `backend/app/target/`。
- `spring-boot:run` 不能带 `-am`，也不能在根目录直接跑：会对外壳模块执行同一 goal，core 无主类直接 `Unable to find a suitable main class` 失败。改代码后先 `mvn -q -DskipTests install` 再 `-pl app spring-boot:run`，或直接用 `scripts/restart-backend.sh`。两个脚本共用 `scripts/lib/jdk21.sh` 自动定位 JDK 21（依次尝试 `JAVA_HOME`、`JDK21_HOME`、常见安装路径），找不到直接报错退出；直接敲 `mvn` 时才需要手动 `export JAVA_HOME=` 指向 JDK 21。
- 业务专属的第三方依赖放各自模块的 pom：`wx-java-miniapp-spring-boot-starter` 已随微信登录下沉到 `module-education`（版本仍由 parent 的 `dependencyManagement` 管），core 不再声明。core 的 pom 里**不允许**出现 `module-*` 依赖，也不允许出现只有业务模块用得上的第三方 SDK。判据是"这段依赖服务的是谁的功能"，不是"有没有业务模块用得上"：`easyexcel`（连带它传递进来的 POI）自「用户账号批量导入」起服务的是底座自己的功能（模板生成与 xlsx 解析全在 `core/auth` 下，消费方装了底座就带这套），因此进 core 合规；只服务某个行业表意的 SDK（微信、支付、地图一类）仍留在业务模块。
- 新增类放在自己所属模块，不要在 `app/src/main/java` 下写业务代码（该模块只放主类与资源）。

### 模块装配与开关（阶段二C 起为真开关）

装配分两条路，**这是有意为之，别改成一致**：

- **底座**：`app` 启动类 `@SpringBootApplication(scanBasePackages = {auth, system, tenant, audit, common, config, file})` 显式扫底座七个顶层包。底座是必选项、且它提供的 `DataSource`/`SqlSessionFactory` 必须早于 Spring Boot 与 MyBatis-Plus 的自动配置出现（否则后者的 `@ConditionalOnMissingBean` 判定失效，多出重复数据源），所以走"用户配置"阶段而不是自动配置。
- **业务模块**：各模块 jar 自带 `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`，指向自己的 `XxxModuleAutoConfiguration`（`@AutoConfiguration` + `@ConditionalOnProperty` + `@ComponentScan` + `@MapperScan`）。**加/减模块只改 `app/pom.xml` 依赖**，不用动启动类。

开关（`application.yml`，可用同名环境变量覆盖；`cornerstone.modules.enabled` 是「模块码 → 开关」的映射，底座不写死任何模块名，新项目加自己那一条即可）：

```yaml
cornerstone:
  modules:
    enabled:
      organization: ${MODULE_ORGANIZATION_ENABLED:true}
      education: ${MODULE_EDUCATION_ENABLED:true}
```

- `false` 时该模块整包不注册：接口 404、`/v3/api-docs` 与「权限码总览」都不再列出，`/api/system/bootstrap` 的模块清单里也没有它。
- 依赖方向 `education → organization`，**关 organization 必须同时关 education**（只关前者会让后端的模块清单出现"装了但接口没挂上"的半残状态）。
- 迁移目录是可配的两组列表：业务库 `cornerstone.flyway.locations`（教培只配 `classpath:db/migration`）、日志库 `cornerstone.flyway.audit-locations`（教培只配 `classpath:db/audit-migration`）。模块要自带脚本时在此追加该 jar 内目录，不改代码。**这两项必须经 `CornerstoneProperties` 绑定，不能用 `@Value`**：YAML 列表在 Environment 里是 `locations[0]`/`[1]`，`@Value` 取不到列表只会静默回落到默认值，症状是"配了没生效、Flyway 报 `No migrations found`、启动不报错"。教培自己的配置值恰好等于默认值，所以这个坑只有下游配第二条目录时才暴露（守护：`CornerstoneBaselineGuardTest#flywayLocationsMustBindTheYamlListForm`）。`CornerstoneProperties` 由底座自己的 `CornerstonePropertiesConfiguration`（`@EnableConfigurationProperties`）登记，**下游不需要、也不应该**把 `com.cornerstone.core.config.properties` 列进它的 `@ConfigurationPropertiesScan`——那条要求漏写的症状同样是"配置全取默认值且不报错"（守护：`ModuleSwitchGuardTest#coreMustSelfRegisterItsConfigurationProperties`）。
- **改底座种下的那几行数据要两边各写一份迁移**。core jar 自带的 `cornerstone/migration/V100~V199` 是"下游从零建库"才走的路径，**教培自己的 `locations` 里没有这条目录**，本项目的库是从 `app/` 的 V1..V55 长起来的，所以 V1xx 在教培一条都不执行（反过来，新下游只跑 V1xx，拿不到 `app/` 的脚本）。落到实操：给 `sys_list_config`/`sys_menu`/`sys_system_config` 这类**底座持有的行**加字段或改值时，core 侧新增一个 `V10<n>`、`app/` 侧同时新增一个 `V5<n>`，两份 UPDATE 内容一字不差，并在各自头部注释写明另一个文件（参照 `V104__add_user_import_toolbar_action.sql` 与 `V55__add_user_import_toolbar_action.sql`）。只写 core 那份的症状是"教培页面上按钮没出现、也不报错"；只写 `app/` 那份则新项目永远缺这个按钮。V1xx 基线脚本（`V100`/`V101`）已发过下游，**同样不许原地改**，checksum 一变下游直接拒绝启动。

必须知道的三个连带约束：

1. **不要把 `scanBasePackages` 放宽回 `com.cornerstone`** 或加进业务包——那等于无条件扫进所有业务 `@Component`，开关形同虚设。`ModuleSwitchGuardTest` 会拦住这类改动。
2. **`@WebMvcTest` 切片会关闭自动配置**，业务模块的控制器在切片里不会被扫描到。写业务控制器的切片测试时，要把控制器同时列进 `@Import({...})`（现有三处参照：`SecondThirdMainlineApiCompatibilityWebTest`、`EducationFourthMainlineApiCompatibilityWebTest`、`TimeSlotTemplateControllerWebTest`）；否则症状就是断言 `200` 实际 `404`。
3. **底座新增顶层包**时要同步三处：启动类 `scanBasePackages`、core `@MapperScan`（若带 mapper）、`ArchitectureRulesTest` 的包白名单。漏扫描的类不会报错，只是静默不进容器。
4. **跨模块同名组件必须显式命名 bean**：`module-education` 与 `module-organization` 各有一份 `DictValueValidator`（通用字典校验器，不下沉进底座），默认 bean 名同为 `dictValueValidator`，两模块一起装配时容器直接 `ConflictingBeanDefinitionException` 起不来。这类冲突**单测发现不了**（全仓库无 `@SpringBootTest`，Service 测试是 Mockito 手工构造），只有真启动才炸，故由 `ArchitectureRulesTest#springComponentBeanNamesMustBeUnique` 静态拦：同名就写 `@Component("educationXxx")`，或干脆换类名。

模块自述：底座定义 `ModuleDescriptor`（`system.module` 包），各模块注册自己的实现，`PlatformBootstrapController` 与 `OpenApiConfig` 只消费注册表，新增模块不用再改这两处。

### 后端常用命令（工作目录 `backend/`）

```bash
mvn -q test                                                # 全量测试（改动必跑，不只是 mvn compile）
mvn -q -Dtest=AuthControllerWebTest test                   # 单个测试类
mvn -q -Dtest=AuthControllerWebTest#方法名 test             # 单个测试方法
mvn -q -DskipTests clean package                           # 打包全部模块，产物 app/target/jiaopei-platform-backend-<版本>.jar（必须带 clean，见「改代码后必须重启后端」）
mvn -q -pl module-education -am -DskipTests package         # 只构建某业务模块及其依赖（-am 自动带上 core）
mvn -q -pl app spring-boot:run                             # 本地运行（需先起 MySQL/Redis，且 core/业务模块已 install 到本地仓库）
mvn -q dependency:go-offline                               # 预拉依赖（Dockerfile 构建也走这一步）
```

本地依赖：`docker compose -f docker/docker-compose.yml up -d`（compose 声明 MySQL 8.4 + Redis 7.4，库 `jiaopei_platform`）。后端默认连 `127.0.0.1:3306` 与 `127.0.0.1:6379`。Flyway 已启用，迁移位于 `classpath:db/migration`，`baseline-on-migrate=true`。

> **本机实况与 compose 声明不一致**：这台机器没走 Docker，MySQL/Redis 是原生服务，`SELECT VERSION()` 是 **8.0.46**（客户端 8.4.9）。上面那行描述的是 compose 文件，不是本机在跑的东西；判断版本一律以 `SELECT VERSION()` 为准（生产则是 8.4，见「迁移脚本生产兼容检查」）。

> 已知不一致：`application.yml` 默认连 `root/1234`，而 `docker/docker-compose.yml` 初始化为 `root/root`。以实际能连上的为准，可用 `DB_*` / `REDIS_*` 环境变量覆盖，不要为迁就文档去改本机密码。

### 端口口径：本地 9080 / 容器 8080

两套端口是**有意为之**，不要试图统一：

- **本地开发**：`application.yml` 的 `server.port: 9080`，`frontend/vite.config.ts` 代理与 `miniapp/src/config.ts` 默认地址都指向 9080。
- **生产容器**：`backend/Dockerfile` 的 `ENV SERVER_PORT=8080` 覆盖 yml（Spring Boot 环境变量优先级高于配置文件）。容器内固定 8080，nginx 反代 `backend:8080`、健康检查、compose 端口映射（`18090:8080`）全部以此为准。
- 改端口只改 `application.yml` 一处；`restart-backend.sh` 自动读取。**不要删 Dockerfile 的 `SERVER_PORT`**——它是容器内端口的唯一权威。

### 改代码后必须重启后端

旧进程不会加载新代码，不重启就是“改了没效果”的假象。**直接用仓库脚本**（Git Bash）：

> 打包必须带 `clean`（脚本已改成 `mvn -DskipTests clean package`）。`maven-jar-plugin` 默认 `forceCreation=false`：`app` 模块自身没有源码改动时**跳过重打 fat jar**，`app/target` 里的 jar 仍是旧内容，`BOOT-INF/lib/module-education-*.jar` 也还是上一次的——症状同样是"改了代码、重启也做了、行为却没变，而且一句错都不报"。多模块改完业务代码手工打包时同理。

```bash
scripts/restart-backend.sh              # 停旧进程 -> mvn clean package -> 后台启动 -> 健康检查轮询
scripts/restart-backend.sh --skip-build # 已有 jar 时只重启
```

端口默认读 `backend/app/src/main/resources/application.yml` 的 `server.port`（本机改成 9080 也无需改脚本），可用 `PORT=xxxx` 覆盖。脚本会自动定位 JDK 21，不需要先手动 export。

手工流程（脚本不可用时）：

```bash
netstat -ano | grep ":9080" | grep LISTENING                                   # 记下监听端口的旧 PID（端口见 application.yml 的 server.port）
powershell -NoProfile -Command "Stop-Process -Id <PID> -Force"                 # 停旧进程（可先用 Get-CimInstance 查 CommandLine 确认是自己的 java 进程再杀）
cd backend && "C:/Program Files/Java/jdk-21.0.12/bin/java" -jar app/target/jiaopei-platform-backend-*.jar &   # jar 名带版本，用通配或先 ls 确认
curl -s -o /dev/null -w "%{http_code}" http://localhost:9080/api/health        # 200 才算起来，别猜日志
```

### 底座发版（上传私服）

- **版本策略**：开发期用「下一版 + `-SNAPSHOT`」（当前 `0.1.1-SNAPSHOT`），阶段五验收通过才切正式号并打 tag。五个 pom 的 `<version>` 一起改；SNAPSHOT 可反复发同一号，Maven 按时间戳取最新。
- **发布范围**：只有 **parent pom 与 `cornerstone-core`** 上私服。下游靠 parent 的 `dependencyManagement` 解析传递依赖版本，parent 不发下游就构建不过。`module-organization`/`module-education`/`app` 各自 pom 里 `maven.deploy.skip=true` —— 教培业务模块和可执行 jar 不属底座身份。
- **目标库与凭据**：上传地址在 `backend/pom.xml` 的 `<distributionManagement>`（server id `cornerstone-releases`/`cornerstone-snapshots`），账号密码在 Maven 安装级 `conf/settings.xml` 的 `<servers>`，**不要写进 pom、也不要提交进仓库**。下载侧匿名只读，不需要凭据。
- **命令**：`mvn deploy`（**别加 `-DskipTests`**，私服上的底座产物必须过全量测试）。
- **前端包**：先改 `packages/core/package.json` 的 `version` 再 `cd frontend/packages/core && npm publish --tag snapshot`。**npm 没有 SNAPSHOT 语义**（同号不能覆盖），开发期按 `0.1.1-SNAPSHOT.<n>` 递增迭代号（当前 `.2`），消费方装到的必须写死精确版本。`publishConfig.registry` 已钉死私服地址，防止手滑发到公网 npm；npm 对预发布版本强制要求 `--tag`。core 的运行时依赖一律写 **`peerDependencies`、不写 `dependencies`**：写成 dependencies 时下游 pnpm 会在 `node_modules/.pnpm` 长出第二份 vue/element-plus，两个 vue 实例直接打散 pinia 与依赖注入（宿主自己声明这些包，见 achievement 前端）。当前仍是**源码形态**（包里只含 `src`，`exports` 把 `@cornerstone/core/*` 映射到 `./src/*`，无 `dist`/`.d.ts`）——阶段五-3 已按这个形态被下游接通，真实构建产物属优化项、不是接入前置条件。

### CI 与本地门禁

- `.github/workflows/ci.yml`：**只在 PR 触发**，跑后端 `mvn test` + 前端 `pnpm lint`/`pnpm build` + 小程序 `pnpm type-check`。仓库已迁到 GitHub，Actions 会真正执行（Gitee 上的旧仓不跑）。
- `.github/workflows/build-release.yml`：**只在 master 推送触发**，先跑后端测试与前端 lint，再构建 `app.jar` + `dist` 并投递到服务器 `releases/`。与 ci.yml 分开触发是为了同一提交不跑两遍完整构建；因为习惯直接 push master，测试内建在这里而不是只靠 PR。
- **生产构建不在服务器上做**：服务器是突发性能型（CPU 积分制），部署时 `mvn`/`pnpm`/`docker build` 会耗尽积分并触发限速/关机。服务器只用 `./docker/deploy.sh --from-ci <版本>` 挂载预构建产物重建容器；详见 `docs/生产部署说明.md`「构建与启动」。
- Gitee 环境下用等价本地脚本：`bash scripts/ci-check.sh`（后端测试 -> eslint -> 类型检查+构建 -> 小程序类型检查），提交前应跑通。只跑某一步可传参：`backend` / `frontend-lint` / `frontend-build` / `miniapp`。脚本会自动找 JDK 21（依次尝试 `JAVA_HOME`、`JDK21_HOME`、常见安装路径），找不到直接报错退出，不会拿 JDK 8 硬跑。
- 手工构建部署产物：`bash scripts/build-artifacts.sh`（生成 `docker/artifacts/{app.jar,dist}`，`--tar` 可打包），用于 GitHub Actions 之外的兜底；不要在突发性能型服务器上跑。
- 后端有 **ArchUnit 架构守护测试**（`backend/app/src/test/.../architecture/ArchitectureRulesTest.java`）：接口必须有 `@Operation`、写接口必须声明 `@FeatureApi` 功能键（方法或类级；**免检口径是"类级 `@RequestMapping` 以 `/api/auth` 开头"**，按路径而不是按包判定，所以业务模块挂 `/api/auth/**` 的公开登录接口同样豁免；改这个前缀要同步安全配置的 `public-paths`；`@FeatureManaged` 目录纳管的控制器豁免）、Service 不得依赖 Controller、`@TableName` 实体必须在 `..domain..` 包、底座包（auth/system/common/config/tenant/audit）不得依赖 organization/education 业务包、生产类必须落在已声明的顶层包（防"新增包忘了加进扫描清单"）。同目录的 `ModuleSwitchGuardTest` 守护模块开关与配置装配前提，`CornerstoneBaselineGuardTest` 守护 core 自带基线，`ExternalIdVocabularyGuardTest` 守护底座不带行业词汇。测试只在 `app/` 模块运行，能看到全部模块的类。违反即 `mvn test` 失败，取代人工 grep 自查。

### 前端（工作目录 `frontend/`）

```bash
pnpm install
pnpm dev          # vite dev server，127.0.0.1:5173，/api 代理到 127.0.0.1:9080
pnpm build        # vue-tsc 类型检查 + vite build
pnpm lint         # ESLint（flat config，eslint.config.js）
pnpm lint:fix     # ESLint 自动修复
pnpm format       # Prettier 格式化 src/ 与 packages/（.prettierrc.json：无分号/单引号/100 列）
pnpm preview
```

无单测脚本；`pnpm build`（类型）+ `pnpm lint`（规范）共同构成前端门禁。ESLint 存量宽松起步（`no-explicit-any` 关闭），清理完成后逐步收紧。`pnpm` 命令一律在 `frontend/` 根执行，workspace 会自动带到各包。

### 小程序（工作目录 `miniapp/`）

```bash
pnpm dev:mp-weixin     # 微信开发者工具导入 dist/dev/mp-weixin
pnpm build:mp-weixin
pnpm dev:h5            # H5 调试
```

后端地址配置在 `miniapp/src/config.ts`（默认 `http://127.0.0.1:9080/api`，可被环境变量覆盖）。

- **展示文案走系统参数，与 PC 同一份**：`src/composables/use-branding.ts` 拉免登录的 `GET /api/system/branding`（模块级单例、不落本机缓存，口径同 core 那份），登录页与首页问候语都读它。取不到就显示 `未配置(brand.name)`，**不许回落成构建期写死的名字**。改 PC 登录页视觉（`core/styles/index.css` 的 `.login-shell` 夜晚档）时，同步改 `miniapp/src/pages/login/index.vue` 里那组写死的同值色——小程序不支持 `backdrop-filter`，卡片通透感靠加深实底换可读性，其余配色一一对应。
- **`auth.login.page_tip` 不给小程序读**：那条参数写的是管理端账号密码登录的提示（默认账号/初始口令一类），家长端看到会误导；小程序登录页的说明是固定的「首次使用将自动注册」。**不要为了"两处一致"把它接过来。**
- `pages.json` 的 `navigationBarTitleText` 与 `manifest.json` 的 `name` 是构建期清单，运行期改不了（见「品牌文案」），要跟着变得另开注入通道。

## 鉴权：JWT + Redis 会话（最容易踩坑处）

- 登录 `POST /api/auth/login` 由 `JwtTokenService` 签发 HS256 JWT（自包含 userId/角色/权限声明，`exp` 与系统配置 `auth.token.expire_hours` 一致，默认 12 小时），同时写 Redis 会话；登出/踢人靠删会话实现。
- **Redis key 布局**（`TokenCacheService`，非数据库表）：`cornerstone:token:{token}` → 序列化的 `AuthenticatedUser`（TTL 由 `auth.token.expire_hours` 决定）；`cornerstone:user:tokens:{userId}` → 该用户 token 集合，供强制下线。业务侧统一调 `AuthApplicationService.invalidateUserSessions(userId)`（内部委托 `TokenCacheService.invalidateUserTokens`），改密/禁用账号/微信解绑时触发。
- **第三方登录走配置表，不写死在代码里**：渠道在 `sys_auth_provider`（一行一个渠道），身份绑定在 `sys_user_identity`（同一外部身份可绑多个账号，登录时选账号）。标准 OAuth2 渠道加一行即可接入（页面「系统管理 → 第三方登录」`/system/auth-providers`，权限码 `system:auth-provider:manage`，读写同码、菜单节点 124 / V123），协议不同的渠道由业务模块实现 `ThirdPartyAuthProvider` SPI、SDK 留在业务模块。网页端只放行 `portal=admin`；家长/学生仅在小程序登录。浏览器 URL 只出现一次性票据（fragment），令牌由前端 POST 换取；state/票据一律 Redis 存储 + 一次性消费。**渠道密钥写入即经 `SensitiveCipher` 加密，管理接口只回传"是否已配置"、绝不回传密文或明文；编辑时留空表示保持原值**（不能把空串当清空）。**`status` 只控 PC 网页端入口**：`GET /api/auth/oauth2/providers` 只列 `active` 且类型有 SPI 实现的渠道，`requireEnabled` 拦授权/绑定/回调；小程序微信登录不读这一列（走 `wx.miniapp.appid/secret`），所以 `WECHAT_MINIAPP` 行的状态只是台账，页面标「仅记录」。完整流程、LinuxDo 配置与排障见 `docs/第三方登录接入方案.md`。
- `StubAuthenticationFilter` 读 `Authorization: Bearer <token>`，先验签名与过期，再查 Redis 会话。
- **强制改密以库为准，不能只看 Redis 快照**：`authenticateToken` 本来就每次查 `sys_user_account`，返回时用库里的 `force_change_password` 覆盖会话快照里的值。自助改密只清库不清会话，若沿用登录时的快照，同一个 token 改完密后仍会被当成"待改密"拦成 403，表现就是"必须退出重登才能进系统"。过滤器拦下时**直接写 403 JSON**（`ApiResponse.failure(FORBIDDEN, "需要先修改密码")`），不要改回 `sendError`：`sendError` 会触发 `/error` 的 ERROR 派发，那次派发不走本过滤器且 `/error` 不在免登录清单里，最终会被 `SecurityConfig` 再拦成 401，把"需要改密"伪装成"未登录或登录已失效"。
- **业务模块改账号显示名只能走 `AuthApplicationService.updateDisplayName(userId, displayName)`**：小程序绑定档案后要回写 `sys_user_account.display_name`（学生取自己档案姓名，家长是「孩子A、孩子B家长」），不要直连 `UserAccountMapper` 写底座表的列。列宽上限是该接口上的常量 `MAX_DISPLAY_NAME_LENGTH`（128），拼接方在业务侧按它截断（放不下就补「等」、单孩姓名超长就截名字保住后缀），接口只拒绝不静默裁。显示名不在 JWT 也不在 Redis 会话里，`/api/auth/me` 每次现读库，所以改名**不需要**失效会话——但已打开的页面拿的是本机缓存，小程序「我的」页靠 `onShow` 重拉。
- **过滤器认证失败时“吞异常继续放行”是有意设计**：该过滤器对所有请求生效（含公开路径），直接 `sendError` 会误拦“带过期 token 访问公开接口”。真正鉴权交给下游 `SecurityConfig.authorizeHttpRequests` + `cornerstone.security.public-paths`，不要在 catch 里加 `sendError`/`return`。
- JWT 密钥 `cornerstone.auth.jwt.secret`，生产必须用 `AUTH_JWT_SECRET` 环境变量覆盖（≥32 字节）。
- 权限判定：写接口声明 `@FeatureApi("feature-key")`（方法或类级，可多键、任一命中放行），由 `FeaturePermissionInterceptor` 按功能绑定判定（模型与口径见「页面功能 → 接口授权」）；取当前用户用 `AuthContext.requireUser()`。新增受保护接口必须声明 `@FeatureApi`，键与 `sys_feature.feature_key` 一致（启动绑定任务按声明幂等补绑，解析不到键会告警）。**业务模块的读取接口不再挂码（V113 起）**：`education:*`/`organization:*`/`announcement:*` 的 GET 登录即可，机构/校区范围由服务层 `OrgScopeGuard`/`DepartmentScopeGuard`/`InstitutionScopeGuard`/`CampusScopeGuard` 兜住；页面可见性只由 `sys_role_menu` 决定，页面节点不挂读取码。**权限码前缀按归属分**：底座机构（=租户）接口用 `tenant:*`，业务模块用自己域名的写码；底座接口挂业务前缀的码等于逼第二个项目授予一个它没有的模块（阶段五-0c 已把机构接口从 `organization:*` 改到 `tenant:*`，角色种子随之裁成底座码 + 业务码各自一段，见 V41/V42）。`tenant:*`、`system:*` 仍按码硬拦，见「权限码与菜单节点的分配规则」。
- **登录失败排障**：`GlobalExceptionHandler` 把所有 `AuthenticationException` 统一渲染成同一句 `UNAUTHORIZED "Authentication is required"`，密码错和 token 失效响应体相同。排查 401 先用已知正确密码单独打 `/api/auth/login` 排除密码问题，再看过滤器/Redis。本地 admin 口令见 `V7__create_auth_user_role_tables.sql`（`{noop}` 前缀 = 明文比对）。
- **Redis 序列化**：`RedisConfig` 的 ObjectMapper **必须** `activateDefaultTyping(..., EVERYTHING)`（`NON_FINAL` 不给 record 里的 `Set<String>` 写 `@class`，反序列化会报 missing type id）；该 mapper 必须在方法内 new，**不要**做成全局 `@Bean ObjectMapper`，否则顶掉 Spring MVC 默认 mapper 导致 `OffsetDateTime` 序列化报错。序列化格式变更后旧数据无法反序列化，需 `redis-cli FLUSHDB`（所有人重新登录）。
- **Redis 命令只用老版本也有的**：本地跑的是 Redis 3.2（Windows 版），现场也可能低于 6.2。一次性消费（state/票据）用 Lua `EVAL` 里的 `GET`+`DEL`（`ThirdPartyLoginService#take`），**不要**用 `opsForValue().getAndDelete()`——它发的是 `GETDEL`，6.2 才支持，老服直接 `ERR unknown command 'GETDEL'` 报 500。同理别引入 `SINTERCARD`/`GETEX`/`COPY` 等 6.x 新命令。
- **系统参数优先入库**：可运行时调整的配置加到 `sys_system_config`（V14 引入），通过 `SystemConfigService.getConfigValue/getBooleanConfig/getIntConfig` 读取，别再写死进 `application.yml`；`is_system=1` 的配置禁止删除只能改值。当前在用的 key：
  - `auth.password.force_change_enabled` — 强制改密总开关（`StubAuthenticationFilter` 读取，关闭后忽略用户级 `forceChangePassword`）。前端判断是否提示改密只能看 `/auth/me` 的 `forceChangePassword`（生效值），不要用 `passwordResetRequired`（库里"初始密码未轮换"的原始事实，不受总开关控制）——否则关掉总开关后横幅/登录提示仍会挂着。
  - 已删除（勿加回）：`auth.password.force_change_on_first_login`（“首次登录强制改密”）。该键从 V14/V101 种下后 Java 侧零引用，系统参数页却能看见能改、改完毫无效果，属误导性开关；教培 `V115` / 底座 `V118` 已删除。是否强制改密只由上面的 `force_change_enabled` 决定，想支持“首次登录不强制改密”必须改 `SystemUserServiceImpl#createUser/resetPassword`，不能再种一条没人读的配置。
  - `auth.password.strength_level` / `min_length` / `max_length` — 密码强度策略（`PasswordValidator` 读取）
  - `auth.token.expire_hours` — JWT/Redis 会话 TTL
  - `auth.login.page_tip` — 登录页表单下方提示语（`AuthController` 的 `GET /api/auth/login-page` 读取，core 无值即空串、前端不渲染；**种子放各项目的 `app/` 迁移**，教培侧见 V43，别再写死进 `LoginView`）
  - `brand.name` / `brand.tagline` / `brand.login_copy` / `brand.login_form_title` — 系统名称与登录页文案（`BrandingController` 的 `GET /api/system/branding` 一次性下发，**免登录可读**，登录页要用；`mark` 角标不是参数，后端按 `brand.name` 首字推导。种子见 V68，底座不写任何项目名词、`CornerstoneBaselineGuardTest` 拦着）。**与 `page_tip` 口径不同：读不到即空串、前端显示 `未配置(参数键名)` 的维护提示，不回落任何构建期默认名**——回落等于"改了名字线上还挂着旧名"，比留提示更糟。
  - `auth.register.default_institution_id` — 小程序自助注册账号的默认归属机构（`MiniappServiceImpl`/`WechatAuthServiceImpl` 读取；种子见 V47）
  - `miniapp.register.page` — 邀请码小程序码扫码直达的页面路径（`MiniappQrcodeServiceImpl` 生成 wxacode 时读取，默认 `pages/register/index`；种子见 V47）
  - `file.upload.max_size_mb` — 单文件上限（MB，`FileValidator` 读取；`spring.servlet.multipart` 的 50MB 是硬顶，这里再收窄）
  - `file.upload.allowed_extensions` — 允许的扩展名，逗号分隔，空串表示不限制（`FileValidator` 读取）
  - `file.orphan.retention_hours` — 未绑定业务文件（`biz_id IS NULL`）的保留时长（小时，`FileServiceImpl` 读取；`<=0` 停止自动清理）
  - `user.avatar.max_size_mb` — 个人头像单文件上限（MB，`UserAvatarServiceImpl` 读取；头像只接受 JPG/PNG，且服务端会真解码校验）
  - `audit.partition.maintenance_enabled` / `retention_months` / `query_window_months` — oper_log 分区维护（补分区开关，false 停止后新数据落 pmax、重开会归位）、保留月数（0=永久保留，>0 时过期月分区整体 DROP，默认永久=长期审计留档口径）、默认查询窗口（无时间条件时只查最近 N 月做分区裁剪，0=查全史，默认 6）。`OperLogPartitionMaintenanceJob` / `OperLogQueryService` 读取，种子见教培 `V236` / 底座 `V203`

  **新增 `SystemConfigService.getConfigValue/getIntConfig/getBooleanConfig` 读取的 key 时，必须同步在 `app/` 迁移里种入 `sys_system_config` 并登记进上面的清单**——只写代码默认值回落等于隐藏配置：系统参数页看不见也改不了（V47 就是补的这两条历史欠账）。

## 页面功能 → 接口授权（必填，2026-12 落地；权限码进入过渡期）

一句话判据：**业务说“这个页面要有新增/编辑”，就建一条页面功能；功能勾给角色，接口按功能放行。** 角色授权不再让业务理解权限码、同码联动。

### 模型

1. `sys_feature`（页面功能）：`page_menu_id` 挂页面菜单，`feature_key` 全局唯一业务键，`feature_name` 业务看得懂的名字。过渡列 `legacy_permission_code` 已随权限码退役删除（V218/V188），功能只认键。
   **菜单只保留目录（catalog）与页面（menu）两级**：`button` 类型已于 2026-12-25 下线（`SystemMenuServiceImpl` 拒绝新建/改出按钮；存量由启动任务 `LegacyMenuButtonCleanup`（`@Order(300)`）在功能播种后删除）。按钮只在列表配置里定义，授权粒度归页面功能。
2. `sys_feature_api`（功能→接口）：`handler_key = 控制器全限定类名#方法名(参数类型全名,...)`，精确到方法；一个功能可绑多个接口，一个接口也可被多个功能绑定。`resource_code` 区分普通接口（空串）与通用列表资源绑定：绑定列表资源时同时写入 `/page` 与 `/list` 两个通用 handler 行并带同一 `resource_code`，不同资源互不放行。
3. `sys_role_feature`（角色→功能）：角色授权的唯一事实源。页面入口仍由 `sys_role_menu` 的页面节点决定。
4. 维护页 `/system/features`（菜单 `system_features`）：平台管理员维护，业务驱动；左侧页面、右侧功能，编辑功能时从接口目录勾选要放行的接口（支持按模块/控制器整组勾、搜索、方法过滤）。
5. **跨页面能力统一挂隐藏页「系统能力」**（`system_capabilities`，`visible=0`、不配 path/component，不进侧边栏与路由）：功能键 `miniapp-access`（小程序端访问）、`file-upload`（文件上传），不属于任何业务页面，别再塞回业务页。`FeatureBootstrap` 播种时按稳定键直接建档，`CapabilityFeatureBootstrap`（`@Order(110)`）只做缺行补种/换页兜底；全新库的角色默认授权在播种内完成（`file-upload` 授全部角色、`miniapp-access` 授持有非管理端菜单的角色），之后新建的角色在授权弹窗「系统能力」分组按需勾选。

### 授权与拦截口径

1. **页面 = 入口 + 默认全功能**：授权弹窗勾页面即授出该页全部启用功能；取消勾选页面会同时撤掉该页全部功能。单项功能可单独取消，得到“能进页面但只读/部分可用”的岗位。
2. **接口按功能判定**：`FeaturePermissionInterceptor` 拦截 `/api/**`（排除 `/api/auth/**`）。
   - 已绑定功能的接口：会话 `featureIds` 与绑定功能有交集才放行。
   - **通用列表接口按资源绑定判定，未绑定直接拒绝（含 GET）**：`@ListResourceEndpoint` 标记的 `/api/system/lists/{resourceCode}/page|/list` 必须命中 `(handlerKey, resourceCode)` 的功能绑定；不能落到「未绑定 GET 登录即可」。
   - **未绑定的写接口直接拒绝**（提示中文“接口未绑定页面功能”）。发布前维护页/接口目录的「未绑定写接口」计数必须为 0。
   - `PLATFORM_ADMIN` 角色跳过动态判定。
3. **前后端一致**：前端用 `v-feature="'feature-key'"` 或 `auth.hasFeature(key)` 控制按钮显隐（`v-permission` 指令已删除）；列表操作配置（`sys_list_config.actions_json`）**一律用 `featureKey`**，留空=公开按钮，后端保存时校验功能必须属于该页面且启用。表单提交按钮用 `sys_form_config.submit_feature_keys`（逗号分隔，**任一命中即可见**）。旧码兜底已随权限码退役删除：按钮没有 `permission` 分支、提交按钮没有 `submit_permission` 回退——没配功能键就是公开/全员可见，安全边界在后端拦截。
4. **功能停用/删除/改绑后必须刷新缓存并踢掉持有角色的会话**（`SystemFeatureServiceImpl` 已统一处理），否则旧令牌还能按旧快照访问。
5. 新增接口时：先确认所属页面已存在功能；若属于新业务能力，先在维护页建功能并绑定接口；不要为了省事把接口留空绑定——未绑定写接口会在运行期 403。

### 权限码退役收尾（2026-12-25 完成）

权限码体系已整体退役（第③④步落地，迁移 `V218` / 底座 `V188`）：

1. **已删除**：角色 `permission_codes` CSV 列、`sys_feature.legacy_permission_code` 列与索引、`AuthenticatedUser.permissions` 会话字段（登录/用户信息响应不再返回）、`PermissionService`/`AuthContext.hasPermission`、前端 `permissionLabels` 登记表与 `hasPermission`、`ConfigurableList`/`FormSurface` 的旧码兜底分支、列表按钮迁移/表单回填/按钮清理三个一次性启动任务中的前两个（迁移 `V218` 已固化其产出）。
2. **冻结保留**（列在、数据清空、编辑链只读）：`sys_menu.permission_code`、`sys_form_config.submit_permission` 及其前后端展示链——只为老库平滑升级，不再有任何判权读者，别在新代码里引用。
3. **全新库播种口径**（`FeatureBootstrap`，仅当 `sys_feature` 为空）：动作目录→功能；`@FeatureApi` 声明了但动作没覆盖的键按同名菜单节点补种（页面节点挂本页、按钮节点挂父页面）；跨页面能力按稳定键播种；角色授权按「勾页面授该页全部功能 + 能力默认授权 + 平台管理员全量」。`LegacyMenuButtonCleanup`（`@Order(300)`）在播种后删除按钮节点——顺序不能动，按钮节点的 `menu_code` 是兜底播种找页面的依据。
4. 迁移脚本双轨同体指 **DDL 一字不差**（底座 `V188` ↔ 教培 `V218`）；教培/组织模块的数据段只写教培轨——底座产物（随 jar 发布的 `cornerstone/**` 脚本）禁带教培名词，词表守护测试会拦。`sensitive` 是 MySQL 8 关键字，列名用 `sensitive_flag`，实体属性也不能叫 `sensitive`（MyBatis-Plus 会生成未转义别名 `AS sensitive`）。
5. **部署口径**：`AuthenticatedUser` 是 Redis 会话快照，本次删除了 `permissions` 字段——上线后旧会话反序列化失败，需 `FLUSHDB` 全员重新登录（令牌 TTL 12h，当天自然消化也可接受）。

### 自查

- 维护页「未绑定写接口」为 0；接口目录里每个写接口都能看到所属功能。
- 用非平台管理员账号验证：撤掉某功能后，该功能绑定的写接口返回 403，页面仍能进入（若页面仍授权）。
- 权限总览页（`/system/permission-overview`，`PermissionOverviewView.vue`）为**功能视角**：取 `GET /api/system/permission-overview/features`，按「页面 → 功能 → 绑定接口/持有角色」展示，并单列未绑定任何功能的写接口（应为 0）；旧的 `/permission-overview` 权限码聚合接口与 `/permission-options` 已随旧注解一并删除。
- 菜单管理界面已冻结权限码编辑：不再提供权限码输入框；`sys_menu.permission_code` 数据已随 V218 清空，该字段仅作历史展示，不再参与任何判权。

### 第二阶段（已完成）：移除权限码

目标是不再在代码里写权限码。四步全部完成：①所有前端按钮/列表操作从 `v-permission`/权限码切到 `featureKey`（✅ 2026-12-25，`v-permission` 指令与 `hasPermission` 前端开关已删除，小程序按钮显隐一并取消）；②删除 `@RequiresPermission` 与 `PermissionGuardAspect`，新注解 `@FeatureApi` 成为接口绑定的唯一声明源（✅ 2026-12-25，`FeatureEndpointCatalog`/`FeatureBootstrap` 按注解幂等补绑，旧会话收口为「读放行、写 403」）；③删除角色 `permission_codes` CSV 与菜单节点权限码编辑（✅ 2026-12-25，`V218`/`V188` 删列清数据，菜单编辑链冻结）；④清理 `legacy_permission_code`、`FeatureBootstrap` 兼容逻辑与前端旧码兜底分支（✅ 2026-12-25，`AuthSnapshot.permissions` 删除、`ConfigurableList`/`FormSurface` 回退分支删除、`permissionLabels` 登记表删除）。**此后任何新功能一律走功能键，不得再引入权限码。**

**进度（2026-12-25，全部完成）**：菜单按钮节点已下线、角色授权只剩「页面 + 功能」；列表配置 `actions_json` 只认 `featureKey`；跨页面能力挂隐藏的「系统能力」页；权限总览页为功能视角；表单提交按钮用 `submit_feature_keys`（任一命中）；前端（含小程序）显隐全部切 `hasFeature`/`v-feature`；后端约 259 处 `@RequiresPermission` 全部替换为 `@FeatureApi`；角色 CSV、`legacy_permission_code`、会话 `permissions`、前端旧码兜底与 `permissionLabels` 全部删除（`V218`/`V188` 收尾）。残留的 `sys_menu.permission_code`/`sys_form_config.submit_permission` 列已冻结（数据清空，见「权限码退役收尾」）。

### 通用单表列表查询（2026-12 落地，查询语义进列表配置）

- 适用范围：**简单单表列表**（无联表/复杂业务拼装）；实体与 Mapper 保留，不再为每个列表写 `QueryWrapper`、`OrganizationDataScopeResources.XXX` 常量或重复 Service 样板。
- 配置字段：`sys_list_config.query_table`（实体 `@TableName` 物理表名）/ `data_scope_resource_key`（数据范围资源键，可空）/ `query_meta_json`。`query_meta_json` 支持 `fixedFilters`（`ORG_SCOPE` 或 `PARAM_EQ`，参数限底座概念 `institutionId/status`；业务参数不走 `PARAM_EQ`）、`defaultSorts`（最多 5 列）、`preGuard`（额外前置校验 hook 的 key）。配置保存时校验，非法值直接中文 400。列表配置管理页（`ListConfigManagementView.vue`）的「通用查询」页签可维护这三项，列表「分页接口」列对已配查询表的配置打绿色「通用 · 表名」标签；页面保存时空值传空串（清空），直接调 `PUT /system/list-configs/{id}` 时缺省 `null` 表示保持原值。
- 端点与协议：`GET /api/system/lists/{resourceCode}/page`（`page_json.paged=true`）与 `/list`（`paged=false`），参数沿用 `PageQuery`/`ConditionQuery` 协议（`conditions`、`sortField/sortOrder`、`sorts`、`keyword`、`aggregates` 等）。客户端字段名只作实体 `QueryDefinition.open` 白名单键，列名永远来自实体元数据；固定过滤、前置 hook、数据范围先于 `conditions` 生效，`conditions` 只能收窄。
- 固定过滤与 hook：`ORG_SCOPE` 走 `OrgScopeSupport.resolveForQuery`（登录机构收窄、平台管理员可跨机构）；`PARAM_EQ` 按平铺请求参数等值收窄；控制器把全量查询参数原样透传进 `ListQueryContext`，底座 DTO 只声明 `institutionId/status` 等底座概念，业务参数（如 `campusId`）由业务模块 hook 自己 `context.param("...")` 读取——**底座不再认识校区等业务参数名**。`ClassroomListQueryGuard` 保留教室按机构/校区归属、跨机构 403、无校区返回空的语义。新增 hook 实现 `ListQueryGuard` 并登记唯一 `key`，先于 `conditions` 生效。整表开放模式只固定排除机构范围列，业务范围列（校区归属列）由业务实体标 `@QueryField(ignore=true)` 排除。
- 授权与迁移：通用列表接口在「页面功能」维护页按“可访问列表资源”勾选，存 `sys_feature_api.resource_code`；未绑定资源拒绝访问（含 GET）。`sys_feature_api.resource_code` 与列表配置新字段由 `V213` + 教培 `V184` 双轨加列；`V214` 先切 5 个试点列表（校区/教室/学期/班型/收费项目）。`GenericListBindingBootstrap` 启动仅在资源尚无任何绑定时，按 `menu_code` 对应页面下的全部功能初始化通用接口绑定（资源已有绑定后不再自动补绑，管理员在「页面功能」里的调整/解绑不会被重启复活，新增功能要访问列表资源须手工勾选）；`V221` 清理试点配置 `query_meta_json` 里已退役的 `legacyEndpoint` 键。旧接口暂不下线便于回滚。
- 实体注册：`ListQueryEntityRegistry` 扫描 Spring `BaseMapper` 与 `@TableName`，绝不按配置类名 `Class.forName`；表未注册实体/Mapper 时返回中文 400。配置了查询表的 `endpoint` 必须指向 `/system/lists/{resourceCode}/page` 或 `/list`。
- **树表也可走通用列表（2026-12-27，组织架构切换）**：树表页配 `query_table` + 全量端点时接口返回平铺行，前端 `ConfigurableList` 按 `id/parentId` 自动组树（见「树表模式」）；可见范围靠 `preGuard` 对齐原树接口语义——组织架构用 `InstitutionTreeScopeGuard`（key `INSTITUTION_TREE_GUARD`，core tenant 包）：非平台管理员按登录节点 `org_path` 前缀收窄到本节点及子树，无机构/机构行缺失返回空（失败方向收紧）。注意这与 `ORG_SCOPE` 固定过滤（登录机构单点等值）语义不同，组织子树页不要叠 `ORG_SCOPE`。`InstitutionEntity` 已标 `@QueryField`：`orgName`/`orgCode` 参与关键字（OR 匹配，宽于旧树接口只匹配名称），`parentId`/`orgPath` 显式排除不开放为查询列。权限洞察已登记 `system_organization` 页面（`SystemOrganizationGuardCatalogContributor`，ORG 维度）。
- **左树 + 配置化列表（2026-12-27，模板 `tree-list`，零宿主代码）**：`org-tree-list`（部门管理）的左树写死在宿主页——它有自定义字段控件（上级部门/负责人）与手写 CRUD，不要为了通用化硬改它。全新模板 `tree-list`（`core/views/TreeListPage.vue`）把左树也变成配置：`treeResourceCode` 指向**另一个全量列表配置**当树源（行带 `id/parentId`，嵌套 children 亦可；`page_json` 必须关分页，前端检测到分页配置直接给维护提示不取数），树节点显示字段取树资源 `page_json.displayField`、缺省退化到它 `columns_json` 第一列。选中节点经 `treeParamKey` 作为 `fixedParams` 下发给右侧列表。两条硬约束：① **右侧接口必须真正消费 `treeParamKey`**——`institutionId` 走 `PARAM_EQ` 固定过滤现成，业务参数按上条规则配 `ListQueryGuard` hook 读 `context.param()`；前端固定参数只是筛选，后端没接上的参数被静默忽略（等于没过滤），每个「左树+列表」组合上线前要确认右侧配置真的收窄。② 树的可见范围/授权由树资源自己的 `preGuard` 与资源绑定决定，左树配置不是任意 URL，配错最多空树不会越权。可选 prop `treeFollowInstitution=true` 跟随顶栏机构芯片切换选中节点（仅左树是组织树时有意义）。新增树类型零前端发版：照组织架构切换的套路给表注册通用查询即可。配套引擎改动：`CrudPageOptions.afterSubmit`（create/update 成功后回调，接口声明在动作级 `submit.api`/`crud_json`/宿主都触达）供宿主做「保存后按归属节点跳转选中」，组树/找节点逻辑抽到 `ConfigurableList/treeRows.ts` 与树表模式共用。
  **部门管理已迁到 tree-list（2026-12-27，`org-tree-list` 退役，app V227 / core V194 双轨）**：旧模板存在的唯一理由是部门弹窗两个自定义控件（上级部门树选/负责人选）只有宿主页装得下；配套给 `type=custom` 表单字段加了 `field.control`（查 `FormControls/registry.ts` 注册表，未命中回落宿主 `#field-<field>` 插槽——存量插槽宿主全部不受影响）与 `field.clearsOn`（被依赖字段变化时清空本字段，只在用户 change 流程执行，弹窗重开回填不触发），两个控件平移进 `FormControls/`（key `departmentParentTree`/`departmentLeaderSelect`，业务模块控件走 `registerFormControl` 登记，同 `registerListRenderer` 套路）。CRUD 走 `crud_json`；注册表条目 `org-tree-list` 已删除，残留引用行落「前端组件未注册」兜底提示。**权限注意**：左树走 system-organizations 资源绑定（默认绑组织架构页功能），只有部门管理功能的角色需在「页面功能」把该资源勾给它，否则左树空并提示无权限。同一资源绑给组织架构页功能之外的功能即可让只授权那些页面的角色看到左树（`sys_feature_api` 允许一资源多功能绑定），不必为部门单拆一份树配置。
  **部门右侧列表也切通用列表（2026-12-28，app V229 / core V196 双轨）**：取数从手写 `/organizations/departments/tree` 切到 `/system/lists/system-departments/list`（`query_table=sys_department`，平铺行由前端组树，照组织架构切换同一套路）。`DepartmentEntity` 标 `@QueryField`：`deptName`/`deptCode` 关键字，`parentId`/`deptPath` 排除；`query_meta_json.preGuard=DEPARTMENT_INSTITUTION_GUARD`（`DepartmentListScopeGuard`，core tenant 包）复刻原 `resolveInstitution` 三段语义——`institutionId` 必须等于登录机构（越机构 403）、**空参数回退登录机构**（不能裸用 `PARAM_EQ`，它对空参不设防）、平台管理员放行任意机构；不引入 `DepartmentScopeGuard` 的 DEPARTMENT 维度收口（旧树接口没有，保持迁移等价）。defaultSorts 沿用旧三键（deptLevel/sortNo/deptCode，组树顺序依赖它）。负责人列原依赖树接口联表补的 `leaderName`，通用单表没有——列改 `type=options`（`ConfigurableList` 新增列渲染类型：静态 `options` 或 `optionsLoader` 数据源编码，按 value→label 映射，选项未命中显示原始值）+ 内置数据源 `department-leaders`（id 10，禁删区间同步）指向新端点 `GET /organizations/departments/leaders`（与树接口同权限面；管理员空参给全机构映射清单，其余场景空参回退登录机构）。查询面板顺带增强：`query_json` 配关键字+状态、`page_json` 开 `queryConditions`。接口绑定由 `GenericListBindingBootstrap` 按 `menu_code=system_department` 启动补齐；权限洞察登记 `system_department`（`DepartmentGuardCatalogContributor`，ORG 维度，机构等值口径）。**旧树接口保留不删**——上级部门控件与用户管理仍用它（要树形+补名）。列编辑器「选项映射」类型的静态选项/数据源编码输入与未配提示一并落地。配置切换迁移踩了 JSON 函数连环静默无效坑（app V229 → V230 → V231 / core V196 → V197 → V198 三条补丁链）：V229 的 columns_json 改造整条无效（键路径当元素路径用），V230/V197 修好后 optionsLoader 仍缺（JSON_REPLACE 不新增键），V231/V198 用 JSON_SET 补齐——两条坑的通用教训见「迁移脚本生产兼容检查」第 10 条。
  **引用方影响面护栏（2026-12-27，程序引导代替人记）**：共享配置的耦合知识不能指望交付到项目上的人记住，用程序把它变成可见约束。① **引用关系现场派生，不登记**——`ListConfigService.findReferences` 扫 `sys_menu.props_json`（LIKE 预筛 + Java 侧「值恰等于资源编码」精确匹配，JSON 非法行不误报），暴露 `GET /api/system/list-configs/{resourceCode}/references`（登录可读）；不建引用登记表，登记表本身要人维护、会漂移。② **左树引用契约硬校验**——被 `treeResourceCode` 引用的配置在 create/update 时必须 `page_json` 显式 `paged=false`（清空壳等同开启分页，一并拦；报错列出引用菜单），删除任何被引用的配置直接拒绝（提示先改绑或改停用），`TreeListPage` 的运行时提示是同契约兜底。③ **选时防呆**——菜单编辑器 `treeResourceCode` 下拉只列显式 `paged=false` 的配置（`ListConfigOptionView` 带出 `paged` 标记），仍允许手输。④ **读时可见 + 写时确认**——列表配置编辑页（`ListConfigEditView.vue`）编辑态常驻引用方警示条，保存前对有引用方的配置弹确认框（软提示；硬校验只拦契约破坏项）。设计立场：**共享是默认，拆分是程序递过去的逃生门**——护栏让误改不可能静默发生，共享才没有实际风险；未来部门树需要不同口径（如显示已停用组织）时再拆专用配置，成本只是一条配置+改菜单 props。

### 岗位模板（2026-12 落地，`/system/job-templates`）

把典型岗位的「页面 + 功能 + 数据范围档位」组合预置成模板，建角色后一键套用，业务员不必逐项理解权限码：

- 表：`sys_job_template` / `sys_job_template_item`（`item_type` 为 `menu`/`feature`）/ `sys_job_template_scope`（`dimension_key` + `scope_level`，**只允许不需要选节点的档位，不允许 `CUSTOM`**）。模板表删除走物理删（唯一键含 `deleted` 仍按第 3 条口径收口）；内置模板不允许删除，只能停用。
- 内置模板通过 core 的 `JobTemplateContributor` SPI 注册，教培侧 `EducationJobTemplateContributor` 提供「授课教师 / 班主任 / 教务管理 / 财务收费」；`JobTemplateBootstrap` 启动时按 `template_code` 幂等播种。启动顺序：`FeatureBootstrap`（@Order 100）→ `JobTemplateFeatureRegistrar`（@Order 150，补齐内置功能 `job-template-manage`、接口绑定与平台管理员授权）→ `JobTemplateBootstrap`（@Order 200）。
- 套用（`POST /api/system/roles/{roleId}/apply-template`）：整组替换角色在授权目录内的页面与页面功能；授权目录之外既有权（如小程序节点）原样保留。数据范围按角色当前方案覆盖所有参与维度，模板没写的维度按 `ALL` 处理。页面/功能变化时调 `invalidateUserSessionsByRole` 踢会话；仅数据范围变化不踢。非平台管理员不能修改 `PLATFORM_ADMIN` 角色，也不能借套用模板给角色加上「系统设置」子树页面（保留第 8 条守卫）。
- 业务员可用性：岗位模板维护控制器标 `@FeatureManaged`，读写接口绑定到内置功能 `job-template-manage`；模板列表/详情只读接口与页面功能清单 `GET /api/system/features/pages` 同时绑定到 `role-assign-menus`，套用接口绑定到旧权限码 `system:role:manage` 的功能，让业务员只拿角色授权功能也能加载模板并套用。

## 角色数据范围：多维度多档（必填，2026-12 落地）

权限码回答"能不能做"，数据范围回答"能对哪些行做"。两者是叠加关系，**权限码不能替代服务端范围校验**；数据范围也不靠权限码数量解决（见「权限码与菜单节点的分配规则」第 12 条）。

**档位**（`DataScopeLevel`，代码常量即前后端协议）：

| 码 | 名称 | 锚点 | 覆盖 |
| --- | --- | --- | --- |
| `ALL` | 企业级 | 本人机构 | 本机构节点 |
| `ORG_AND_BELOW` | 企业及以下级 | 本人机构 | 本机构及其下级组织（`org_path` 子树） |
| `DEPT` | 部门级 | 本人部门 | 本人部门 |
| `DEPT_AND_BELOW` | 部门及以下级 | 本人部门 | 本人部门及其下级部门（`dept_path` 子树） |
| `SELF` | 个人级 | 本人账号 | 只到本人 |
| `RELATED` | 本人关联 | 维度自定 | 请求期由该维度的 `RoleDataScopeAssignmentExpander` 按业务关系动态展开成白名单（见下） |
| `CUSTOM` | 自定义 | — | 管理员显式勾选的节点白名单 |

包含关系是 `ORG_AND_BELOW ⊃ ALL ⊃ DEPT_AND_BELOW ⊃ DEPT ⊃ SELF`：**`ORG_AND_BELOW` 比 `ALL` 宽**（它还含下级组织）。界面展示顺序用 `DISPLAY_ORDER`，多角色取宽用 `WIDTH_ORDER`，两者不同，别拿展示顺序当包含关系。

**维度**（`RoleDataScopeDimension`，各模块注册，界面按 `order()` 排列）：

| 维度 | 归属 | order | 开放档位 |
| --- | --- | --- | --- |
| `ORG`（可访问组织） | cornerstone-core | 10 | `ALL` / `ORG_AND_BELOW` / `CUSTOM` |
| `DEPARTMENT`（可访问部门） | cornerstone-core | 20 | 除 `RELATED` 外其余档位全开 |
| `CAMPUS`（可访问校区） | module-organization | 30 | `ALL` / `CUSTOM` |
| `CLASS`（可访问班级） | module-education | 40 | `ALL` / `RELATED` / `CUSTOM` |

组织与部门维度必须留在 core：core 不许出现"校区"等业务词（`ExternalIdVocabularyGuardTest`），而底座自己的用户列表就要用它们。校区/班级维度只开"全部/本人关联/指定"这类档位——它们是业务节点，没有部门级/个人级这类锚点。班级维度同样必须留在 module-education（core 不许出现"班级"等教培业务词）。

**`RELATED`（本人关联）动态档**：快照里只存 `RELATED` 档位本身、不存节点；`AuthApplicationServiceImpl.authenticateToken` 每次请求按已注册的 `RoleDataScopeAssignmentExpander` SPI 展开成 `CUSTOM` 白名单（展开结果与原白名单取并集；展开为空集时仍返回 `CUSTOM` 空集，失败方向收紧，绝不能退化成不限制）。班级维度的展开器是 `ClassRoleDataScopeExpander`，**全系统只有这一处**维护"教师能看到哪些班级"：`jp_teacher.user_id = 当前账号`（同机构）→ `jp_class_teacher` 中 `status='active'` 且 `left_at` 为空或 `>= 今天` 的全部任课关系（主讲、助教、代课一视同仁）→ 仍存在的 `jp_class`。**故意不读 `jp_schedule_teacher_rel`，也不直接读 `jp_class.teacher_id`**：前者口径不同，后者只是主讲关系的镜像；老师看不到某个班时由业务员在班级任课里补关系。因为是请求期展开，换班/加任课立即生效，不需要重新登录。

- **方案（可维护，不再写死端判断）**：`sys_role_data_scope_scheme` 声明"哪些端默认参与哪些维度"，`sys_role_data_scope_scheme_dim` 存方案包含的维度；`sys_role.data_scope_scheme` 让角色显式挂方案。解析顺序：**角色显式方案 > 所属端的默认方案（`applies_portal + is_default`）> 该端没有任何方案（不参与任何维度，失败方向是收紧）**。`applies_portal` 为空的默认方案是"未单独配置的端"的兜底（教培用它承载家长/学生端）。内置种子：`ADMIN_DEFAULT`（admin，组织/部门/校区）与 `MINIAPP_BINDING`（兜底，不参与维度，说明文案写明"按家长-学员绑定关系维护"）。方案只能决定"参与哪些维度"，**不提供"不限制"开关**——不受限仍只属于代码常量 `PLATFORM_ADMIN`。方案维护接口 `/api/system/role-data-scope-schemes` 的写操作只允许平台管理员，界面入口在角色数据范围弹窗的「管理方案」。**新增维度后必须把它勾进相应方案**：方案外的维度运行时永远不会被读取，`replace` 也会拒绝写入（中文 400）。`CLASS` 维度由教培侧 `V195` 写入 `ADMIN_DEFAULT` 方案（方案种子的双轨是 core V144 / 教培 V155；`CLASS` 只在装配了 module-education 的教培侧有意义，所以这一条只写教培迁移，不配 core 双胞胎）。
- **多角色并集**：`RoleSchemeAssignment` 按角色解析参与维度；同一维度只用**参与该维度**的角色喂给 `RoleDataScopeRowLoader#combine`。未参与的角色不能传给 `combine`——它会被当成"未配置 → 不限制"，把方案边界放大。`RoleSchemeAssignment#participatingRoles` 为空时整个维度跳过，由守卫回退到机构默认口径。
- **存储**：`sys_role_data_scope(role_id, institution_id, scope_type, scope_value, scope_level)`，`scope_level` 由 V154（core V143）新增。非 `CUSTOM` 档只写一行哨兵 `scope_value=0`（档位以登录用户为锚点，不需要节点）；只有 `CUSTOM` 写真实节点。保存按 `(role_id, institution_id, scope_type)` 物理删旧行再插入。**菜单页面授权与数据范围拆成两个独立入口、独立接口保存，互不覆盖**：角色管理列表的「授权页面与功能」走 `PUT /api/system/roles/{roleId}/authorizations`（`updateRoleAuthorization`，只改页面节点，功能授权走功能接口），「配置数据范围」走 `PUT /api/system/roles/{roleId}/data-scopes`（`updateRoleDataScope`，只改数据范围）。`RoleDataScopeServiceImpl#replace` 逐条校验：档位非法、维度不支持该档、**维度不属于角色当前方案**、非自定义却带了节点、自定义为空或含 0、节点不属于本机构，一律中文 400。角色换方案时先落方案再保存维度，并清理不再属于新方案的授权行（`physicalDeleteExcept` / `physicalDeleteAllByRole`），避免脏行"复活"。
- **合并（多角色并集）**：`RoleDataScopeRowLoader#combine`。任一角色未配置 → 整体不限制（null）；否则档位取 `WIDTH_ORDER` 里最宽的一档，**所有自定义白名单跨角色并集叠加在档位之上**（`DEPT` + `{11}` = 本部门 ∪ 11）。最宽档位仍是 `ALL` 才折算成 null（=不限制）。**不要把它"优化"回"遇到 ALL 就提前返回 null"**：`ALL` 只覆盖本机构，`ALL + ORG_AND_BELOW` 必须合并成 `ORG_AND_BELOW`（`RoleDataScopeRowLoaderTest` 锁这条）。脏档位按 `CUSTOM`（最窄）处理，空白名单 / 缺锚点列一律 `1 = 0`。
- **继承**：授权行按「角色 + 机构」存储，但角色是全局的、通常由上级组织创建。读取时沿 `sys_institution.org_path` 取祖先链，**按角色取最近的机构**：下级机构配过就用它（覆盖上级），没配就继承上级，都没有才算未配置。锚点档位在查询时按登录用户展开，所以继承后「部门级」仍是分公司自己的部门，不会被挪到集团部门。**例外：`CLASS` 维度不继承**（`ClassRoleDataScopeResolver`）——班级 ID 属于各机构自己的 `jp_class`，上级白名单套到分公司只会得到空集。只读当前机构的行；若上级配过非 `ALL` 的班级范围而当前机构没配，按 `CUSTOM` 空集拒绝（失败方向收紧），不会退化成"不限制"。
- **快照**：事实源是 `AuthenticatedUser.dataScopes`（`Map<维度, DataScopeAssignment>`），由 `UserAccessTokenService` 登录时**先按方案解析每个角色的参与维度**，再遍历 `RoleDataScopeResolver` 解析后写 Redis；**只有受限维度才会出现**（`ALL` 已在 `combine` 里折算成 null，不会进快照）。`RELATED` 档位只写档位本身，由 `authenticateToken` 每次请求用 `RoleDataScopeAssignmentExpander` 展开（见上）。小程序家长/学生端不再由代码 `if (portal != admin) return` 短路，而是解析到 `MINIAPP_BINDING`（无维度）；端判断已搬到方案数据。`dataScopeKey / dataScopeIds` 只是校区维度的兼容镜像（`CampusScopeGuard` 与前端 `educationScope` 还在用），不是事实源。`AuthApplicationServiceImpl.authenticateToken` 每次请求重建 principal 时**必须原样带回 `departmentId` 与 `dataScopes`**（漏传 = 第一次请求受限、刷新又变全部）。JWT 不加 claim，Redis 会话是唯一事实源；新增字段必须是引用类型，旧 Redis JSON 缺字段才能反序列化为 null。`PLATFORM_ADMIN` 的"不受限"仍在代码里短路，方案不能授予它。
- **强制点**：
  - 组织/部门：`OrgScopeGuard`（core，静态读 `AuthContext`）恒叠加在带机构列的查询上；`DepartmentScopeGuard` 只在 `assignment() != null`（快照里真的出现过）时才叠加，否则它会把组织维度放宽出的下级子树又收窄回本机构——`SystemUserServiceImpl#applyDataScope` 就是这个写法，新表照抄。
  - 组织/部门守卫把 **null 与 `ALL` 都解释成 `institution_id = 本人机构`**：底座查询没有别处的机构收口，少一个条件就是跨租户读全表，所以这里不能"没配置就不过滤"。
  - 校区：`CampusScopeGuard`（module-organization）沿用旧语义，`restricted()` 为 false（含 null）即不限制。列语义：非空归属列 `apply`，NULL=机构通用 `applyIncludingNull`，0=全校区 `applyWithAllSentinel`，无校区列经班级推导 `applyClassIds` / `EducationCampusScopeSupport`。写侧用 `assertCampus` / `assertNullableCampus` / `assertUnrestricted`。
  - 班级：`ClassScopeGuard`（module-education，静态读快照 `CLASS` 维度）。与校区维度**叠加取交集**（两者都调用，不是二选一）：班级表按 `id` 收窄；班级学员/任课/考勤按 `class_id`；排课计划/课次、收费台账、变更通知同样 `class_id IN 白名单`；学员与家长经 `EducationCampusScopeSupport` 的联合 EXISTS 按「校区允许的班级 ∩ 班级白名单」判断。列语义同校区：限定班级列 `apply`，0=全班级通用 `applyWithAllSentinel`（收费价目可见不可改），写侧 `assertClass` / `assertClassOrAll` / `assertUnrestricted`。受限且白名单为空一律 `1 = 0` / 403（FAIL-CLOSED）。新建/导入班级、自动排课批次执行与撤销、教师/教室级排课规则、全校区或未限定班级的公告，只有不受班级范围限制的角色能做。
  - 跨维度取舍：**校区 ∩ 班级**（AND）。学生可见 = 存在一条名册关系同时满足校区与班级条件；学生写侧更严，该学生**所有**班级关系都必须在范围内，避免改到其他班级的共享档案。排课完成度、收费汇总等聚合报表同样按两个维度同时收窄。
  - 客户端传来的 `institutionId` / `campusId` 只是额外筛选：机构筛选先过 `OrgScopeGuard.assertFilterable`（范围外直接 403；`ORG_AND_BELOW` 不前置拦，交给子树求交），为 null 绝不放宽服务端范围。
- **新增带机构/部门/校区/班级维度的查询或写入时必须接上对应 Guard**：只做前端筛选等于没做。本阶段「企业及以下级」只放宽**读**，写仍走 `InstitutionScopeGuard.assertOwn`（非平台管理员只能写本机构）。公告的 `campus_scope=all` 对受限角色不可见写入（`assertUnrestricted`），读取按 `campus_ids` / 班级所在校区与可访问校区求交集；班级维度再对 `class_ids` 与班级白名单求交（全机构公告 `campus_scope=all` 不受班级维度影响）。删除班级前检查 `sys_role_data_scope` 中 `CLASS` 引用并拒绝。
- **不踢会话**：仅调整数据范围（`dataScopes`）时不调 `invalidateUserSessionsByRole`——范围在查询侧按库实时收窄，为一次范围调整把整批用户踢下线是突兀的副作用。只有页面授权（`finalMenuIds`）真的变了才踢；提示文案据此写成"下次登录生效，需要时可自行重新登录"。删除校区前仍会检查 `sys_role_data_scope` 引用并拒绝。
- **后续**：业务表资源与动态表资源都已统一由数据库配置维护（默认绑定由 `V211` 初始化），代码里只保留资源键常量；调整归属列只需在「数据范围配置」页面修改，不再改 Java 声明。维度名固定为 `ORG` / `DEPARTMENT` / `CAMPUS` / `CLASS`，不在权限码上带 `:mine` / `:own` 后缀。
- **资源列绑定（阶段一，2026-12-22 落地）**：`DataScopeResourceContributor`（core SPI）按资源（表名）声明「维度 → 列 + 模式」，各模块注册；`DataScopeResourceRegistry` 启动期合并并拒绝重复资源键；`DataScopeApplier` 是统一显式入口，按资源键把全部维度条件追加到 `QueryWrapper`，查不到资源或维度执行器直接抛错（不允许静默不过滤）。列模式目前为 `DIRECT`（非空归属列）、`INCLUDING_NULL`（NULL=机构通用可见）、`WITH_ALL_SENTINEL`（哨兵值全可见）；无直接列需经关联推导的仍走业务显式守卫（如 `CampusScopeGuard.applyClassIds`）。组织/场地首例：`OrganizationDataScopeResourceContributor` 声明 `jp_campus` / `jp_classroom` / `jp_time_slot_template` / `jp_time_slot`，`CampusServiceImpl#listCampuses` 已切到 `DataScopeApplier.apply(wrapper, "jp_campus")`；`CampusScopeGuard` 改为优先读取快照 `dataScopes`（旧会话回落兼容镜像）。
- **接口声明与 AUTO 拦截器（阶段二，2026-12-22 落地，默认 shadow）**：控制器方法/类上标 `@DataScope(resources = "资源键", mode = AUTO|EXPLICIT)`，`resources` 必须已在注册表声明；`DataScopeEndpointCatalog` 启动期（`SmartInitializingSingleton`）扫描 `RequestMappingHandlerMapping` 并校验（未声明资源直接让容器启动失败，失败方向安全），`handlerKey` 与 `sys_feature_api.handler_key` 完全同口径，不解析源码、不靠 URL 通配。`DataScopeHandlerInterceptor` 把命中的声明写入 `DataScopeContextHolder`（WebMvc 切片测试无目录时保持空上下文）；`DataScopePermissionHandler`（MyBatis-Plus `DataPermissionInterceptor`）只对 `mode=AUTO` 的接口按 `cornerstone.data-scope.mode` 生效：`off` 不改写、`shadow` 只打日志、`enforce` 用 `DataScopeApplier.conditions` + JSqlParser 追加条件。**默认 `shadow`**（`application.yml` 可用 `DATA_SCOPE_MODE` 覆盖）；当前 `CampusController#list` 已标 `@DataScope`，但显式守卫仍是权威，写操作与复杂语义（EXISTS/关联推导）保持显式，切 `enforce` 并移除显式调用前必须先用影子日志核对。权限洞察「页面权限档案」的「资源字段绑定」列直接展示接口声明的资源与维度列，不需要读代码。
- **可改写法的列表/分页接口已迁移（阶段三，2026-12-22 落地）**：只迁移「有直接归属列、语义简单」的查询，服务端统一调 `DataScopeApplier.apply`，控制器标 `@DataScope` 供权限洞察展示与后续 AUTO 灰度；写校验、经名册/班级推导（学员、公告、排课规则）、多态 `target_type/target_id`、跨表聚合仍保留显式守卫，不在本阶段硬改。已迁移：组织侧 `jp_campus` / `jp_classroom` / `jp_time_slot` / `jp_time_slot_template`（`CampusServiceImpl`、`ClassroomServiceImpl`、`TimeSlotServiceImpl`、`TimeSlotTemplateServiceImpl`）；教务侧 `jp_teacher`（含 NULL=机构通用）、`jp_class`（主键即班级列）、`jp_fee_price`（0=通用哨兵）、`jp_fee_ledger`、`jp_school_calendar_day`（0=全校区哨兵）、`jp_schedule_plan`、`schedule_lesson`、`jp_schedule_auto_batch`、`jp_class_change_notice`（校区 NULL=机构通用）（`TeacherServiceImpl`、`TeachingClassServiceImpl`、`FeePriceServiceImpl`、`FeeLedgerServiceImpl`、`SchoolCalendarServiceImpl`、`SchedulePlanServiceImpl`、`ScheduleLessonServiceImpl`、`ScheduleCompletenessServiceImpl`、`ScheduleAutoBatchServiceImpl`、`ClassChangeNoticeServiceImpl`、`TeacherAccountLinkServiceImpl`、`AttendanceServiceImpl` 的汇总/明细课次查询，以及 `TeacherImportServiceImpl` / `ClassImportServiceImpl` / `ClassStudentImportServiceImpl` 的校区/班级校验查询）。教务资源与班级维度执行器集中在 `EducationDataScopeResourceContributor` / `ClassDataScopeDimensionApplier`；新增直接列资源照此声明并先验证单测，复杂表继续显式守卫。
- **数据范围资源统一配置化（阶段四，2026-12-23 落地，2026-12-23 收口为纯配置）**：业务表资源与动态单表（`sys_dynamic_table` 登记的物理表）的行级数据范围声明都落在 `sys_data_scope_resource`（资源键为物理表名，`sys_data_scope_resource_binding` 存维度 → 物理数字列 + 收窄模式 + 哨兵值，两表唯一键均含 `deleted`，配置物理删除）。原先的 `DataScopeResourceContributor` SPI 与两个模块 Contributor 已移除，代码里只保留资源键常量 `OrganizationDataScopeResources` / `EducationDataScopeResources`；13 个业务表资源的默认绑定由教培 `V211__seed_data_scope_resources.sql` 初始化。迁移双轨：core `V182` / 教培 `V209`（表结构一致）；core `V183` / 教培 `V210`（「数据范围配置」菜单页 id=223，低代码配置分组下，路径 `/system/data-scope-resources`，权限沿用 `system:dynamic-table:manage`）。规则：① 维度必须有 `DataScopeDimensionApplier` 执行器，收窄方式必须在 `DataScopeDimensionApplier#supportedModes()` 内（`ORG` 只开放 `DIRECT`，其余默认三种）；② 列必须是 `INFORMATION_SCHEMA` 里真实存在的数字列（业务表资源用 `DynamicSchemaService.columns(物理表)` 读取，不做动态表 13 列校验；动态表沿用 `schema(物理表)`）；③ 同资源同维度只允许一条；④ 业务表资源按资源键整体替换绑定且**不允许清除**（避免查询侧因配置缺失直接失败）；动态表首次保存创建资源记录，清除后恢复不做行级过滤；⑤ 删动态表登记时一并清掉配置。`DataScopeResourceRegistry` 通过 `DataScopeResourceOverlayProvider` 懒加载数据库配置（首次使用或保存/清除事务提交后 `refresh()`），容器注入只保存 `ObjectProvider`（不能在构造期解析 Mapper，否则与 MyBatis 拦截器/SqlSessionFactory 成环）；单测用构造器直接注入固定资源。`DynamicDataServiceImpl` 对已配置资源的动态表在分页/COUNT/聚合/按 ID 查询/更新/删除/批量删除/启停统一追加 `DataScopeApplier.quotedConditions(资源键)`（列名加反引号防保留字）；未配置的动态表保持原有不做行级过滤的行为；`create`/`update` 在同一事务内带范围回读，写入行落到范围外则抛错回滚；`batchDelete` 先按范围核对数量，有越权/不存在记录整批拒绝。页面接口：`/api/system/data-scope-resources`（`GET` 列表、`GET/PUT/DELETE /{resourceKey}`，权限 `system:dynamic-table:manage`），动态表旧接口 `GET/PUT/DELETE /api/system/dynamic-tables/{id}/data-scope` 保留并委托同一实现；前端数据范围配置统一在「数据范围配置」页面维护（共用 `DataScopeConfigDialog.vue`），「动态表登记」页不再放重复入口。

**已知缺口（本次只记录、不修）**：`RoleDataScopeServiceImpl#list` 按 `resolvedInstitutionId` 等值查行，不走 `RoleDataScopeRowLoader` 的祖先链，而 `combine` 会继承上级配置。后果：集团在集团机构配了某角色，分公司管理员打开同一角色弹窗会看到 `configured=false` / 显示「企业级」，但该角色在分公司的用户实际已被收窄；此时在分公司保存会写一条分公司自己的行**覆盖**上级配置。所以 `RoleDataScopeView.configured` 不能当权限事实源用，判"这个角色到底能看什么"要看登录快照或 `RoleDataScopeRowLoader#resolve`。修法是把 `list` 也走祖先链（显示"继承自上级"并在无权限时禁止覆盖），属下一批。

## 权限洞察：页面权限档案 + 权限解释器（必填，2026-12 落地，`/system/permission-insight`）

三层权限（页面入口 / 页面功能 / 数据范围）分散在三处配置界面，出了问题很难回答「他到底能看到什么」。权限洞察把三层在一处摊开，分两个页签：

- **页面权限档案**（`GET /api/system/permission-insight/profile`）：逐页列出「能进入的角色 / 页面功能与接口绑定数 / 数据范围守卫登记 / 资源字段绑定（由接口 `@DataScope` 声明聚合，含维度、列、列模式与哨兵值）」，另附「登录即可读的接口」清单（未绑定任何功能的读接口，任何登录账号都能调，上限展示 200 条）与「维度 × 角色配置矩阵」（当前机构视角，未配置标红）。
- **权限解释器**（`GET /api/system/permission-insight/explain?userId=&menuCode=`）：选一个账号 + 一个页面，按**登录快照同一套解析口径**离线解析并就地展开动态档位，给出：能否进入页面、入口来自哪个角色、页面功能授予情况、每个维度的生效档位与白名单（选项缺名退化显示 ID）、**预计可见行数**，以及警告（参与未配置放大成不限制 / 无守卫 / 页面未登记 / 目标是平台管理员等）。

关键实现与约定：

- **快照解析唯一入口**：`DataScopeSnapshotResolver`（core），登录签发与洞察共用。两条出口的差异必须记住：登录走 `resolveLoginSnapshot`——**`RELATED` 保持档位本身不展开**（展开由 `authenticateToken` 每请求现算，换班/加任课才能即时生效）；洞察走 `resolveDetailed`——逐维度给出参与角色、每角色单独结果、合并结果与展开后的最终赋值。`perRole` 的值可为 null（未配置角色），**不能用 `Map.copyOf` 装它**（禁 null 值，会 NPE），要用 `Collections.unmodifiableMap`。
- **守卫登记 SPI**：`PageGuardCatalogContributor`（core）按页面声明受哪些维度收窄（`dimensionKeys`）与中文说明；教培侧 `EducationPageGuardCatalogContributor` 覆盖 17 个教培页面，组织侧 `OrganizationPageGuardCatalogContributor` 覆盖 4 个。**改任何页面的守卫逻辑必须同步改登记**，口径漂移会让档案与解释器说谎；已知无守卫的页面（课程 / 班型 / 消息类型 / 阅读台账）要显式登记空维度并在说明里写明「缺口」，不许装作已登记。档案里「未登记」的页面会标黄提示补登记。
- **行数估算 SPI**：`PageRowCounter`（core）按页面返回「预计可见 N 名学员/个班级/…」，估算失败只吞异常不影响解释主体。教培侧的学员/班级/教师计数器**必须复用守卫同款条件**（学员经 `EducationCampusScopeSupport.staticCondition`，与真实 EXISTS 完全同口径），保证「解释器说能看到 N 行」与真实查询一致。
- **访问门槛**：平台管理员，或持有「授权页面与功能」（`role-assign-menus`）功能的账号（service 层校验，中文 403）——能管角色的人才能看权限洞察。两个接口都是只读 GET，无写接口。菜单种子：core V181 / app V206（菜单 222，`system_permission_insight`，挂在「机构与权限」目录）。

## 统一响应与全局异常

- `ApiResponseAdvice`（`@ControllerAdvice`）自动把 controller 返回值包成 `ApiResponse{code/success/message/data/timestamp/traceId/path}`，controller 直接返回数据对象即可，不要手动包 `ApiResponse`。`null` 与 `Resource` 不包装。
- **新增 `byte[]` 返回接口（导出 Excel/图片、`/v3/api-docs` 等）必须绕过统一包装**：历史上 springdoc 的 `byte[]` 被强包进 `ApiResponse` 导致 `/v3/api-docs` 500（`ClassCastException: ApiResponse cannot be cast to [B`）。已在 `supports()` 开头放行 `ByteArrayHttpMessageConverter`，新增二进制接口保持该分支，症状复现先查 `common/web/ApiResponseAdvice.java`。验证：`/v3/api-docs` 返回 200 JSON。
- 业务错误抛 `BusinessException(ResultCode, message)`，由 `GlobalExceptionHandler` 统一渲染（校验异常、`AuthenticationException`、`AccessDeniedException`、`NoResourceFoundException` 也在此统一转失败响应），不要在 controller 拼响应。`ResultCode` 为固定枚举：`SUCCESS/BAD_REQUEST/UNAUTHORIZED/FORBIDDEN/NOT_FOUND/VALIDATION_ERROR/INTERNAL_ERROR`。
- `TraceIdFilter` 给每个请求打 `traceId`，`ApiResponse` 会带上，排障时可用。

## 模块划分与持久化

- 包结构（阶段四起）：底座在 `com.cornerstone.core.*`，七个顶层包 `auth` / `system` / `common` / `config` / `tenant`（机构=租户）/ `audit` / `file`（通用文件能力）；业务在 `com.cornerstone.module.*`，`organization`（校区/教室/学期/时间段）→ `module-organization`、`education`（教师/学员/班级/课程/报名/排课/考勤/公告/收费/消息/小程序）→ `module-education`；`app` 只放主类 `com.cornerstone.CornerstoneApplication`。
- 模块内子包（2026-11-27 起 `module-education` 改为**功能域优先**）：`<功能域>/controller / service(+impl) / dto / support`，功能域是 `teacher` / `student` / `teachingclass`（班级·名册·分班·主讲·变动通知）/ `course`（课程·分类·班型）/ `schedule`（排课·课次·校历·补排·完成度·节次引用）/ `attendance` / `announcement` / `miniapp` / `fee` / `message`。**共享层留顶层**：`domain/entity`（22 个实体）、`mapper`（22 个 Mapper）、`config`、`listener`、`support`（Xlsx 导入、校区范围、字典校验）、`dto`（只放跨域共用的 `XlsxImportResult` / `XlsxImportRowView`）、`repository`（仅 package-info）。`fee/` 与 `message/` 的实体与 Mapper 留在各自域内。
  - 为什么实体与 Mapper 留顶层：功能域之间存在 `attendance ↔ schedule`（点名查课次、节次引用清理查考勤）、`teachingclass ↔ student`（学员查所属班级、班级查名册）、`support ↔ teachingclass`（校区范围经班级推导）三个环，**全部经过实体/Mapper**。实体与 Mapper 留顶层当共享数据层，功能域这一层就没有环；真要拆 Maven 模块时，这三个环必须先拆掉（跨模块循环编译不过）。
  - 新增类按功能域放：写收费放 `fee/`、写消息放 `message/`、写排课放 `schedule/`。**顶层已不存在 `controller` 与 `service` 包**，只剩共享层；不要为了图省事新建它们。
  - `fee/` 与 `message/` 原本就自成分域，本次只把内部子包补成同一套 `controller / service(+impl) / dto / support / domain/entity / mapper`，并补上缺失的 `package-info`。
  - 每个包都带 `package-info.java`（`@NonNullApi`），新增包照抄一份，否则空指针告警语义会与其余包不一致。`fee/` 与 `message/` 的 `domain/entity`、`mapper` 仍在各自域内（它们不参与那三个环）。
  - `module-organization` 仍是分层式（`controller / service / dto / domain / mapper`），它只有 5 个聚合根、规模不到需要分域的程度，不要为了"一致"去拆。
- 模块内通用约定（两类模块都适用）：`repository` 仅 org/edu 有（当前只有 `package-info`，实体查询全部走 mapper）；简单 CRUD 走 mapper。
- `CornerstoneProperties.modules.*-enabled` 自阶段二C 起是**真开关**（`@ConditionalOnProperty` 落在各模块 `XxxModuleAutoConfiguration` 上），见「模块装配与开关」。
- 实体继承 `BaseEntity`：雪花 `Long` id（`IdType.ASSIGN_ID`）、审计字段、`deleted`（`@TableLogic`）。建表 `deleted` 默认 0。
- **部门归属组织（`sys_department.institution_id`，2026-12-06）**：部门树按组织隔离，`institution_id`/`parent_id` 必须同组织。编辑部门时允许改所属组织，但只有**没有下级部门、也没有用户挂在该部门下**的空部门能移动（`DepartmentServiceImpl#assertInstitutionMoveAllowed`）；换组织时上级部门与负责人必须在新组织里重新选。组织下拉统一走 `GET /api/organizations/institutions/options`（登录即可，只回 id/编码/名称，平台管理员全量、其他账号只回本机构），并在 `sys_data_source` 登记为编码 `organizations`（教培 V153 / core V142），供部门弹窗与列表配置共用；旧的 `institutions` 数据源指向完整机构列表，保留兼容。
- Mapper 扫描按模块各自声明：core 的 `MybatisPlusConfig` 扫 `auth`/`system`/`tenant`/`file` 四个 mapper 包，`AuditDataSourceConfig` 单独扫 `audit.mapper`（日志库），各业务模块在自己的 `XxxModuleAutoConfiguration` 上 `@MapperScan` 本模块 mapper 包（`sqlSessionFactoryRef` 都指到 `primarySqlSessionFactory`）。新模块不需要改 core。XML 位置 `classpath*:/mapper/**/*.xml`（当前 `app/src/main/resources/mapper/` 为空，全部走 `BaseMapper`）；分页用 `PaginationInnerInterceptor`（MySQL 方言）。
- **oper_log 按月分区（2026-12，audit-migration V4 / 底座 V102）**：`RANGE COLUMNS(created_at)`，分区即归档单元——保留期清理 = `DROP PARTITION`，不做逐行 DELETE；主键因此是 `(id, created_at)` 复合（分区键必须在主键内的 MySQL 硬约束，雪花 id 全局唯一语义无损，该表从不 `selectById`，实体/Mapper 无感知）。`OperLogPartitionMaintenanceJob` 每天 3:40 把缺的月份从 `pmax` `REORGANIZE` 拆出（`pbegin`/`pmax` 永不参与清理），开关与保留期走系统参数 `audit.partition.*`（见「系统参数优先入库」清单）；`OperLogQueryService` 在客户端没给 createdAt 条件时默认限定查询窗口（`audit.partition.query_window_months`，默认 6 个月）避免扫全部分区。新项目接底座基线时两条 audit-migration 轨都会长出同样的分区结构，无需额外配置。
- **文件能力（`core/file`，SPI）**：业务表只存 `fileId`，**不存 objectKey/bucket/URL**；对象键由后端生成（`机构ID/yyyy/MM/UUID.扩展名`）。存储后端由 `cornerstone.file.provider` 切换（`minio` 生产 / `local` 本机兜底），`FileStorage` 是 SPI，加 S3/OSS 只加一个实现。`sys_file` 用物理删除（`FileMapper#physicalDeleteById`），`biz_id IS NULL` 且超过 `file.orphan.retention_hours` 的行由定时任务清理；业务保存文件引用时在自己的事务里调 `FileService#bind`，不要另开公开绑定接口。
  - **头像（`core/auth`，V114 / core V117 双轨）**：`sys_user_account.avatar_file_id` 存 fileId，文件按 `(biz_type='user_avatar', biz_id=用户ID)` 绑定，否则会被孤儿清理删掉。只提供**本人**上传/清除（`POST|DELETE /api/auth/me/avatar`，登录即可、不挂码），不做管理员代设。换头像时旧文件只解绑不立即删（对象存储删除不可回滚），交给孤儿清理回收；账号注销由 `UserAvatarCleanupListener` 调 `FileService#releaseBoundByBiz` 释放绑定——账号行物理删除后若还绑着，文件永远清不掉。PC 端入口是顶栏「个人信息」弹窗（`UserProfileDialog`）：除头像外展示 `phone`/`lastLoginAt`/`passwordUpdatedAt`/`roleNames`（均由 `/api/auth/me` 下发），并把改密表单（`ChangePasswordForm`，与强制改密页共用）收在同一弹窗里。
- schema 变更一律走 Flyway：`backend/app/src/main/resources/db/migration/V<n>__desc.sql`（迁移脚本目前全部集中在 `app/` 模块，阶段二C 才按模块拆分目录），表名前缀按归属分：**底座表 `sys_`**（认证授权/系统配置/租户，阶段五-0b 起统一，V40 把原 `jp_user_account`/`jp_role`/`jp_user_role_rel`/`jp_institution` 改了名，索引与外键键名保持历史 `jp_` 不动）、**业务模块表 `jp_`**，**不要手改既有迁移**（已上生产的迁移出问题时同样走新增 `V<n+1>` 修复；仅本地验证阶段、生产未跑过的迁移允许改写并本地删 `flyway_schema_history` 对应行重放）。

## 迁移脚本生产兼容检查（必填，V38 生产翻车事故固化）

**服务器口径：只支持 MySQL 8.x（8.0 起），不兼容 5.7/5.x**。不为旧版本做任何写法妥协，也不允许再引入"因为 5.7 没有所以绕一下"的理由；现场库若低于 8.x，要求升级到 8.x，不通过改迁移去适配。版本以 `SELECT VERSION()` 为准，别拿 compose 的镜像声明当实况（本机实为 8.0.46，见「后端常用命令」的本地依赖一条）。

**"解析器退化"这个旧依据已在 2026-09-26 撤回**，改成下面的实测结论，别再拿它当禁项的理由：

- 先前写的"Flyway 11.7.2 的 MySQL 支持上限是 8.1，连到 8.4 会退化走 `MySQL-5 SqlParser`"在本机**查不到任何佐证**：flyway-core / flyway-mysql 11.7.2（含仓库里 8.0.5、8.5.11、8.5.13、9.22.3、10.10.0 的 jar）内不存在 `MySQL-5` 与 `SqlParser` 这两个字符串，MySQL 侧只有 `MySQLParser` 与 `MariaDBParser` 两个实现，也没有任何版本上限判定。
- 同一套 Flyway 11.7.2 打到 MySQL **8.0.46** 做真回放，`WITH ... AS` 更新、`ROW_NUMBER() OVER ()` 更新、`DEFAULT (IF(1 = 1, 'yes', 'no'))` 三种写法**全部原样执行通过**（`-X` 打印的 `Executing SQL` 与源文件一字不差，说明没有被改写或错切）。
- 所以下面这批禁项当前的身份是**保守口径**，不是"已定位的解析器缺陷"。生产 8.4 那次 `MySQL-5 SqlParser failed` 的组件归属还没查实——要查实得翻生产启动日志里第一条 Flyway/SQL 报错，并核对部署 jar 内 `org/flywaydb/` 的实际版本。在查实之前照旧执行（改口径要重新回放验证，成本远低于再翻一次生产）；要放开某一条，先在与生产同版本的库上实测通过，再把本节的依据替换成那次实测。
- **已经发过的迁移脚本里那些"Flyway 的 MySQL-5 解析器"注释不要回头改**（V48/V49/V59/V70/V71 与 core 的 V106/V107）：改一个字符就变 checksum，生产会直接拒绝启动，按「已上生产不许原地改」的规矩只能新增迁移，而迁移内容一个字都不需要变。本节把口径纠正过来就够了。

**每个新迁移提交前必须逐条自查以下各项**，任何一条不满足就不许合并：

1. **暂不使用 MySQL 8.0-only 语法**（保守口径，见上面 2026-09-26 的实测：这三样在 8.0.46 + Flyway 11.7.2 已验证可跑，生产侧未复测前不放开）：CTE（`WITH ... AS`）、窗口函数（`ROW_NUMBER() OVER (...)`）、`JSON_TABLE`。去重等操作改用 `DELETE t1 FROM t JOIN t t2 ON t1.id > t2.id AND ...` 自连接。**`utf8mb4_0900_ai_ci` 一类的 8.0 专属排序规则不在此列、任何情况都不许写**——那是第 2 条的排序规则漂移问题，跟解析器无关。
2. **建表/加列必须显式写 `COLLATE`**：只写 `DEFAULT CHARSET=utf8mb4` 会让排序规则随服务器默认漂移（8.4 默认 `utf8mb4_0900_ai_ci`），同一脚本在不同环境长出不同表。本项目统一 `ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci`；V14 漏写导致的漂移已由 V44 归一。
3. **禁用 MariaDB 方言**：`ALTER TABLE ... ADD COLUMN|DROP INDEX|MODIFY COLUMN IF [NOT] EXISTS` 在 MySQL 任何版本都不存在，只有 `CREATE TABLE IF NOT EXISTS` 合法。
4. **暂不使用 `IF(` 函数**（保守口径）：旧依据"Flyway 解析器会把表达式里的 `IF (` 按存储程序 `IF...THEN...END IF` 块处理"已被 2026-09-26 的实测否证（`DEFAULT (IF(1 = 1, 'yes', 'no'))` 被原样执行通过）。仍先不放开，是因为只验了一种上下文；要放开就在与生产同版本的库上把你实际要用的写法跑通再改。表达式里需要条件时用 `CASE WHEN ... END`（V72 的生成列就是这么写的，已验证）。`IFNULL`/`CONCAT`/`GROUP_CONCAT` 从来不受影响。
5. **迁移保持普通 DDL、一条路径**：不写 `@sql + PREPARE` 动态守卫（审查口径：脚本要一眼读懂）。唯一键重建按"**先建新键、后删旧键**"顺序：新键同样以 institution_id 开头，外键最左前缀索引全程不断（避免 1553）；若新旧键**同名**，先建新会报 1061 Duplicate key name，必须改为先 `DROP INDEX` 旧键再 `ADD` 新键（删建也可合进同一条 ALTER）；软删数据清理用普通 `DELETE`。脚本停在半实施状态时（重放报 1060/1061/1091，说明上次已执行过部分语句）注意：**Flyway 每次重启都从头重放整个脚本，注释掉已执行语句是无效的**——按脚本尾部恢复注释处理：手工补完缺失 DDL，删失败行并补插一条 checksum 与 jar 一致的 `success=1` 历史记录，再重启。**手工 `DROP COLUMN` 把本地库还原成"迁移未执行"状态时，它不会带走只含该列的索引，复合索引还会退化成剩余列上的同名索引**（V78 重放撞 1061 `Duplicate key name` 就是这么来的），必须显式 `DROP INDEX` 后再重放。
6. **外键与前缀索引**：删唯一键/索引前确认它是子查询外键列的最左前缀索引，否则先 `DROP FOREIGN KEY`、键调整完再回挂（否则 1553）。
7. **验证方式**：本地用 scratch 库把 V1..V<n> 全量走**真 Flyway** 跑一遍（`mvn org.flywaydb:flyway-maven-plugin:<版本>:migrate`，插件要额外挂 `flyway-mysql` 与 `mysql-connector-j`，否则报找不到 driver / database plugin；**别用 `mysql` 客户端 source 整个目录**，V13 这类脚本会 `ALTER TABLE flyway_schema_history`、历史表不存在直接失败），至少覆盖“干净链路一次跑通 + 上次失败现场的中间态按恢复指引续跑”两种状态。**本地是 8.0.46、生产是 8.4，回放不等于等价验证**：本地通过只证明 8.0 这一档没问题，涉及 8.4 特有默认值（排序规则、`information_schema` 行为）的脚本要在头部注释写明"本地已验、生产待验"。手工用 `mysql` 客户端复测单条语句时带 `--default-character-set=utf8mb4` 并**从文件喂入**（`mysql … < probe.sql`）：Windows 客户端默认码字符集会报 Data too long，而 Git Bash 里 `mysql -e "…中文 COMMENT…"` 会把中文字面量打坏成 1064——这个 1064 曾被我误判成"MySQL 不接受该写法"。
8. **生产修复流程**：迁移失败（`Detected failed migration to version X`）→ 修复脚本后在生产执行 `DELETE FROM flyway_schema_history WHERE version='X' AND success=0`（等价 flyway repair），再重启后端让 Flyway 重放；改过的脚本若已在生产成功过，则不允许原地改，必须新增修复迁移。
9. **生成列的写法**：`GENERATED ALWAYS AS` 之前**不能**出现可空声明（`VARCHAR(64) NULL GENERATED …` 直接 1064，省略即默认 NULL），`COLLATE` 写在数据类型后面；表达式里被拼进的列必须全 `NOT NULL`，否则 `CONCAT_WS` 会跳过 NULL 参数、把不同的行拼成同一个键（V72 的键取值范围就是按这两条定的）。
10. **JSON 列改动自查两条**（V229→V230→V231 连环静默无效教训）：① `JSON_SEARCH(..., 'one', X, NULL, '$[*].prop')` 命中返回的是**键路径**（`"$[4].prop"`）不是元素路径——直接拼 `'.type'` 会得到不存在的 `"$[4].prop.type"`；元素路径用 `LEFT(路径, CHAR_LENGTH(路径) - 5)` 剥掉 `'.prop'` 尾巴。② **新增键一律 `JSON_SET`**——`JSON_REPLACE` 只替换已存在的路径，对不存在的路径静默忽略，整条 UPDATE 0 行生效且不报错、Flyway 照记 success（V230 的 `optionsLoader` 新键就是这么丢的）。写完必须 `SELECT` 回读改动后的值确认真的变了，不能以 Flyway 成功为准。

## 产品 → 项目升级口径（必填，2026-12-30 落地）

背景：产品（本仓库）功能要迁移到各项目库，而项目上客户改过大量配置（种子表数据）、甚至动过表结构。升级风险的根因是**产品资产与项目定制没有所有权边界**，本节定最小纪律与配套工具。工具分两层：**脚本管 CI 门禁**（lint + 影响清单），**系统管档案与监督**（升级治理一期已落地：「迁移档案」页 `/system/upgrade-migrations`，启动扫描器自动登记两轨迁移的分类与违规标注；二期已落地：「项目台账」页 `/system/upgrade-projects` 登记项目当前版本与偏差台账、「升级工单」页 `/system/upgrade-orders` 按版本区间从迁移档案生成核对清单、逐条签核并顺位推进状态机，验收通过回写项目版本；三期已落地：「监督看板」页 `/system/upgrade-dashboard` 实时对账 + 每日 08:00 定时/手动巡检快照、「规则维护」页 `/system/upgrade-rules` 维护检查规则启停与种子表清单，扫描器读库里的启用规则；CI 接入 `migration-lint.sh` 门禁；蓝图见 `docs/升级治理蓝图-产品到项目迁移纪律系统化.md`）；schema 自动 diff 是下一步。

### 种子表纪律（新迁移硬性要求）

- **种子表清单**在 `scripts/lib/seed-tables.sh` 维护（CI 门禁读这份脚本清单；三期起系统侧扫描器优先读库表 `sys_upgrade_seed_table`，空表/表不存在才回退 `MigrationLintRules.SEED_TABLES` 内置常量，**新增种子表两处要同步**；规则维护页可增删清单，删除走物理删除）：`sys_menu`/`sys_feature`/`sys_feature_api`/角色与授权/字典/`sys_list_config`/`sys_form_config`/工作台/`sys_system_config`/数据源/动态表/码规则/数据范围绑定/岗位模板/`sys_upgrade_rule`/`sys_upgrade_seed_table`——这些表上的行承载项目定制，客户随时可能就地改。新增种子性质的表（低代码登记类等）要同步登记进清单，两个消费方（lint 与影响清单）共用。
- 产品迁移对种子表**只许缺了才插，不许覆盖**：写法 `INSERT ... SELECT ... WHERE NOT EXISTS`（按业务唯一键判重，样板 core V193）或 `INSERT IGNORE`（按主键判重，样板 app V236）；`UPDATE`/`REPLACE INTO`/`ON DUPLICATE KEY UPDATE` 长期口径仍是禁止，**但 demo 阶段升级迁移控制尚未落地，暂不阻断**（`migration-lint.sh` 规则二已暂停，见下）；正式做项目升级前恢复禁止，届时产品配置纠正走升级人工核对清单。
- 新功能**默认关闭上线**：真页面用「菜单 `visible=1` + 功能只授平台管理员」（`visible=0` 是系统能力页这类纯授权宿主的口径，真页面要路由可达不能用）；纯能力类不配 path/component 走 `visible=0`。客户角色要开放时在「角色管理」勾页面。升级 ≠ 上线，这让"升级影响了项目"的最坏情况从"功能坏了"收窄为"功能没开"。
- 新增迁移原则上 **additive**（加表/加列/加索引）；改列/删列的破坏性迁移单独成文件、头部注释标注，升级前逐项目评估、必要时摘出分批执行。
- **门禁**：提交前 `bash scripts/migration-lint.sh <新迁移文件>`。规则：种子表 INSERT 无守卫（阻断）、种子表 UPDATE/REPLACE（**已暂停，demo 阶段不阻断**）、建表缺 COLLATE（阻断）、破坏性 DDL（提醒）。默认窗口从 V241(app)/V206(core) 起算——种子纪律落定之前的存量迁移不按门禁论（`--all` 全量扫描结果是现状报告：存量里大量种子表 UPDATE，正是这个纪律要终结的行为）。CI 已接入：`.github/workflows/ci.yml` 的 `migration-lint` job、`build-release.yml` 打包前一步、本地 `scripts/ci-check.sh migration-lint` 三步跑同一脚本。
- **规则与巡检（三期）**：`sys_upgrade_rule` 四条内置规则键（`seed.insert.guard-required` / `seed.update.forbidden` / `ddl.collate-required` / `ddl.destructive-warning`）与 `MigrationLintRules` 检查实现一一对应，页面只改启停/名称/说明/严重度/排序/备注，不可新增或改键；停用规则后扫描器**下次启动重扫迁移档案**时跳过该检查（`sys_upgrade_rule`/`sys_upgrade_seed_table` 为空或表不可用时回退内置口径，扫描器不因规则表挡启动）。监督看板实时对账（违规/破坏性迁移、启用项目版本滞后、未闭环工单滞留 >14 天为超期、有风险清单、停用规则）；巡检只落 `sys_upgrade_inspection` 快照（手动按钮 + 每日 08:00 `UpgradeInspectionJob`），不改业务数据。

### 升级前影响清单（每个项目升级必跑）

`bash scripts/upgrade-plan.sh <项目当前版本> [目标版本] [app|core]`（项目当前版本取项目库 `flyway_schema_history` 的最大 success 版本；目标版本默认本仓库该轨道最新）。输出区间内每条迁移的分类：`[SEED]` 种子补缺（守卫保证不覆盖，但项目删过/改名过的行会被重新插回，人工确认）、`[FIX]` 种子改写（逐条人工核对项目上改过的配置）、`[BREAK]` 破坏性 DDL（必要时单独摘出）、`[DDL]`/`[DML]` 一般安全。**重点核对 [SEED]/[FIX]/[BREAK] 三类。**

### 升级 SOP（顺序固定）

1. **项目库全量备份**。回滚 = 恢复备份 + 回滚代码包（Flyway 社区版没有 down，要有心理预期）。
2. `upgrade-plan.sh` 出影响清单，[SEED]/[FIX]/[BREAK] 逐条人工过；项目动过表结构的，先拿迁移涉及的表核对偏差。
3. 干净库把区间迁移回放一遍（按「迁移脚本生产兼容检查」第 7 条的真 Flyway 回放），再升级项目库。
4. 新功能默认关闭状态下升级，客户验收后再开。
5. 偏差登记：系统「项目台账 → 偏差登记」维护每个项目改过哪些表/配置/代码（`sys_upgrade_project_deviation`，升级工单核对清单时逐条对照）；可辅以 `docs/upgrades/<项目名>.md` 手工台账。台账会漏记，但比没有强；schema 自动 diff 工具落地后可以补上"没记到的偏差"。

### 边界（第一版明确不做）

- **配置数据自动合并**永远不做——合并决策永远人工，工具只负责把冲突摆出来。
- 不做项目库直连探测、自动升级执行器——第一版只做"人拿着报告做决定"。
- 若项目 fork 过前后端源码（而非只改配置与数据），升级问题升格为 fork 合并，另行走收编扩展点或强制跟版的策略，本节口径不适用。

## 底座边界（Cornerstone 阶段二B 起为物理 Maven 隔离，详见 `docs/底座分离与Cornerstone重构计划.md`）

- 底座包 = `com.cornerstone.core.` 下的 `auth` / `system` / `common` / `config` / `tenant`（机构=多租户概念，阶段二A已从 organization 迁回）/ `audit`，业务包 = `com.cornerstone.module.organization`（校区/教室/学期/时间段）/ `com.cornerstone.module.education`（教师/学员/班级/排课等）。判定标准：**换一个行业后这段代码还有没有用**，没用就不许进底座。
- 边界现在有两层保护：Maven 依赖方向（`cornerstone-core` 的 pom 不声明任何 `module-*` 依赖，写错直接编译不过）+ ArchUnit 规则（底座包不得依赖 `organization..` / `education..`，Institution 豁免已随机构迁回移除）。
- **底座不得带行业词汇**：报错文案、`@Schema(example=...)`、随 jar 发布的基线种子都不许出现教培名词（校区/班级/学员/课次…）。字段中文名走 SPI：接口 `ExternalIdFieldLabelContributor` 定义在底座 `common/web`，各业务模块在自己的 `config` 包里注册（`OrganizationExternalIdLabels` / `EducationExternalIdLabels`），启动期由 `ExternalIdLabelRegistry` 合并；底座词表只剩机构/角色/菜单三条。模块没装配时该字段名的报错回落成原始英文名（守护：`ExternalIdVocabularyGuardTest`，它同时扫底座 class 常量池与 `classpath*:cornerstone/**/*.sql`）。
- 底座确需感知业务数据时（如注销账号清理学员关联、判定登录令牌属于哪个端），用**事件**（底座发 `UserAccountDeregisteredEvent`，业务模块 `@EventListener` 监听）或 **SPI 接口**（接口定义在底座如 `PortalResolver`，实现放业务模块；单实现经 `ObjectProvider` 可选注入，多实现（如各端判定）注入 `List<T>` 按装配顺序取第一个非空结果，全都不适用时底座落回默认值），不要在底座里直接 import 业务 mapper。**业务属性往底座表加列不算解耦**（"用户默认校区"曾挂底座用户表，后随功能下线整列删除）。
- **底座不得按接口路径/字段值硬编码业务语义**：如审计的操作类型，改成由业务控制器自己标 `@OperateLog(actionType = ActionType.LOGIN)`，`OperateLogAspect` 只认注解，不再写死 `/api/auth/wechat/login` 这类业务路径。行业专属枚举（`Portal` 之类只服务某个业务端的枚举）不进底座，直接删；底座只留通用默认。
- 新的小程序/行业专属服务放业务包（参照 `MiniappServiceImpl` 已迁至 `education.service`），`auth` 只留通用登录态。
- **底座自带的通用能力接口**（换行业照样要用的一律进 `core`，不再放业务模块）：`/api/system/user-import` 三条——`GET /template` 下载 xlsx 模板、`POST /preview` 逐行校验不落库、`POST /commit` 整批新建登录账号，实现 `com.cornerstone.core.auth.service.impl.UserAccountImportServiceImpl` + `SystemUserImportController`，权限串 `system:user:manage`（与 `SystemUserController` 全部方法同码）。三条约定别改回去：模板列是 `@ExcelProperty(index=n)` 按位置解析（客户改表头不影响），数据必须在第一个工作表，单次上限 500 行；**归属机构只取 `AuthContext.requireUser().orgId()`，模板没有机构列、接口也不收 `institutionId`**——批量入口一旦允许指定机构，等于允许往别人机构里整批写账号；**初始口令必填**，不许复用 `SystemUserServiceImpl#initialPassword` 那个公共兜底口令（单个建号是便利，批量等于给一整批人发同一个号且全程无提示）。登录账号是全系统唯一键，所以同号分两种结论要分开报：本机构已有→跳过新建（`notice`）、他机构占用→报错换号，合成一句"已存在"会让操作员以为账号在自己名下。
- **列表按钮走配置不走硬编码**：按钮定义在 `sys_list_config.actions_json`（`action`/`label`/`position`/`buttonType`/`featureKey`），前端 `ConfigurableList` 按 `auth.hasFeature(featureKey)` 显隐，留空=公开按钮；`permission` 只兜底迁移期存量（启动任务会改写，人工别再用）。常规动作由 `actions_json[].actionType` 选择引擎内置实现（`create`/`edit`/`delete`/`batch-delete`/`toggle-status`/`form`/`download`/`request`），**只有 `custom` 动作才注册到页面的 `CrudPageOptions.extraActions`**。`custom` 动作的 `action` 串必须与 `extraActions` 的键一字不差，对不上就是点了没反应（配置里 `action` 写错没有任何校验能发现）。改按钮优先只改配置迁移（整值覆盖 `actions_json`，`NULL`=未配置→回退 `#actions` 插槽模式，`[]`=明确无按钮）；确实装不下才在 `extraActions` 补 handler，参照用户管理页的 `user-import`。下载/导出用 `actionType=download`（Blob 另存为），一次性接口操作（清理、同步、归档）用 `actionType=request`（确认→调接口→提示→刷新），两者都支持 `submit.api` 的 `{id}`/`{字段名}` 占位。**`featureKey` 保存时后端校验必须属于该页面且启用**（`ListConfigServiceImpl`），不要为了省事把别的页面的功能键填进来。
- **多选与批量删除按资源开关（2026-12-05）**：`page_json.selectable=true` 才渲染表格左侧勾选框（列表配置「页面与弹窗」开关，默认关；未开启的资源行为不变）；删除动作是 `actions_json` 里 `actionType=batch-delete` 的工具栏按钮，权限码沿用该资源的写权限，不新增权限码。页面提供 `crud.batchDeleteApi` 时走一次请求：后端约定 `POST /{base}/batch-delete`，请求体 `{"ids":[...]}`（雪花 id 可传字符串，单次 ≤200），服务层在一个事务内逐条复用单删守卫，**全有或全无**——任一记录不存在/被引用/禁删/越权即整批 400，什么都不删。未提供 `batchDeleteApi` 的资源，引擎回退为按 `rowKey` 逐条调页面已有的 `deleteApi`，逐条回报「成功 X 条，失败 Y 条：名称：原因」，不打印雪花 id。勾选可用条件优先级：宿主 `crud.rowSelectable` > 仍留在**行内**的单删动作 `visible/disabled` > 全部可勾。**可编辑但不可删的行必须保持可勾**（如系统内置参数）：删除前由 `actionExtras.batchDelete.disabled` 过滤，确认框只算可删条数并提示跳过数，绝不把禁删 id 发给后端（批量端点全有或全无，混入一条即整批 400；toolbar 的普通 `delete` 动作同样把 `actionExtras.delete.disabled` 作为发请求前的预过滤守卫）。翻页/查询/刷新一律清空勾选，不提供「按当前筛选全删」。**只读资源（操作日志等）不要打开该开关**；用户、角色、注册凭证、文件、公告因工具栏编辑/删除/启停需要勾选，已打开。当前已接真批量端点：学员、教师、课程、班型、收费项、教室、校区、学期、系统参数。**工具栏动作的勾选数量与新增预填（2026-12-11）**：`actions_json` 支持 `selectionMode`（`single`=恰好勾选 1 行，0 行/多行提示并置灰）与 `seedFromSelection`（仅 `create`，写成「表单字段:勾选行字段」，配了即要求 1 行，`null`/空串不预填）；内置 `create`/`delete`/`batch-delete` 均识别，`edit` 本身单条不必配。组织架构的「新增下级」（seed `parentId←id`、`orgType←orgType`）与「删除」（`single`）即此口径。
- **树表模式（2026-12-11）**：`page_json.tree=true` 让 `ConfigurableList` 用 `el-table` 的树形渲染（`childrenField` 缺省 `children`、`defaultExpandAll` 缺省 `true`），接口须直接返回嵌套数组或带 `id/parentId` 的**平铺数组**，且保存时校验必须同时 `paged=false`；**平铺组树（2026-12-27）**：行上没有 `children` 数组时前端自动按 `id/parentId` 引用挂成嵌套结构（父节点被过滤掉时提升为根，行序保持后端排序），这让树表页可以直接切通用列表全量端点——组织架构已切（V191/教培 V224），旧嵌套树表端点（部门管理 `/organizations/departments/tree`）不受影响；树表下不渲染分页器与排序箭头（行序即层级），保留原生复选框与行点击单选，但父子勾选**互不联动**（`tree-props.checkStrictly=true`，勾父级不连带子树，否则「恰好一条」选不中非叶子行）；整格点击勾选、Shift 连选、「撤销替换勾选」不可用——树表行数与顶层数组不等，按下标映射会错位，展开箭头也已从行点击忽略名单里排除。列表配置编辑器「页面设置」有对应开关。组织架构（`system-organizations`，菜单 29）是首个消费方；部门管理（`system-departments`，菜单 30，教培 V178 / core V166）随后迁入，因「左侧组织树选范围 + 跨组织跳转」装不进列表配置，改用宿主页模板 `org-tree-list`（`views/system/DepartmentManagementPage.vue`）：左侧组织树是范围选择器，右侧仍是同一套 `ConfigurableCrudPage` 树表，列/按钮/弹窗/payload 全在配置里，宿主只补两个自定义字段控件与 `fixedParams`。**按组织隔离的树表页优先复用这个模板**，不要再写手写页。
- **常用操作上移工具栏（2026-12-05 初定，2026-12-06 扩为全站设计口径）**：**凡是「选中一行再操作」的动作，优先放按钮行，尽量不要散进表格操作列**——这是全站默认，不是某一页的偏好，设计新页面时先按这条摆。配置化列表：编辑/删除/启停优先配 `position=toolbar`，只作用于勾选行——编辑要求恰好勾选 1 行（未选/多选置灰）；**置灰提示统一走 `DisabledActionTip`：悬停停留约 1.5 秒才浮出原因，点击置灰按钮立即弹一条提示**，不再"鼠标放上去就弹"；启停在工具栏渲染成「启用/停用」下拉（`toggleStatusApi(row, targetStatus)`，已是目标状态的行跳过）；toolbar 的 delete 与 batch-delete 共用批量通道。**手写表格/树表同样照此办理**：用 `row-key + highlight-current-row + :current-row-key` 保留当前行，工具栏的「新增下级/编辑/删除」只作用于当前行，未选中时置灰并用 `DisabledActionTip` 说明「先在表格里选中一行」（悬停延迟 + 点击提示，不鼠标划过就弹；组织架构 2026-12-11 已迁树表低代码，改走 `page_json.selectable=true` 的勾选行语义；部门管理 2026-12-13 迁到 `org-tree-list` 模板，同样是勾选行 + 工具栏动作），表格不再渲染行内操作列。行内只留与当前行强相关的业务动作（带上下文钻取的「这一行的下一步」，如学员行「在班」、完成度行「去补排」），仍按「最多平铺 3 个 + 更多」收纳，操作列会随行内动作减少自动收缩。宿主自定义的批量动作（公告删除、凭证停用等 `custom` 动作）用 `ConfigurableCrudPage/actions.ts` 的 `runSelectedRows`，复用同一套过滤 → 一次确认 → 逐条调用 → 成功/失败汇总 → 清勾选流程；可用性规则（仅草稿可删、已绑定文件不可删）同时配到 `crud.rowSelectable` 与 `eligible`，前者挡勾选、后者兜异常数据。
- **命名边界（阶段四定稿，改名字时照这张表判断，别顺手连数据库名一起改）**：
  - 属于底座身份 → 用 `cornerstone`：Java 包根 `com.cornerstone.*`、Maven groupId、Spring 配置前缀 `cornerstone.*`、Redis key 前缀 `cornerstone:`、前端 npm scope `@cornerstone/*`、浏览器 storage key `cornerstone.auth.session` / `cornerstone-nav-mode` / `cornerstone-menu-preferences` / `cornerstone-theme`（全站外观档：明亮 / 夜晚 / 跟随系统，状态源是 core 的 `composables/use-theme.ts` 模块级单例，登录页与外壳共用一份、切档内外联动；旧键 `cornerstone-login-theme` 只读一次做迁移，不再写入）、小程序 `cornerstone.mini.auth.session`、Hikari 池名 `cornerstone-*-pool`。
  - 属于本项目部署/业务标识 → **保持 `jiaopei` / `jp_`**：库名 `jiaopei_platform` 与日志库 `jiaopei_log`、MySQL 账号、业务表前缀 `jp_`（**底座表已在阶段五-0b 统一改 `sys_`**，见「模块划分与持久化」的 Flyway 条目；索引/外键/检查约束名 `uk_jp_*`/`fk_jp_*`/`chk_jp_*` 保持原样，不随表改名）、artifactId 与 jar 名 `jiaopei-platform-backend`、`spring.application.name`、容器名 `jiaopei-prod-*`、镜像名、宿主机目录 `/mnt/software/jiaopei`。改这些要生产数据迁移，不属于改名范围。
  - 环境变量名一律中性、不带前缀：`AUTH_JWT_SECRET`、`DATA_ENCRYPT_KEY`、`DB_*`、`REDIS_*`、`MODULE_*_ENABLED`（yml 里显式占位符，改配置前缀不影响它们，生产 prod.env 不用跟着改）。
  - **切 `cornerstone:` Redis 前缀需要 FLUSHDB**：旧 `jiaopei:*` 会话键不再被读取，留着只会让人误判会话仍有效。该次发布等同全员重新登录，安排停机窗口（前端 storage key 同批切换，表现也是"掉线一次"）。

## 安全与数据一致性约定（必填）

以下为审查发现的高频问题固化的硬约定：

1. **租户隔离**：客户端传入的 `institutionId`/`campusId` 只是筛选条件，服务端必须与当前登录用户所属机构比对（`AuthContext.requireUser()`），不允许拿任意入参直查他机构数据。参照 `SystemInstitutionController` 的正确写法。**整批写入口（批量导入一类）干脆不接受机构参数**，只认登录态所在机构——少一个参数就少一条绕过比对的通道，参照 `SystemUserImportController`（见「底座边界」）。
2. **权限回收即时生效**：修改角色权限、用户角色、菜单授权后必须让受影响用户下线——**底座已经兜住这三条路径**（阶段五-1e）：`SystemRoleServiceImpl.updateRole` 与 `SystemMenuServiceImpl.updateRoleMenus` 调 `AuthApplicationService.invalidateUserSessionsByRole(roleId)`（按 `sys_user_role_rel` 反查持有用户），`SystemUserServiceImpl.updateRoles` 调 `invalidateUserSessions(userId)`。业务模块新增"改授权"的接口时仍要自己调对应那个方法，权限快照写进 JWT，不清会话则 12 小时内旧权限继续可用。**例外：只调整角色数据范围（`dataScopes`）不踢会话**——范围由 `OrgScopeGuard`/`DepartmentScopeGuard`/`CampusScopeGuard` 在查询侧按库实时收窄，`SystemMenuServiceImpl#updateRoleAuthorization` 只在页面授权（`finalMenuIds`）真的变了时才调 `invalidateUserSessionsByRole`。两条约束：**改菜单节点自身权限码（`updateMenu`/`deleteMenu`）底座没覆盖**（两跳反查，见 `docs/底座下游接入说明.md` 第 6 节 15 条）；`SystemMenuServiceImpl` 注 `AuthApplicationService` 必须走 `ObjectProvider`——`AuthApplicationServiceImpl → UserAccessTokenService → SystemMenuService` 已成环，构造注入会让容器启动失败。
3. **逻辑删除与唯一索引**：配合 `@TableLogic` 的唯一索引必须包含 `deleted` 列（如 `uk(code, deleted)`），否则“删除后重建同名记录”必撞键（V18 已为 `sys_menu` 擦过一次）。但 `(业务键, deleted)` 唯一键下 `deleted` 是 0/1 二值，**每个键只容得下一条软删墓碑**——“删除→重建同键→再删”第二次必撞唯一键。因此**管理端显式删除且重建同键属正常工作流的表**（系统参数、字典类型/条目、数据源、列表配置、菜单），删除一律走 mapper 上的 `physicalDeleteById`（`@Delete` 原生 SQL）物理删除，先例见 `SystemRoleMenuMapper.physicalDeleteByRoleId`；审计由操作日志承担，不留墓碑。新增带唯一键 + 删除入口的表照此办理，不要新写 `deleteById` 逻辑删除。**同一批软删行还会占住外键**：子表逻辑删除后行仍在，父表物理删除被 1451 拒（`jp_time_slot` ↔ `schedule_lesson` 就是这条），所以判"能不能删"的计数**不许带 `deleted = 0`**（`TimeSlotMapper.countLessonRefs`），被引用的父行只能停用或先清墓碑。节次侧的处置是：`TimeSlotServiceImpl#deleteTimeSlot` 在拒绝消息里给出引用总数与其中已删除的数量，`GET|DELETE /api/education/time-slot-lessons` 负责"列出引用（含墓碑）"与"只清 `deleted=1` 的课次连同其考勤与教师关系"（`TimeSlotLessonRefServiceImpl`：删课次的语句写死 `AND deleted = 1`，被未删除补课课次引用的跳过）。新增同类"父行有删除入口、子行是软删"的表照此办理——消息要说清是谁在挡，并给一条只碰墓碑的清理路径，不要只回一句"已被引用，请改为停用"。（守卫列配方与四类判定见本节末尾「逻辑删除唯一键收口」。）
4. **先查后插必须有兜底**：冲突校验（排课撞教师/教室/班级、绑定唯一性）selectCount 后 insert 存在并发竞态，必须配数据库唯一约束或显式锁；多表写操作必须 `@Transactional`，注意同类内自调用事务不生效。
5. **MyBatis-Plus 置空字段**：`updateById` 默认忽略 null，想把字段设为 NULL 必须用 `UpdateWrapper.set(col, null)` 或字段加 `@TableField(updateStrategy = FieldStrategy.ALWAYS)`。
6. **缓存现状**：项目**未启用** `@EnableCaching`，`@Cacheable`/`@CacheEvict` 目前是空注解。启用缓存前先补配置并验证序列化；不要依赖注解暗示“已有缓存”。
7. **敏感字段**：手机号等敏感数据出入参遵循 `docs/操作留痕与敏感数据说明.md` 的脱敏/加密链路（`SensitiveCipher`），新增明文外泄即视为缺陷。
8. **底座的机构/账号/角色三处接口不分机构范围，所以"机构侧预设角色"只能给业务页面**（V74 的 `INSTITUTION_ADMIN`，id 110，显示名「机构运营」）：`InstitutionServiceImpl#listInstitutions` 返回全库机构、`tenant:write` 还带无平台侧限制的建机构 POST；`SystemUserServiceImpl#pageUsers` 不加机构条件、`createUser` 只校验"机构存在"（能把账号建进别人机构）；`SystemRoleServiceImpl#updateRole` 按 id 改任意角色（含 `PLATFORM_ADMIN`），而 `sys_role` 本就没有机构列。**结论：在给这三条链路补上 `AuthContext` 机构比对（与上面第 1 条同口径，另批）之前，不许给任何非平台角色勾 1「系统设置」目录、2 用户管理、3 角色管理、29 组织架构、30 部门管理**——勾上即跨机构读写。放开时同步在 V74 尾注的号段（7101~7106）补授权行。
9. **注销账号是物理删，且"先清谁"是硬顺序**：入口 `SystemUserServiceImpl#deregisterUser`（`DELETE /api/system/users/{id}`，权限沿用 `system:user:manage`、不新增权限码；列表按钮走配置，双轨种子教培 `V94` + core `V112` 的 `user-deregister`）。**四道守卫**：不能注销自己、只能注销本机构（持 `PLATFORM_ADMIN` 者豁免，与第 1 条同口径）、**必须先停用再注销**、不能注销最后一个可用的平台管理员。为什么物理删：`uk_jp_user_username(username, deleted)` 含 `deleted`，软删行会永久占住这个账号名（同第 3 条）。执行顺序固定为**失效会话 → 清引用行 → 删账号**，令牌先清是因为账号行没了以后残留 JWT 里的权限快照没人能复核。**指向 `sys_user_account` 的外键共四张表**（拿 `information_schema.KEY_COLUMN_USAGE WHERE REFERENCED_TABLE_NAME='sys_user_account'` 复核，别信这份清单的时效性）：`sys_user_role_rel`、`sys_auth_invitation`、`sys_user_identity` 由底座自己清（身份表由 `UserIdentityServiceImpl` 自己监听事件，V120 起取代 `jp_wechat_binding`）；`jp_user_student_rel`（education）由 `UserAccountDeregisteredEvent` 的监听器清，与底座同事务、任一失败整体回滚。**新增任何指向账号的表必须同批在对应侧补一条 `physicalDeleteByUserId`**，漏了的症状不是静默失败而是注销直接报 1451——`sys_auth_invitation` 与 `jp_user_student_rel` 就是首批漏掉的：自助注册的账号不一定有这两类行，所以自助注销这条路从来没暴露过，PC 代注销一上就撞。业务档案（教师/学员）走**解除归属**（`releaseOwnerByUserId`）不是删除，历史课次与考勤要留得住。小程序自助注销与管理端代注销**共用同一个监听器**，业务侧清理只维护一份；前端对"启用中"只给提示不做置灰，权威校验在后端。

### 逻辑删除唯一键收口：先分类，再选守卫列或物理删除

第 3 条给了两条路，动手前先按「这张表删了之后还要不要被看见/引用」分类，不要一律改物理删除：

| 类型 | 特征 | 处置 |
| --- | --- | --- |
| A | 删除入口本来就是物理删（mapper 上有 `physicalDeleteById`） | 不动 |
| B | 唯一键已含 `deleted`，只容一条墓碑 | 删除改物理删（第 3 条） |
| C | 唯一键不含 `deleted`，删除走 `@TableLogic`，业务上需要删后重建同键 | 守卫列配方 |
| D | 唯一键不含 `deleted`，但表根本没有删除入口 | 不动，等真加删除入口再收口 |

C 类不能直接改物理删除：被外键引用的表，软删子行仍占着外键（1451），只能留墓碑。

守卫列配方（先例 `V72`、`V103`~`V106`、`V108`）：

```sql
ALTER TABLE `jp_xxx`
    ADD COLUMN `xxx_code_guard` VARCHAR(96) COLLATE utf8mb4_unicode_ci
        GENERATED ALWAYS AS (
            CASE WHEN `deleted` = 0 THEN CONCAT_WS('#', `scope_id`, `xxx_code`) END
        ) STORED COMMENT 'xxx编码防重键(未删除时取 范围ID#编码,软删墓碑为 NULL)',
    ADD KEY `idx_jp_xxx_code` (`scope_id`, `xxx_code`),
    ADD UNIQUE KEY `uk_jp_xxx_code_guard` (`xxx_code_guard`);

ALTER TABLE `jp_xxx` DROP INDEX `uk_jp_xxx_code`;
```

要点：

- 墓碑取 `NULL`，`NULL` 不参与唯一比对 → 可容纳任意多条墓碑，「删→重建同键→再删」不会像 `(业务键, deleted)` 那样第二次撞键。
- 业务键可空时（手机号一类）表达式必须写 `CASE WHEN deleted = 0 AND phone IS NOT NULL THEN ... END`，保住「多条空值可共存」的原语义。
- 先建新键再删旧键；新复合普通索引要能顺带承担旧唯一键原本兼任的外键最左前缀，否则 `DROP` 报 1553（例：`jp_teacher_institution` 靠 `uk_jp_teacher_code` 的最左前缀）。
- 守卫列长度按 `范围ID + '#' + 业务键` 估算：ID 最长 20 位，编码用 96、名称用 160 足够。
- `deleted` 目前全库 `NOT NULL`，表达式按 `deleted = 0` 写；将来若出现可空 `deleted`，改成 `deleted IS NOT TRUE`。
- 应用层预检（MyBatis-Plus 自动补 `deleted = 0`）与守卫键口径就此一致；`DuplicateKeyException` 仍要保留兜并发，日志打印原始约束名，用户提示按命中约束区分字段。
- **财务凭证类流水（收款单号等）即使唯一键已含 `deleted`（按上表是 B 类）也不要改物理删——墓碑要留痕**。换成守卫列即可；同时把编号生成改成「连墓碑取当天最大序号 + 1」，删掉的号不回收，否则「删除 → 再登记」会把同一个号发给两张单据（先例 `V108` / `FeePaymentMapper#maxPaymentNoSequence`）。父行（台账 / 台账明细）物理删除前只清墓碑（`AND deleted = 1`），活行仍由计数拦截。
- 生成列不能显式插入（`CREATE TABLE LIKE` 复制后 `INSERT ... SELECT *` 会报 3105）；已应用过的迁移禁止再改，补丁另起新版本号。
- **档案归属账号（`user_id` 全表唯一键）在逻辑删除时必须同一条语句解绑**：`jp_student` 与 `jp_teacher` 统一用 `softDeleteAndUnlink`（`UPDATE ... SET user_id = NULL, deleted = 1 WHERE id = ? AND deleted = 0`）。唯一键不含 `deleted`，墓碑若留着 `user_id`，这个账号就被一条看不见的档案永久占住，再建档案/再绑定会撞 1062。账号注销走 `releaseOwnerByUserId`，同一口径。存量墓碑由 V107 统一清空 `user_id`；新增任何"档案表 + 归属账号唯一键"的组合照此办理，不要只写 `deleteById`。

## 大 ID 跨端精度规范

雪花 ID 为 19 位 `Long`，超出 JS `Number.MAX_SAFE_INTEGER`，跨端处理机制：

- **后端入参：逐字段注解，不是全局注册**。`FlexibleLongIdDeserializer` 必须显式挂在每个接收 id 的字段上：单值用 `@JsonDeserialize(using = FlexibleLongIdDeserializer.class)`，`List<Long>` 用 `@JsonDeserialize(contentUsing = FlexibleLongIdDeserializer.class)`。它同时接受数字、纯数字字符串和业务 id 字符串（非纯数字、以数字结尾，由 `ExternalIdParser` 解析尾部数字）。新增/修改 `*Request` DTO（含其中的嵌套记录，如排课的 `ScheduleSlotCell`）时**必须补注解**——漏了不会立刻报错，只是退回 Jackson 默认的隐式字符串转数字（能跑但契约不显式，且不认业务编码），所以按下面的自查命令复核。解析失败的中文报错用字段名查词表，词表按归属分（底座三条 + 各模块 `ExternalIdFieldLabelContributor` 登记，见「底座边界」），新模块的字段名去自己模块注册，别往底座加。
- **前端请求侧：id 一律按字符串透传，禁止 `Number()` / `parseInt()`**。截断发生在浏览器内存里、请求发出之前，后端收不到原始值也还原不了；这不是前端替后端兜底，而是唯一能防住的位置。接口层已把 16 位以上的 `id/*Id/*Ids/*By` 归一成字符串，直接下发即可；拼参时用 `String(...)`，不要为了"类型对齐"转成 number。曾出过的事故：菜单新建/编辑把 `parentId` 写成 `Number(payload.parentId)`，种子数据菜单 id 是个位数所以开发环境正常，生产雪花 id 一选父节点就报「菜单不存在」。
- **响应出参**：后端仍按 JSON 数字输出 `Long`；`frontend/packages/core/src/api/http.ts` 与 `miniapp/src/utils/request.ts` 在 `transformResponse` 里用**字段名模式**兜底——匹配 `id`、`*Id`、`*Ids`、`*By` 且值为 16 位以上数字的，转成字符串再 `JSON.parse`。
- **结论：不需要维护字段白名单**（旧 `LARGE_ID_FIELDS` 白名单机制已废弃，文档旧描述作废）。新增雪花 ID 字段按 `xxxId`/`xxxIds`/`xxBy` 命名即被自动覆盖。
- **剩余边界**：若出现**不按 Id/By 命名**的 16+ 位 Long 响应字段（或嵌套在自由 JSON 字符串里的 id），会被静默截断精度。更彻底的替代方案是后端 Jackson 全局 `Long → ToStringSerializer`（响应统一输出字符串），但那会改变所有接口响应形态、前端两端要一起回归，仅在边界字段真的出现时再评估。
- 已排查现状：全仓库非 id 语义的 `Long` 字段均为计数/分页/时长（`count`/`total`/`page`/`durationMs` 等小数值），当前机制全覆盖，无未适配字段。
- **小号 id 不会被转字符串，所以前端接收 id 的 prop 类型是 `string | number`**：种子数据里机构/校区的 id 是个位数（`1`），不满足"16 位以上"这条判定，运行期就是 `Number`；同一字段换到生产（雪花）又变回 `String`。因此组件 prop 要声明联合类型（`module-education` 的 `ClassScopeValue = string | number | null | undefined`）、拼请求参数时 `String(...)`；`el-select` 的 `:value` 也要写成 `String(item.id)`，否则 `v-model` 拿数字 `1` 去比字符串 `"1"` 匹配不上，下拉显示成裸数字。
- 自查方式：
  - 响应侧：改相关字段后看真实响应——字段值应为字符串形式，且前端显示 id 与数据库一致。
  - 入参侧：`grep -rnE "\b(Long|List<Long>|Set<Long>) [a-zA-Z]" --include=*Request.java backend/*/src/main/java`，每个命中字段的上方都必须有 `@JsonDeserialize`（`List/Set` 用 `contentUsing`）。请求里的嵌套记录（`ScheduleSlotCell`、`SchedulePlanOccurrence`）不叫 `*Request`，改到它们时同样按这条查；`View`/`Response` 是出参，不需要。
  - 前端侧：`grep -rnE "Number\(|parseInt\(" --include=*.ts --include=*.vue frontend/packages frontend/src miniapp/src`，命中的变量若是 id 就是缺陷（年/月/宽高/排序号等非 id 数值不算）。

## Service 接口签名变更规范

修改 Service 接口方法签名后必须同步所有调用方，否则测试编译失败：Controller 注入调用处、测试里的 `given(...willReturn)` mock 与 `verify(...)`、跨模块的 Service 内部调用。验证用 `mvn -q test`（不是只 `mvn compile`）；`*ApiCompatibilityWebTest` 会显式 verify 各 Service 方法签名，是签名变更的安全网，改了签名必须同步改。

## 学期（term）必填关系

后端设计上学期是**可选维度**，前端不要误强制：

- 班级 `jp_class.term_id`：可为 NULL，创建班级学期可选。
- 报名/入班 `jp_class_student`：完全不涉及学期。
- 排课 `jp_schedule_lesson.term_id`：`NOT NULL`，唯一强制学期的实体。

前端范围栏的学期选择器是**筛选条件**，不应作为报名/入班前置校验；只有 `ScheduleAttendanceView.vue` 的排课弹窗校验学期是对的。

## 报名并入名册（必填，V109）

**不存在独立的报名实体。** V109 起 `jp_enrollment` 已删除，报名就是「分班与名册」（`jp_class_student`）里的一行：班级必填、入班日期即报名日期、`channel` 记来源渠道（字典 `enrollment_channel`，选填）、`remark` 记备注。原报名页 `/enrollments`、报名编号（ENR 编号规则）、报名状态（`submitted/confirmed/cancelled`，无流转接口）全部下线且**不要恢复**——它们只是同一件事的第二份台账，所有下游（收费/考勤/排课/公告/小程序）本来就只读名册。

落地要点：

- **一个入口**：`POST /api/education/class-students` 是唯一的报名/入班写入口；`ClassStudentServiceImpl#createClassStudent` 承担唯一性、容量与 `current_students` 重算。不要新增第二条"报名"链路，也不要再拆回两张表。
- **退班仍是物理删除**（`ClassStudentMapper#deletePhysicallyById`）：名册行消失，渠道与日期记录随之消失。这是合并后的既定语义，不保留"退过班的人"的台账痕迹；需要历史请另做独立报表，不要把删除改回软删（`uk_jp_class_student` 不含 `deleted`，改软删会让同班重入撞键）。
- **渠道只存字典值**：写入前经 `DictValueValidator` 按 `enrollment_channel` 校验，空值落 NULL；前端用 `DictSelect type-code="enrollment_channel"`。
- **不要给学员档案加报名字段**：学员是机构级档案，报名/在班关系全在名册行上。

## 学员档案不持有校区（必填，V89）

`jp_student.campus_id` 已删除，档案是**机构级**的，校区一律由班级推导（`jp_class_student.class_id` → `jp_class.campus_id`）。理由：一个学员可报多个班、班可分属不同校区，档案上的单值列把 1:N 压成 1:1，跨校区就读表达不了；而且改档案列不回写历史班级，"当时在哪个校区上的课"会变得不可追溯。落地要点：

- **不要再往学员侧加 `campusId`**：DTO（`StudentCreateRequest`/`StudentUpdateRequest`/`StudentPageQuery`）、`GET /education/students`、`/students/page`、`/students/options`、`StudentEntity` 都不接受也不返回它。
- **原先两处跨校区硬校验已解除**（原报名 `EnrollmentServiceImpl#createEnrollment`（V109 已删）、入班 `ClassStudentServiceImpl` 的"学员校区与班级校区不一致"）。它们挡的是自己造出来的矛盾——档案列可以随便改，班级才是事实源。将来若再加校验，校验的两端必须都是班级侧。
- **前端"按校区看学员"只有一条正解**：`/class-roster`（走 `class-students` 的班级联表，`campusId` 收窄的是**班级**不是学员）。`StudentSelect.vue` 因此没有 `campusId` prop；`/students` 页筛选栏只剩学号/姓名，弹窗表单无校区项。工作台「学员数量」是全机构口径，标签已写明（全机构）。
- 小程序自助建档本来就没写这一列（3583 条里 3 条 NULL 就是它建的，功能全程正常），`miniapp` 侧无需改动。

## 班级主讲教师口径（必填，死循环回归事故固化）

`jp_class_teacher`（`is_primary=1` 且 `teacher_role=lead`）是主讲的**唯一事实源**，`jp_class.teacher_id` 只是它回写出来的展示/责任列（`ClassChangeNoticeServiceImpl#hasPrimaryTeacher` 与班级页都先看关系、再兜主档列）。因此：

- 写主讲只有一条路：`ClassTeacherService#assignPrimaryTeacher(institutionId, classId, teacherId)`——创建/更新班级主档（`TeachingClassServiceImpl`）与「设为主讲」按钮都走它。**不要在班级主档的写入路径上直接 `setTeacherId` 落库**，那会造出"主档有人、关系表没人"的班级，详情页立刻报"班级未设置主讲教师"，而编辑弹窗又被拒改主讲，形成死循环（2026-09-25 修掉的回归；`docs/archive/班级正式维护与课次执行变更首批范围.md` 第 107/161 行早就要求"同一页面完成主讲调整"）。
- `teacherId` 传 `null` = **撤销主讲**：降级该班全部主讲关系并把主档列置 NULL。`updateById` 会忽略 null，清空必须走 `LambdaUpdateWrapper.set(...)`。撤销是用户明示意图，**不自动补位**（只重新出 `missing_primary_teacher` 通知）；删除主讲关系才走自动补位。
- 自动新建的主讲关系**不写 `joined_at`**（留 NULL）：`uk_jp_class_teacher_period(class_id, teacher_id, teacher_role, joined_at)` 含该列，填当天日期会在"同班同人同日同角色"上撞键。

## 排课的提示与冲突分层、课时目标口径（必填）

自动排工的前置能力（V75~V77）。判据只有一条：**会不会算出错数据**。会让课表出现同一格子两节课、或把资源排进别人机构的，是冲突（`conflict=true`，硬拦）；只是"这样排不太合适"的，是提示（`notices`，只摆出来不拦保存）。

- **硬拦**：班级/教室/教师同时段占用、命中启用中的禁排规则（`jp_schedule_rule.target_type` = class/teacher/**classroom**，教室经所属校区认机构，`ScheduleRuleServiceImpl`）。
- **只提示**：教师超 `max_weekly_lessons`/`max_daily_lessons`、学员在同日期同时段别的班也有课、课次落在 `jp_school_calendar_day` 停排日。这三条都是"人比机器更懂"的判断，硬拦会把可用配置判死。
- **停排日表 `campus_id=0` 表示全校区，不用 NULL**：NULL 在唯一键里互不相等，"全校区"能重复插 N 行。因此该列 `NOT NULL DEFAULT 0`，读取一律 `campus_id IN (0, 本校区)`，也**不能**给它建校区外键（0 那行指不到任何校区）。删除走 `deletePhysicallyById`（软删墓碑会占住 `(institution_id, campus_id, day_date, deleted)` 唯一键，见「安全与数据一致性约定」第 3 条）。
- **课时目标 NULL=未设定，不用 0**：与 `capacity_limit` 的"0=不限"故意不同——"每周应上 0 节"是非法值。业务侧一律判 `值 != null && 值 > 0`（`weekly_lessons`、`max_weekly_lessons`、`max_daily_lessons` 三列同口径），前端表单留空即取消，实体上必须配 `@TableField(updateStrategy = FieldStrategy.ALWAYS)`，否则 `updateById` 把 null 忽略掉、根本清空不了。（"会被读成这周不该排课"是错的表述，2026-09-27 核对：读取侧的 `> 0` 判定使 0 与 NULL 行为完全一致，不用 0 的理由是它是非法值、会误导下一个读代码的人。）
- **录入口径与换算结果分列存**（V79）：`weekly_lessons` 永远是**换算后的每周节数**、也是完成度分母与补排输入的唯一来源；`weekly_lessons_mode`（weekly/monthly）与 `weekly_lessons_input`（录制原值）只是"操作员当初填了什么"，供编辑弹窗回显。**不要把 mode 做成 weekly/monthly/total 三选一**——总课时与周目标是两个独立维度（一个月 8 节的班照样有每周节奏），做成互斥会让填了总课时的班丢掉周分母。换算只在写入时做一次（`LessonTargetConverter.toWeekly`，式子 `每月 × 12 ÷ 52` 四舍五入，52 用整数常量以便操作员拿计算器复验），读取侧一律不重算。前端 `LessonTargetFields.vue` 里镜像了同一个式子做即时回显——**改式子必须两边一起改**，否则保存前看到的与保存后报表里的不是一个数。
- **折算不足 1 节时写 NULL 不写 0**：每月 1~4 节这类稀疏班按 `× 12 ÷ 52` 会塌到 0/1，塌成 0 的按"未设定周目标"处理（`weekly_lessons=NULL`、`weekly_lessons_input` 仍留原值），完成度回落计划展开口径，前端在换算回显里把原因说清楚。**不要**为了让报表有数就硬填 1——那会把一周的应排顶高一倍，天天报超额。
- **整班总课时 `total_lessons` 只喂进度、绝不进分母**：它回答的是"这一班还剩多少节、什么时候上完"，与"这一周该排几节"是两问。完成度行上的 `heldLessons`（已上课）口径**宽于**格子里的 `completed`：分子是"日期已过且未停课"的全量课次（不按统计窗口、不比对计划格子），因为计划外加的课、改期补的课同样消耗总课时；前端标签写「已上课」不写"已完成"。`estimatedFinishDate` 按**近四周**节奏（`近四周节数 ÷ 4`）推算，剩余为 0 或近四周零节都返回 NULL（后者是"没节奏可依"，给个日期是假精确）；必须与 `planEndDate` 并排显示才有意义——只有"约 X 上完、晚于计划的 Y"这种**可核对**的预警，不做"是否落后于按周均速的理论进度"那类不可核对的指标。
- **完成度报表的分母**：设了目标的班按 `weekly_lessons` 算应排（`denominatorSource=weekly_target`），否则按计划展开（`plan_expand`）。门槛是"**这一周计划有没有展开出格子**"，不是 `covered`（日期区间覆盖）——单双周计划的空周、整周被跳过的周，区间照样盖着，用 `covered` 判会把目标摊进这些本来一节都不排的周，报表天天假报缺课。目标口径下分子取"这周实际排了几节"（`actualKeys`）而不是命中的计划格子，所以 `4/3` 是真实超额，允许出现；格子口径下仍禁止 `generated > expected`（结课/停课会让出格子，同格多行只算一个格子）。`missing = max(0, 应排 − 已生成)`，可能多于 `gaps` 条数；前端「缺 N」读 `cell.missing`，明细弹窗只列有落点的 `gaps`，列不满时补一句说明。
- **教师占用没有唯一键可兜**：班级/教室占用是 V72 的生成列唯一键，教师跨 `schedule_lesson` + `schedule_teacher_rel` 两表建不了。所以写课次前在事务内 `SELECT id ... ORDER BY id FOR UPDATE` 取行锁（`ScheduleTeacherLock`）；**必须按教师 ID 升序**，乱序会让两个并发会话互持对方要锁而死锁。
- **自动排课新表的命名标识**：新表统一在名字里带 `auto_` 段（`jp_schedule_auto_batch` 批次表）；`jp_school_calendar_day` 是校区日历，与自动排无关，按此约定**不带** `auto_`。
- **批次归属落在课次，不落在计划**：`jp_schedule_auto_batch` 记批次，`jp_schedule_lesson.auto_batch_id` 记"这一节是哪一批生成的"。**不要**回头往 `jp_schedule_plan` 加 `auto_batch_id`——一个计划的缺口会分多批补，计划行没有"哪一批"这个身份，而撤销要判的是"本批生成、且还没上过"的单节课次，只有课次挂批次才有落点。引擎写的课次 **`plan_id` 留空**：完成度报表的缺口条目不带计划 ID，猜一个会让"撤销计划课次"的按 `plan_id` 删除误伤补排队。
- **一期只做补排，不改计划**：输入是完成度报表的 `cell.missing` + `cell.gaps`（未来 N 周窗口），输出填进课表，**不新建也不修改 `jp_schedule_plan`**——改计划等于让机器覆盖人工设定的周期，且撤销时分不清哪一格是机器改的。**同步跑完**，不起异步任务、不加 running 锁（一批几十节，在请求超时内跑完）；预览（`/preview`）与执行（`/run`）是两个接口、**各算一遍** `ScheduleGapPlanner`，所以操作员确认到执行之间若有别人插了一节课，以 `/run` 的结果为准。
- **引擎与手工的约束分级不同**：教师周/日上限对手工排课只是提示（见本节开头），对引擎升格为**硬约束**（机器没有人"就知道这样不合适"的判断力，超了会静默铺满教师）；停排日反过来降为**兜底档**（打分罚分而不是禁止，否则假期内有缺口的班永远补不满）。缺口优先补在计划格子上，落不到格子的转"这一周任意空闲时段"（`free_cell`），所以补出来的课次日期对得上课时目标、节次可能与周期计划不同。

## 站内事件流：配置化巡检 + 订阅（必填，V124）

一套事件账本 `jp_msg_event` 承接所有「系统该提醒谁」的事：未点名、课时未完成、欠费，以及任务/反馈/问题这类人工事项。**产生事件时不筛人**（同机构内先都可见），**读取时才按可见性 + 个人订阅收窄**——订阅是注意力管理不是权限，漏勾选可以线下补，不做拦截。以后加事件只配数据，不写代码类。

- **表**：`jp_msg_source`（只读视图白名单）、`jp_msg_event_type`（运维配置的事件目录）、`jp_msg_event`（事件账本，`uk(institution_id,type_code,dedupe_key,deleted)` 保证幂等）、`jp_msg_event_read`（按人一行已读）、`jp_msg_subscription`（订阅规则）、`jp_msg_event_log`（人工事项时间线）。
- **三种产生方式**：`source_mode=scan` 由 `MessageEventScanJob` 按 `interval_minutes` 巡检视图；`manual` 由持 `message:item:write` 的人新建（任务/反馈/问题）；`POST /messages/{id}/notify` 生成 `manual_nudge` 提醒。**不为单个事件类型写 Java 类**，新业务形状才补只读视图。
- **配置契约（零代码加事件）**：开发在迁移里建只读视图并在 `jp_msg_source` 登记，运维在「系统管理 → 事件类型」配 `condition_json`、标题/正文/深链/去重键模板、级别、可见端、巡检间隔即可。条件只允许 `[{column,op,value}]`（op = `eq/ne/gt/gte/lt/lte/contains/in`），模板只做 `${列名}` 纯文本替换，**不接受任意 SQL**。条件与模板引用的列在保存、巡检两个时点都会拿视图真实列校验，写错列名落 `last_error`，不静默出空文案。已登记视图：`v_msg_lesson_execution`（近 30 天课次点名及时性/完成度）、`v_msg_fee_ledger_unpaid`（应收 > 已收）。
- **巡检安全线**：查询异常或候选行超过 `MessageViewQueryExecutor.MAX_ROWS=5000` 时**跳过自动消解**（否则没扫到的事件会被误标已解决）；只有查询完整的一轮才把本轮未命中的 `active` 事件置 `resolved`。失败原因必须能写回 `last_error`，所以 `scanType` 不加事务。
- **状态两套口径**：系统事件 `active/resolved`，人工事项 `open/in_progress/done/closed`。未读角标只统计 `active/open/in_progress`；`MessageTypeRules.isResolvedStatus` 把 `resolved/done/closed/expired` 都算结束。已解决事件再次命中会重开并刷新 `occurred_at`、**物理清除该事件已读**（问题复发要重新计未读）；仍 active 的保留首次发生时间。保留期清理对已结束事件做**物理删除**（事件/已读/时间线一起）——唯一键含 `deleted`，逻辑删除的墓碑会在同一去重键第二次过期清理时撞键。
- **可见性**：`visibility=internal/parent/student` 决定能否进家长/学生端（家长/学生只看到与绑定学员相关的事件），机构隔离一律取登录态。校区范围由系统参数 `message.event.campus-scope.enabled` 控制，**默认 false**；开启后受限角色按校区 Guard 收窄，管理端不受限。前端事件中心「全部/我的」= `stream` / `mine`，`mine` 在无订阅规则时**不收窄**（不设规则就是全看）。
- **深链白名单**：`action_url` 只放行 `/schedule`、`/fee-ledger`、`/classes` 等本系统前缀（`MessageTypeRules.ACTION_PREFIXES`），渲染后不过白名单即置空，避免事件卡片变成开放跳转。
- **权限与菜单**：读事件走登录态（菜单 27/28），写事项码 `message:item:write`（按钮 155）、订阅码 `message:self:write`（按钮 156）；事件目录与阅读台账（菜单 153/154）用 `system:message:manage`。**不新增业务读权限码**。
- **Flyway 占位符**：V124 的模板种子含 `${列名}`，`MybatisPlusConfig.primaryFlyway` 已关闭 `placeholderReplacement`；**不要重新打开**（全仓迁移脚本都不使用 Flyway 占位符）。
- **前端入口**：顶栏铃铛合并公告与事件角标（`AnnouncementBell.vue`，事件页签只拉 `openOnly + unreadOnly`），事件中心 `/messages`、订阅 `/messages/subscriptions`、目录 `/system/message-types`、阅读台账 `/system/message-ledger`。事件详情 GET 即打已读（服务端只记首次）。

## 枚举值 / 字典规范（必填，性别跨端不一致事故固化）

判断标准：**取值可枚举、给用户选择、运维可能扩充**的字段（如性别），唯一事实源是系统字典 `sys_dict_type`/`sys_dict_item`，禁止各端各自硬编码取值或中文标签。**边界**：由代码逻辑判定的状态值（`status=active/disabled`、课次状态、`deleted` 等）**不入字典**——它们在代码里分支比对，进了字典就等于允许运维在页面上改掉判定逻辑依赖的值。

1. **规范值是 `item_value`**：小写+下划线（如 `male`），入库、接口、前端状态全部用它；中文标签只来自 `item_name`，任何端不许自建映射（"自建"指在代码里写常量表；**从字典服务查 `item_name` 不算**，见第 5 条）。存量性别的大写值（`MALE/FEMALE/UNKNOWN`）已由 V51 归一。
2. **新增枚举字段必须五处同步**，缺一即视为未完成：
   - `app/` 迁移种入字典类型+条目（参照 V51）；
   - DB 列 COMMENT 与 DTO `@Schema` 写成「字典(类型码:值=含义)」格式并带 `allowableValues`（参照 gender 字段现状）；
   - 后端写入路径按字典校验，字典外取值 `BAD_REQUEST` 并在消息里列允许值（各业务模块各持一份通用 `DictValueValidator`，按 `(字典类型码, 字段中文名, 值)` 调用，参照 `module-education` 的 `support/DictValueValidator`、`module-organization` 的 `service/support/DictValueValidator`；下沉到 `cornerstone-core` 会把业务字典类型带进底座，不允许）；
   - PC 表单用 `DictSelect`（指定 `type-code`），列表/详情回显统一用 `dictStore.displayLabel(类型码, 值)`（core 的 dict store 提供：命中取 `item_name`，未命中回显原始值）。**表单默认值一律留空**，不把 `item_value` 预置进前端（条目被停用/删除时表单会提交无效值），需要默认值由后端取库默认（参照 `employment_type`/`teacher_role`/`campus_type`/`room_type` 的 create 分支）；
   - 小程序用 `GET /api/system/dicts/options?typeCodes=<码>` 拉选项（该接口登录即可访问，无需新增端点），参照 `miniapp/src/api/miniapp.ts` 的 `fetchGenderOptions()`。
3. **`item_value` 不允许原地改**（已上生产的同迁移脚本禁改规矩）：需要改名/换值时新增 `V<n+1>` 归一存量数据（UPDATE + 列注释），与代码同批发布。
4. **回显兜底口径：未知值显示原始值**，不显示空白也不硬映射成"未知"或某个合法值（PC 走 `dictStore.displayLabel`，小程序参照 `genderText`、`DictSelect` 的 `keepUnknownValue`）——脏数据要可见而不是被静默吞掉。各端**不再写字典值的静态中文映射兜底**（V52/V53 收口时已删），字典拉不到就显示原始 `item_value`，宁可难看也不许两处漂移。
5. **文件出口（导出 xlsx、导入模板、校验报错）也算"给人看的地方"，字典列一律 `item_name`**，落库/接口传输才用 `item_value`。凡是做了导入或导出的字典字段，下面几条一起守（参照教师档案的 `gender`/`employment_type`）：
   - 导出翻译走 `DictValueValidator.labels(类型码)`（`item_value → item_name`），**整批取一次建映射**，不许逐格查字典；字典里没有的值原样导出（同第 4 条）。
   - 模板下拉与说明页给中文条目名；导入侧先 `valueByLabel(类型码)`（`item_name → item_value`）反查再校验，因此**中文和 `item_value` 都认**——"导出 → 改几格 → 原样传回"是最常见用法，只认代码等于逼操作员先把整列翻译回去。
   - 报错里的允许值写成 `中文(代码)`（`DictValueValidator#describe`）：模板下拉显示"男"、报错说"可选值：male/female/unknown"，操作员不知道自己哪儿错。
   - **留空/为 null 的值不参与翻译**：不可变 `Map`（`Map.of`）对 null 键直接抛 NPE，症状是"字典列留空反而 500"，查表前先挡掉 null 与空串（参照 `TeacherImportServiceImpl#labelToValue`）。测试里用真实 `Map.of` 当 stub 才能复现，别写成对 null 宽容的假实现把它盖掉。
   - **代码判定的状态值不翻译**（如课次 `lesson_status=scheduled/completed/...`、名册在班状态、实体启停 `active/disabled`）：导出与模板都写代码值，别为了"好看"把它塞进字典（边界见本节开头）。教师状态曾是这里的例子，V64 起已判定为纯展示标签入字典 `teacher_status`，导出走 `labels()` 翻译——判据见下节「状态口径」。
6. **标签颜色以字典条目为默认、列表配置可覆盖**（V186~V190 / core V169~V173）：`sys_dict_item.tag_type` 存 `primary/success/info/warning/danger`（空 = 不渲染标签），在字典管理页条目弹窗维护；列表 `type: dict` 列与只读详情的渲染优先级是**列级 `tagTypeMap` → 字典条目 `tag_type` → 纯文本**，页面要换色只改 `tagTypeMap`，不要为了颜色另写渲染器。字典条目是跨页共用的，改 `common_status` 这类公共字典的颜色会影响所有页面。
7. **字典引用索引与删除守卫**：`DictUsageService#listUsages`（`GET /api/system/dicts/types/{typeCode}/usages`）逐条解析 `sys_list_config`（列/筛选；`dialog_json.formKey` 存在时忽略旧 `form_json`）、`sys_form_config` 与 `source_type=dict` 的 `sys_data_source`，精确匹配 `dictType`（`optionsLoader=status` 视为 `common_status` 引用），不用 LIKE；字典管理页「查看引用」抽屉展示同一结果。`SystemDictServiceImpl#deleteType` 先查引用再查条目，被引用时用中文消息列出前几处来源并拒绝删除。
8. **`common_status` 只放启用/停用**：`pending_activation` 已拆到 `user_status`（用户管理与小程序账号的列表列/筛选/弹窗专用）；新增管理页的状态列一律用 `common_status`，用户域才用 `user_status`。新建表单的状态默认值取 `defaultStatusValue(options)`（显式找 `active`），不要取 `options[0]`。

## 状态口径（基座统一，V207 定稿）

**基座只内置一种状态语义：启用(active)/停用(disabled)。** 事实源是 `com.cornerstone.core.common.status.CommonStatus`（常量 + `requireValidOrDefault(fieldLabel, value)` 新建校验 / `requireValidIfPresent(fieldLabel, value)` 更新校验，非法值 `BAD_REQUEST`）；`common_status` 字典只服务前端渲染与下拉，**不参与后端判定**。全库实体状态列只允许这两个值，由各服务写路径白名单保证。

1. **禁止"摆设状态"**：不再新增 规划中/草稿/归档/暂停/已关闭/停办/空闲/占用/维护中 之类的实体状态档——实体不用了就是停用，新建即启用。V207 已把 campus（planning/suspended/closed）、class（planning/inactive/closed）、term（draft/archived）、classroom（idle/occupied/maintenance）与 9 张 inactive 表全部归一为 active/disabled，列默认值统一 `active`。
2. **删除不走状态列**：`deleted`（BaseEntity `@TableLogic`）负责删除；**页面下线也不许用状态列当墓碑**——历史迁移曾给 sys_menu 写 `status='inactive'` 作下线标记，V207 起下线= `deleted=1`，status 归 disabled，全库不再存在 inactive 值。
3. **是否入字典的判据（V64 裁决成文）**：看**是否存在代码分支依赖该值的具体取值**——依赖（启停、课次状态、名册在班等）在代码里白名单校验、不入字典；纯展示标签（教师/学员状态）入字典让运维扩值。
4. **保留的工作流/事实状态**（不是摆设状态，各自成域、不在 CommonStatus 管辖内）：公告 `draft/published/recalled`、变更通知 `pending/resolved`、课次 `lesson_status`、考勤 `attendance_status`、名册 `active/quit/graduated/reserved`、学员 `student_status`、教师 `teacher_status`、消息双轨（系统 active/resolved/expired + 人工 open/in_progress/done/closed）、台账 `active=在收/settled=已结清`、排课批次 `completed/rolled_back`、升级工单 `CHECKLIST_PENDING/CHECKLIST_DONE/REPLAY_VERIFIED/EXECUTED/ACCEPTED/CANCELLED`、用户域 `user_status`（含 pending_activation）。
5. **布尔开关 vs 状态列的边界**：只有一个"是否"语义且无扩展可能（如编码规则是否启用自动取号、消息源是否订阅）用 `enabled TINYINT(1)`；需要展示标签、未来可能扩档的用 `status` 列。
6. **前端同色**：启停列的标签与颜色跟 `common_status` 字典走（active=启用/success，disabled=停用/info）。状态列一律 `type=dict dictType=common_status`，不再注册状态类 renderer（原 `campusStatus`/`termStatus`/`classroomStatus`/`classStatus`/`courseStatus`/`classTypeStatus`/`timeSlotStatus` 七个状态渲染器已随 V219 退役）；`buildToggleStatusHandler` 启停动作也只认 active/disabled。
7. **配置 JSON 里的状态选项**（sys_list_config 的 query_json/form_json、sys_form_config 的 config_json）只写 `active/disabled` 两档选项，默认值显式 `active`；历史 inactive/planning 等已由 V207 精确替换，新种子不许再出现旧值。

## 前端模块划分与装配（阶段三 起为 pnpm workspace）

与后端同构：底座包 + 业务模块包 + 壳工程组装。`frontend/` 是 pnpm workspace，**根目录本身就是壳工程**（`index.html`/`vite.config.ts`/`tsconfig.*` 都在原位不动），换业务方向 = 换挂载的包，底座包不动。

| 包 | 包名 | 内容 | 依赖方向 |
| --- | --- | --- | --- |
| `packages/core/` | `@cornerstone/core` | 底座：登录/改密、系统管理（用户/角色/菜单/字典/列表配置/系统参数/审计）、`ConfigurableCrudPage` 等脚手架、`AppLayout`、全局样式、扩展点注册表 | 不依赖任何业务包 |
| `packages/module-organization/` | `@cornerstone/module-organization` | 业务：校区/教室/学期/时间段页面 + `educationScope` store（范围筛选归此包） | → core |
| `packages/module-education/` | `@cornerstone/module-education` | 业务：教师/学员/班级/排课/考勤页面 | → core、→ organization |
| `frontend/src/`（壳） | — | `main.ts`、`router/index.ts`、**装配清单 `modules.ts`**、跨模块工作台 | → 上面三块 |

- **源码级引用，不单独构建各包**：包没有 `dist`，靠 vite `resolve.alias` + tsconfig `paths` 把 `@cornerstone/*` 直接指到 `packages/*/src`。新增包要同时改这两处 + `pnpm-workspace.yaml` 覆盖到的 `packages/*` 位置。**`vite.config.ts` 的 `@` 别名必须排在最后**，否则 `@cornerstone/...` 被 `@` 抢先匹配。
- **import 写法**：包内/跨包一律写全包名（`@cornerstone/core/api/http`）；`@/` 只允许出现在壳工程 `frontend/src/**`。这条由 `eslint.config.js` 的 `no-restricted-imports` 分块强制（`boundary/core`、`boundary/module-organization`、`boundary/module-education`），写错 `pnpm lint` 直接报错，等价于后端的 ArchUnit 边界规则。依赖方向同后端：core ↛ `module-*`，organization ↛ education。
- **装配清单 `frontend/src/modules.ts` 两件事必须同时成立**：① `import` 模块入口（模块对底座的扩展点注册是 **import 副作用**，不 import 就是"装了但没挂上"）；② 模块导出的路由清单进 `projectChildRoutes`。只留底座时把这两处的模块条目与 import 一并删掉即可，`pnpm build` 产物不含任何业务 chunk（实测：全挂 54 assets / 13 业务 chunk，只挂 core 33 assets / 0 业务 chunk，且登录与系统管理页全可用）。
- **扩展点**（`packages/core/src/extension/module-extensions.ts`，对应后端的事件/SPI）：`registerListRenderer`/`getListRenderer`/`listRendererChoices`（列表单元格渲染器）、`registerPermissionLabels`（业务权限码中文名与分组）、`registerNavItems`（业务模块登记自己的侧边栏入口）、`registerBranding`（壳工程登记登录页能力卡；系统名称等文字类文案走系统参数 `brand.*`，见「品牌文案」）、`onInstitutionReset`/`notifyInstitutionReset`（机构切换/登出广播，业务 store 自行清理）、`registerPageSlot`/`getPageSlots` + `onPageRefresh`/`notifyPageRefresh`（页面插槽注入 + 宿主刷新广播）。阶段五-0d 删掉了"数据目录 provider"（`registerDirectory`/`loadDirectory` 与 `RenderContext.directories`）：0a 之后没有任何宿主再注入目录，业务下拉的正确通道是「数据源配置」（`sys_data_source`），列表编辑器里直接输入编码即可。
  - **侧边栏导航（2026-09-29 起完全由菜单驱动）**：顶层组**一律由 `sys_menu` 的顶层节点决定**——组名取 `menu_name`、组间顺序取 `sort_no`、图标取 `icon`，组内页面与顺序取其子节点，再按当前用户**已授权**的菜单树裁剪。`registerNavItems` 因此只剩一种用途：**没有菜单节点可挂的落地页**（工作台是跨模块聚合页、不对应任何权限码），由壳 `modules.ts` 登记并用 `groupOrder` 钉位。业务模块的 `index.ts` **不再登记导航项**，也不要再写 `group`/`groupLabel`/`groupOrder`/`prefixes`——那四样是前端第二份事实源，"客户在后台改了 `sort_no`、界面不动"就从这里来。新增业务页面要进导航，改的是菜单节点（「菜单管理」或「导航编排」），不是 core、也不是模块 `index.ts`。
    **一个 `sys_menu` 目录 = 侧边栏一组（V92 定稿）**：业务导航不放散页——当初为免滚轮逐页拆分，每拆一页就往顶层铺一个叶子节点，顶层 13 项里 8 项是散页、图标导航一次铺 12 个入口，客户反馈"菜单一堆、不知道点哪个"。现在的形态是恒定两层（组 → 页面），组名取目录节点 `menuName`、组内顺序取子节点 `sortNo`、组图标取目录节点 `icon`（顶层散页自己成组时取它自己的 `icon`），后台改名/改序/换图标即生效；完整导航在"单项目录自成一组"时不重复渲染组标题（`isGroupTitleRedundant`，与窄栏浮层同一条判断）。**组顺序按"多久用一次"排**（排课与上课 → 学员与班级 → 教学资源 → 组织与场地 → 消息通知），不按对象分类排——操作员要找的是下一步动作，不是同一张表的兄弟页。拆出新页面时先问"它是哪条链的哪一步"，进对应目录（15 排课与上课 / 139 学员与班级 / 130 教学资源 / 158 组织与场地），**不要**再往顶层加散页；目录里没有的位置就新建目录节点，并**同批授权给所有在职角色**（V92 那三条 `sys_role_menu` 就是这件事，含"勾了子页却没勾父目录"的兜底）——漏授权的表现是那几张页面的入口整块消失且不报错，见 `docs/前端交付说明.md` 3.4。**「导航编排」页把这条授权做成自动的**（新建分组即同事务授满），「菜单管理」手工建目录仍然不授，别把两处当成一回事。**系统设置的二级目录在 V127 拆成 机构与权限 / 配置中心 / 平台诊断 / 系统运维**：开发排查用的「平台诊断」（表结构字典、接口链路、业务链路）默认只授平台管理员，机构运营角色不再可见；配置类页面留在「配置中心」。
    **客户自助改导航走「导航编排」页（2026-09-29）**：`GET|PUT /api/system/navigation` + `POST /api/system/navigation/catalogs`，实现 `core/system/service/impl/SystemNavigationServiceImpl`，页面 `core/views/system/NavigationView.vue`，菜单节点 140、权限串 `system:nav:manage`（读写共用一个码、挂页面节点，见「权限码与菜单节点的分配规则」第 4 条；教培 V93 / core V111 双轨）。**只有五列可写**：名称、图标、顺序、所属分组、侧边栏可见。路由、权限码、类型、编码**一律不在这里**——那属「菜单管理」（平台管理员），改错了就是 403 或空白页，而现场操作员无从判断。校验只拦"改完找不到这一页"那一类：底座「系统设置」整棵子树在本页只读（用户管理/角色管理/组织架构/部门管理后端还没比机构范围，放开挪动等于绕过「安全与数据一致性约定」第 8 条那条硬约束）、侧边栏只到两层（顶层目录不许再套进目录、已在目录里的目录不许当父级、页面不能挂进底座段）、**顶层入口不许同名**（两颗一样的图标等于白改，新建与保存两处都拦）。三条实现口径别改回去：① 目录行**不给"可见"开关**，因为 `buildTree` 会把父节点未授权的子节点提升到根，藏一个目录等于把它下面的页面炸成一排散页图标；② 新建分组是**立即写库**（页面要拿到真实 id 才能往里挪东西），同事务授满所有在职角色并把条数回显出来；保存才是批量写，且整批校验通过才落库（半批生效会和页面上的草稿对不上、且不报错）；③ 结构改动**不踢会话**——导航树每次进系统现拉，保存后只刷新操作者自己的侧边栏，别人下次进入才看到；`SystemMenuEntity` 的 `parentId`/`icon` 配了 `FieldStrategy.ALWAYS`，否则"提升为顶层分组"（写 NULL）会被 `updateById` 静默忽略。
    **页面路由支持菜单驱动（2026-12-08 起，V163/V164，core V152/V153）**：「前端组件」有**两种维护方式**，不强制全用低代码：**自定义组件**保持原方式，`component` 原样存组件路径，页面仍由代码静态路由承载；**低代码配置**下 `component` 存**前端组件注册键**，新增 `props_json` 存组件参数。低代码页由兜底路由 `:pathMatch(.*)*`（`core/src/views/MenuDrivenPage.vue`）按当前用户已授权菜单树的 `path` 精确匹配节点，再按注册键到 `core/src/router/page-components.ts` 注册表取组件，并只透传注册表声明过的 props。**静态路由按路径打分优先**，两种方式可共存：未迁的页面继续用自定义 + 静态路由，迁完删掉静态路由即可。新增「通用配置化列表页」= 列表配置建资源 + 菜单管理建节点、切「低代码配置」并选「通用配置化列表页」/填列表配置，**不用改路由文件**；新增一类模板时才在注册表加一项（key 建后不改）。菜单路径在同 portal 的 `menu_type='menu'` 内唯一，后端会校验。**新增业务页不要为图省事把需要宿主 props 的内部页面塞进注册表**——注册表即运营可改绑的白名单，改错直接白屏。
    **入口显隐一律走菜单节点，不许再写 `alwaysVisible`**：单页入口在 `NavItemDefinition.menuCode` 里填自己的 `sys_menu` 页面节点 code，`AppLayout` 按"当前用户已授权菜单树里有没有这个节点"决定显隐，侧边栏名与页签名同时取节点 `menuName`（后台改名即生效，见 V61 的五个业务页 + 排课三页）。`alwaysVisible: true` 现在只剩壳的工作台在用（工作台是落地页，没有对应权限）。写 `alwaysVisible` 的业务入口等于绕过授权：没授权的人照样看得见入口。**V113 起业务页面节点不再挂读取码**（`permission_code` 留空），入口显隐只认"当前用户已授权菜单树里有没有这个节点"，读取接口登录即可，不再有"看得见却读不了"的中间态；写权限按页面功能授权（勾页面默认授全部启用功能，单个功能可撤），按钮节点已于 2026-12 下线，角色预设权限 CSV 已随权限码退役删除——授权只认菜单页面节点 + 页面功能两条，撤销在「授权页面与功能」弹窗里一次完成。
  - **品牌文案（2026-09-26 起文字类走系统参数）**：系统名称、定位副标题、登录页介绍与表单标题读 `brand.*`（`packages/core/src/composables/use-branding.ts` 拉 `GET /api/system/branding`，登录页与后台横幅共用同一份请求结果，模块级单例、不落 localStorage——它是服务端数据，缓存本机只会让"改完看不到生效"），运维在「系统管理 → 系统参数」改名即生效、不用重新构建。**未配置就是未配置**：显示 `未配置(brand.name)`，**不回落构建期默认名**（用户 2026-09-26 明确不要悬停 tooltip 那类额外指引，占位文案里带参数键名即可）。`registerBranding` 扩展点现在只留**登录页能力卡 `loginFeatures`**（对象数组，系统参数页的单值输入框塞不下，core 默认空数组即整块不渲染），`BrandDefinition` 已随之收窄。登录页表单下方那句提示语走 `auth.login.page_tip`（空串即不渲染，与 `brand.*` 的"未配置要提示"是两套口径，别改成一个）；账号密码预填只在 `import.meta.env.DEV` 下生效，且**底座不写死任何项目的口令**：值取壳工程自己 `.env.development` 里的 `VITE_DEV_LOGIN_USERNAME` / `VITE_DEV_LOGIN_PASSWORD`（该文件已 gitignore，本仓库那份写着 dev admin），没配就是空框，生产构建更不含。**浏览器标签 `<title>` 同口径**：`loadBranding()` 拿到结果后把 `document.title` 设成 `brand.name`（未配置/拉不到时同样是 `未配置(brand.name)`），不回落 `frontend/index.html` 里的静态值——那行只是请求回来前的首帧占位，改完参数标签也会跟着变。**只有全站页名拼接（`当前页 - 系统名`）没做**。**其余没做成参数的两处**：小程序的导航栏标题与 App 名（`pages.json` 的 `globalStyle.navigationBarTitleText`、`manifest.json` 的 `name`，是构建期清单、运行期改不了；小程序登录页与首页问候语已走 `brand.name`，见「小程序（工作目录 `miniapp/`）」）——仍是构建期硬编码，要跟着变得各开注入通道。
  - **列表渲染器**：`renderer` 只用于通用列类型表达不了的单元格（多字段合成、需要组件/运行时上下文）。值→中文用 `type: 'map'` + `valueMap`，枚举用字典列 `dict`，空值文案用列级配置，**不要为这些新增渲染器**。core 内置表放底座概念（机构/密码态）与系统内置业务的复合列（凭证/文件/字典）；业务模块自己的渲染器**自己取名称数据**（读模块 store/接口），由模块入口 `registerListRenderer` 登记、`sys_list_config` 种子里的名字保持一致。`renderer` 先查 core 内置表，查不到再回退模块注册表；模块未装配时该列退回普通渲染（显示原始值），列表配置编辑器也不会给出这个候选（`rendererChoices()` 只合并已登记项）。
  - **权限码标签**：core 的 `constants/permissionLabels.ts` 只列底座码（`system:*` / `tenant:*`），业务模块在自己入口 `registerPermissionLabels` 贡献本域的**写码**（如 organization 的 `organization:write` → 组织资料维护）。这张表现在只服务存量权限码的中文回显（角色 CSV、菜单历史码——注解已删，`@FeatureApi` 时代新按钮不再按码显隐），随第③④步一并清理。**新增存量权限码必须同步补一条登记**，否则界面显示裸码。读取处一律**现算**，不要在模块加载时取快照——注册晚于快照就会漏。
  - **数据源候选**：`OPTIONS_LOADER_OPTIONS` 列 `organizations`/`institutions`/`roles`/`status`；业务编码（如 `campuses`）在数据源配置页维护，编辑器下拉用 `allow-create` 直接输入。新增编码不改 core 代码，运行期命中不了宿主注入就自动走 `sys_data_source` 定义。`organizations`（教培 V153 / core V142）是组织下拉的推荐编码，接口 `GET /api/organizations/institutions/options` 只回 `id/orgCode/orgName`；`institutions` 指向完整机构列表，属历史编码，保留兼容。
  - 页面插槽用于"业务页签注入到别的模块页面"。**本仓库当前没有使用方**：唯一一处（校区页里的课程/课程分类/班型三张卡片，内容来自 education 包）在 V85 已经独立成 `/courses` 页并删掉 `registerPageSlot('campus-detail')`——课程本来就是**机构级**档案，跟校区没有从属关系，挂在校区页只是当初没别的页面可放。扩展点本身留在 core（底座对外能力，下游 achievement 可能用），要再用时按下面的老约定写：宿主 `refreshAll` 末尾 `notifyPageRefresh(pageKey)`，插槽子组件订阅并自己拉数；**`onPageRefresh` 返回注销函数，必须在 `onUnmounted` 里调用**，否则订阅者随打开次数累积。**判据：注入卡片会让宿主页纵向翻倍（校区页当时六张卡竖排、实测 3606px），"跨模块注入"不是省预算的办法，拆页才是。**
  - `registerPageSlot` 幂等、按 `order` 排序；插槽子组件依赖全局 `core/src/styles/index.css` 里的 Element Plus 布局类（不在 scoped 样式内），组件不要再自带 reset。
- **接口归属**：机构（=租户）的列表接口在底座 `core/src/api/tenant.ts`（阶段二A 后端把它从 organization 迁回 tenant，前端同步；请求路径 `/organizations/institutions` 未变）。`module-organization/src/api/organization.ts` 只留校区/教室/学期/时间段。
- **新增页面落包判断**：换一个行业后还常用 → `packages/core`；否则按域放对应 `module-*`；跨模块聚合页（工作台等）放壳 `frontend/src/views/`。业务模块专属依赖放各自 `package.json`，不要塞进 core。

## 前端 / 小程序约定

动手写页面前先读 `docs/前端页面开发手册.md`：那是本节的**执行细则**（元素落点表、反模式对照、四型页面骨架、新建一页装配清单、与配置化的差距），不新增口径、只回答"该写在哪一行、抄哪个页面"；与本节冲突一律以本节为准。

- **教务 `views/` 按功能域分目录（2026-11-27）**：`frontend/packages/module-education/src/views/` 下是 `teacher` / `course` / `student` / `teachingclass` / `schedule` / `attendance` / `announcement` / `message` / `fee`，域目录名与后端功能域同名，将来拆 Maven 模块能一张表对上。**页面与"只服务本域"的弹窗都放自己域内**；**被多个域用的组件才留 `views/components/`**（`ClassSelect` / `ClassMultiSelect` / `StudentSelect` / `XlsxImportDialog` + `import-columns` / `StudentParentDrawer` / `AttendanceDialog`）。判据是消费方数量，不是名字像不像某个域：`LessonTargetFields` 只被班级页用就进了 `teachingclass/`，`AttendanceDialog` 被三个排课页共用就留在 `components/`。文件名一律不改（keep-alive 组件名与路由 chunk 名靠它）。
- **`api/` `composables/` `utils/` 不许 import `views/`**：`utils/schedule.ts` 之所以从 `views/components/schedule-utils.ts` 搬到 `src/utils/`，就是因为 `useLessonExecution` 等 composable 要用它，留在 views 下会形成 `composables -> views` 的反向依赖。同理 `WeekLessonAction` / `WeekGridDay` 这类跨层类型也放 `utils/schedule.ts`，不要塞进 `.vue` 的普通 script 块再让 composable 反向引用。这两条与域间禁止横向引用都由 `frontend/eslint.config.js` 的 `layout/module-education-*` 规则强制，改布局时连规则一起改。
  - 注意与 `docs/目录结构总览.md` 的**方案 C 重名但不同事**：那个 C 指"后端把 `module-education` 拆成独立 Maven 模块"（未做），这次只是前端 `views/` 物理重排，后端包结构没动。

- API 层在 `frontend/packages/core/src/api/`：`http.ts`（axios 实例 + 大 ID 兜底）、`request.ts`（`unwrap` 解包 `ApiResponse.data`，非 success 抛 `ApiError`），按模块拆 `auth/tenant/system/...`；业务接口在各自 `frontend/packages/module-<name>/src/api/`（organization、education）。
- 状态：Pinia，登录态持久化在 `localStorage` key `cornerstone.auth.session`（`utils/auth-session.ts`），`http.ts` 从该处取 `Authorization`；未登录时不带该头，没有构建期固定头的兜底（旧的 `VITE_API_AUTHORIZATION` 已删除）。
- 路由 `router/index.ts`：`/login`、`/change-password` 公开；其余挂在 `AppLayout` 下；系统管理多 tab 复用 `SystemManagementView.vue`，靠 `meta.systemTab` 区分。
- 路径别名 `@` → `frontend/src`（vite + tsconfig 均配置）。
- 页面写操作按钮要按页面功能键显隐（`v-feature="'feature-key'"` 或 `auth.hasFeature(key)`，与后端 `@FeatureApi` 声明同源；一页多动作用「任一命中」）；列表页优先使用 `ConfigurableCrudPage`/`ConfigurableList`（自带请求序列号守卫，切机构不竞态）。零宿主逻辑的列表页路由直接指向 `views/ConfigurableListPage.vue` 并用静态 props 传 `resourceCode`，不要再写薄 `.vue`；常规 REST 接口、payload 字段裁剪/trim/空串转 null、行级显隐/禁用/跳过优先用 `crud_json` 与 `actions_json` 的 `visibleWhen`/`disabledWhen`/`skipWhen` 表达（系统参数已零宿主），只有配置装不下的能力（`fixedParams` 安全范围、跨字段校验、多表/工作区弹窗、复杂业务动作、`optionsLoader` 业务上下文）才在 `views/resourcePageDefinitions.ts` 登记，路由仍指向同一个模板。
- **下拉框不许拉全量数组**：档案类下拉（学员/教师/班级…）条数随业务涨到几千，`el-select` 即便折叠也会把每个 `el-option` 渲染进 DOM，整页会卡数秒（实测 3583 个学员选项让 `/students` 停 10 秒）。正确形态是**服务端按需搜索**：后端加 `GET /xxx/options`，只回"下拉与回显需要的字段"（学员的是 `id/studentNo/studentName`，**不要把监护人电话一类敏感字段带进下拉载荷**）、`keyword` 模糊匹配、`.last("LIMIT 30")` 封顶（参照 `ScheduleAutoBatchServiceImpl.BATCH_LIST_LIMIT`、`/api/system/dicts/options` 的写法）；前端把 `filterable remote` 收进一个组件（`module-education` 的 `views/components/StudentSelect.vue`、`ClassSelect.vue` / `ClassMultiSelect.vue`），打开时先给一屏、输入时 300ms 防抖。**档案数组不要留在页面/范围 store 里**：`useEducationScope` 只装校区与学期，班级曾经被每一页 `loadScope()` 拉成整机构全量（279 条），现已彻底移除。
- **按需下拉的"表格行只有 id"要有批量回查接口**：排课/考勤/完成度的行 DTO 只带 `classId`，名称不能靠"当前这屏搜索结果"命中。约定是给 options 接口加一个 `ids` 参数（`GET /education/classes/options?ids=1,2,3`、`GET /education/students/options?ids=1,2,3`，逗号分隔 → Spring 自动绑 `List<Long>`，**上限 200、传了 ids 就忽略 `keyword`**），视图在 `rows` 加载后调一次 `ensureClassLabels(institutionId, ids)` / `ensureStudentLabels(institutionId, ids)` 把名称补进缓存。**不要为了显示名字去改分页/报表 DTO 加 `className` 冗余列**——那要动一堆 mapper、测试与响应结构，而名称只在几个界面出现。
- **按需下拉的"已选项"名称必须有本地缓存兜底**：选中项不在当前这批搜索结果里时（换了关键字、弹窗从筛选栏预填、行内动作带进来的 id），`el-select` 收起后会显示成裸 ID。约定是把"见过的 id → 显示名"存进模块级 `Map`（`composables/studentLabels.ts` 的 `rememberStudentOptions`/`studentLabelOf`），组件在拉到选项时写入、宿主在拿到表格行时补写，查不到就回显 `学员 #id`（同「字典回显兜底」口径：脏数据要可见，不硬猜）。**不要把名称当 prop 一层层传**——缓存是唯一事实源，组件自己读，否则每个调用点都要记得传、漏一处就露 ID。显示形态统一带学号（`姓名（学号）`），同名学员才分得开。
- **名称晚补回来时，`el-option` 的 `:key` 必须带上标签**（`:key="`${item.id}-${item.label}`"`）：Element Plus 只在选项实例增减时重算框内显示，key 只写 id 的话同一实例换了 `label` 也不会重算，按 id 补取成功后下拉仍然停在裸 ID（点开一次列表才刷回来）。`ClassSelect`/`StudentSelect`/`ClassMultiSelect` 三个组件统一这么写。
- **档案下拉的宽度由组件自己管，不在宿主页面写**：组件根节点挂 `.archive-select`（`frontend/packages/module-education/src/views/components/`），默认 `width:100%`（弹窗表单占满整行），在 `.filter-bar` / `.page-toolbar-filters` / `.table-filters` 里收成 240px（`FilterBar` 内由 core 的 `.filter-bar-filters .archive-select` 兜住）。**不要退回内联 `style="width:100%"`**——内联优先级压过页面规则，历史上就是这么把班级、学员筛选挤成两行的。
- **校区范围全站只有一个入口：横幅那颗芯片（`module-organization/src/views/components/CampusScopeChip.vue`，经 `registerBannerChips` 登记，core 不认识"校区"这个词）**。状态源是 `useEducationScopeStore`（`stores/educationScope.ts`）的 `campusId`：页面一律 `storeToRefs(scopeStore)` 读它当查询条件，**不要再在自己的 FilterBar 里放校区下拉**（原来那种"页面各选各的、还都不自动触发"的形态已收掉）。**不要把这一项塞进 JWT**：校区范围是会话内的筛选条件、不是权限，底座 `AuthenticatedUser`/`JwtTokenService` 不许重新认识校区；为它调 `invalidateUserSessions` 等于"换个校区就把人踢下线一次"。
  - **`campusId=null` 是「全部校区」这一档，不是"还没选"**：芯片下拉第一项就是它，不收窄、页面显示「全部校区」。它取代了旧的"默认校区 → 第一个校区"静默回落——替用户猜一个校区会把别的校区的行藏掉，而现在"看不看得到"是操作员自己选出来的、看得见的状态。默认就停在这一档。
  - **初值由芯片的 `onMounted` + 机构 watch 调 `initScope(institutionId)` 落**（只拉校区清单）；同机构并发只跑一趟（in-flight 共用），想要首屏那趟查询按已落定的范围取数就 `await scopeStore.initScope(institutionId)`（工作台是这条参照）。**不要直接给 `campusId` 赋值，也不要把 `applyDefaultCampus` 那套回落加回来**（该方法已删）；换机构的清理走 `onInstitutionReset` → `reset()`，页面自己的机构 watch 只管本页关键字/分页。
  - **改范围只走 `setCampus(id|null)`，它内部 `tabs.refreshAll()`**：页签是 keep-alive 的，失活页面不会补跑 watch，不换 key 重挂就还是上一个校区的数。所以**也别再往 `?campusId=` 传参做跨页同步**（执行页 ↔ 排课管理当年带过，现已删——两页读的是同一个 store，URL 上那份是第二个事实源）。代价是改一次范围全部页签重挂，所以"选中的班级/学员草稿"会丢，这是有意的。
  - **表单里的「归属校区」预填一律走 `prefillCampusId`**（只取当前已选校区，「全部校区」时留空由操作员自己选），不要在页面里再拼一次 `campusId ?? ...`。
  - **跟随范围 ≠ 收窄名称字典**：排课三页、课表与点名页的课次查询跟着 `campusId` 走，但 `fetchTeachers` / `fetchClassrooms` / `fetchTimeSlots` 仍按机构全量拉——那三份数组兼作课次行上教师名/教室名/节次名的反查字典，课次可以来自任何校区，收窄会让外校区课次渲染成 `教师 #裸id`（判据见下一条）。教师档案页同理：范围收窄的是"档案列表"，弹窗里那份校区清单永远不收窄。
  - **新建档案落到别的校区、当前范围又收窄着 → `setCampus(created.campusId)` 把范围跟过去**（班级档案、教师档案两处已写），不然用户以为没建成。范围是「全部校区」时不切——那条本来就在结果里。
  - **校区维护页（`/campus`）保存/删除后要 `scopeStore.loadCampuses(institutionId, true)` 强制重取**全站那一份清单，芯片和其余页面的名称回显才不停在旧列表；删掉的正好是当前范围就回落「全部校区」。
- **同一份档案数组，"管理页按校区收窄"与"别的页当 id→名称字典不能收窄"是两种用途，不要一视同仁地全传 `campusId`**。时间段是当前的例子：`GET /organizations/time-slots` 的 `campusId` 口径是**本校区 + 机构通用（`campus_id IS NULL`）**，与自动排课引擎取节次的口径一致，所以校区管理页与时间段模板页传它（961 行收成 51~90 行）。但**排课管理页与课表与点名页仍然不传**：`ScheduleRuleListDialog`/`SchedulePlanListDialog` 拿这份数组反查节次名（查不到就渲染 `时段#裸id`），`WeekTimetableGrid` 用它铺周课表的行，这两处的行可以来自任何校区，收窄会让别校区的规则/计划名字塌成裸 ID。**判据：这份数组是"只操作本校区资源的列表"还是"跨校区反查名称的字典"？后者不收窄。** 新增按校区筛的接口时，先把所有调用点按这两类分一遍再决定改不改。
- **主数据编号输入框一律用 `CodeInput`（`packages/core/src/components/CodeInput.vue`），不要再写裸 `el-input`**：`<CodeInput v-model="form.xxxCode" resource="campus" :mode="dialogMode" />`，`resource` 用后端 `CodeRuleContributor` 登记的资源码（campus / classroom / term / time_slot / teacher / student / class / course / course_category / class_type，见 `docs/后端交付说明.md` 的编号规则表）。该资源**启用了**自动编号才会预填建议号、才会出现「重新生成」按钮（`GET /api/system/code-rules/next`，只读不落库），拉不到清单就当普通输入框用。
  - **12 条规则默认全部启用**（教培 `V91`，双轨 core `V110`）。建表时是"不写行=未启用"，结果全站看不见这个功能、被现场当成"编号没实现"，所以按代码登记的默认格式把行种满。**底座迁移只种底座自己登记的 `institution`**——其余资源是行业清单，写进 core 等于把教培的资源表塞给第二个消费方（守护：`ExternalIdVocabularyGuardTest` 扫 core 目录的 SQL）；新项目要开箱有号，在自己项目的迁移里补自己那批。两份都用 `INSERT IGNORE` 撞唯一键，现场改过格式或手动停用过的资源不会被覆盖。
  - **编号必须让客户看得见，不许后端悄悄生成**（用户 2026-09-28 明确否决"留空由服务端补号"："这个编码不是系统后端悄咪咪的生成，要让用户知道是什么，客户会骂娘的"）。所以 `CodeInput` 在**新增弹窗打开时**自己取一个建议号填进输入框（占位文案写成「系统给的建议号，可自己改」，按钮在有值时读「重新生成」），操作员存下去的就是他眼前这个号。**编码一律必填**，页面校验不许再为"启用自动编号"放行空值；请求回来时若客户已经自己打了字，预填**不覆盖**他的输入。服务端 `resolveForCreate` 的"留空即补号"分支只留给**根本没有编号输入框**的入口（小程序自助建档走 `autoCodeIfEnabled`）与批量/模板路径，PC 永远不靠它。
  - **没有 `useOptionalCode` 这个判据了，别把它加回来**：显隐只有一个来源 `useAutoCode(resource)`（`composables/use-code-rules.ts`）——它同时决定"打开时预填"和"要不要显示「重新生成」"。
  - **启用集合是模块级单例，一次请求喂全站**（口径同 `composables/use-branding.ts`）：拉不到就按"全没启用"处理、不重试不弹错——这颗按钮与这条预填都只是快捷入口，没有它页面照样能用；但**绝不能默认全开**，没启用的资源点了必报"XX未启用自动编号"。编号规则维护页保存成功后要调 `invalidateEnabledCodeResources()`，否则各新增页的按钮显隐要重进页面才跟上。
  - **新增带编号的档案页**：前端挂 `CodeInput`（打开即预填、保存前必填）+ 后端 Service 走 `resolveForCreate`，创建 DTO **不要写 `@NotBlank`**（守护：`CodeRuleWiringTest#每个登记资源的创建请求都不许再挂非空校验`；校验落 Service 才能让小程序/批量入口与 PC 入口各走各的判空）。例外是查找键（小程序绑号 `studentNo`）与"编码由别处给定"的入口（时间段模板、教师批量导入），它们不经引擎。
- **右键菜单全站一个原语（2026-12-27，`packages/core/src/components/ContextMenu/`）**：菜单渲染只有全局单例 `ContextMenuPanel`（AppLayout 挂载，Teleport 到 body），接入只有两种写法——数据驱动的动态区域直接调 `openContextMenu({ event, items })`（**表格行已内置**：`ConfigurableList` 行右键镜像 `actions_json` 行动作，同一套 featureKey/visible/disabled 口径、不受"最多平铺 3 个"折叠约束，无可见动作时放行原生）；静态挂点用 `v-ctx="{ items: () => [...] }"` 指令。不要再手写绝对定位弹层菜单——页签/窄栏收藏/最近查看三处旧弹层已迁入并删除。拦截口径：**注册区域才拦**（组件 handler 自己 preventDefault，AppLayout 的 document 冒泡兜底监听见 `defaultPrevented` 即跳过，所以 Element Plus 组件内部的 contextmenu 行为不被误杀）；嵌套区域内层完全替换外层、不做合并；输入框只拦不弹（复制粘贴/撤销靠键盘快捷键）；「界面偏好」里有开关（`localStorage: cornerstone-ctx-menu`）可全站切回浏览器原生，关掉后注册区域的自定义菜单仍生效。items 支持 getter 形式（keepOpen 连点期间 disabled 实时重算）；右键是瞬时意图，**不改勾选与 current-row**。

### 滚动与铺满：外层不滚、铺满优先、区域自滚（必填，2026-12-26 定稿）

起因：列表配置编辑页与「全部功能」面板先后出现"整块外层一条纵向滚动条 + 内容上下留大片空白"，客户口径：**外面大的尽量不要加滚动，在里面加滚动；某一个区域面积大的时候在里面加滚动条；优先尝试尽量铺满，不能满足的时候再在区域加滚动条**。新页面、弹窗、面板、页签一律按下顺序决策，不要逐页自由发挥（与下节「页面纵向预算与分诊」并用：那是页面总高预算，这是滚动挂在哪一层）：

1. **先铺满再谈滚动**：外层给足高度，主区域用 flex `flex: 1 1 0; min-height: 0`（纵向）或 grid `minmax(0, 1fr)`（横向）吃掉剩余空间，多列/换行先榨干宽度。**主内容区不写死高度上限**——`min(calc(100vh - 210px), 700px)` 这类拍脑袋上限只会留出一条白边、再把内容逼进外层滚动；`max-height` 封顶内滚只留给次要小面板（弹窗内附表、只读块，见「页面纵向预算」D 型）。
2. **外层不滚**：页面壳、弹窗 `.el-dialog__body`、页签内容区、卡片外壳默认 `overflow: hidden`；标题 / 工具栏 / 汇总行 / 底部操作条 / 底部折叠预览条一律 `flex: none` 钉住，不跟着内容走。
3. **滚动只挂在会长大的那个区域**：表格体（`TableFillBox` / `el-table` 自滚）、树、目录列表、表单滚动区、画板。写法固定 `flex: 1 1 0; min-height: 0; overflow-y: auto`，滚动条因此落在该区域自己的边缘（不贴着窗口/弹窗外框）。参考 `ListConfigEditView.vue` 的 `.editor-tabs` / `.editor-pane` / `.pane-scroll`、`AllPagesDialog.vue` 的 `.all-pages-dir-main`。
4. **嵌套滚动防穿透 + 不许撑出横向滚动条**：内滚区域加 `overscroll-behavior: contain`；长文案（枚举名单、逗号/斜杠拼接的名字）必须允许折行（`overflow-wrap: anywhere`，或用带空格的 ` / ` 连接），横滚只留给宽表/画板。
5. **弹窗同口径（Teleport 的坑）**：全局 `.el-dialog` 已是 `display:flex; flex-direction:column; max-height: calc(100vh - 48px); margin: 24px auto`，`.el-dialog__body` 默认 `flex: 1 1 auto; min-height: 0; overflow-y: auto` 兜底。做成大面板的弹窗（`AllPagesDialog`）直接让 `.el-dialog` 铺满可用高度（`height: calc(100vh - 48px)`），body 改 `flex: 1 1 0; min-height: 0; display:flex; flex-direction:column; overflow:hidden`，内部各栏各自滚。**`el-dialog` 走 Teleport 到 body，弹窗根节点拿不到本组件的 `data-v` 作用域属性**——要命中弹窗根或它的 `.el-dialog__*` 内部节点必须写 `:global(.my-dialog.el-dialog …)`；写成 `.my-dialog :deep(.el-dialog__body)` 编译出的 `.my-dialog[data-v-x] …` 永远匹配不上（列表配置编辑页与「全部功能」都踩过，表现为"样式规则在，但完全没生效"）。
6. **多分组总览不要用「行高取最高组」的网格**：一行两组的 row-major 网格遇到「1 个页面的组」挨着「9 个页面的组」，矮组下方会空出一大片、整块内容被白白拉长（「全部功能 → 全部页面」原样）。用 CSS 多列 `columns: 240px 3; column-gap: 28px` + 子块 `break-inside: avoid`（列数跟宽度自动 3→2→1、列高配平、整组不拆，列优先阅读），别写死 2 列。
7. **验收**：1440×900 与 1600×1000（以及窗口缩到 1280 宽）各看一眼——① 页面/弹窗最外缘不出现纵向滚动条；② 出现的滚动条都属于某个内部区域，且该区域吃满了剩余高度；③ 没有"写死上限导致的白边"和"矮项被高项拉出的空洞"。

### 应用外壳：横幅 + 导航栏（方案 B，2026-09-25 落地；2026-12 横幅双档，默认轻量）

结构在 `AppLayout.vue`，样式在 `packages/core/src/styles/index.css` 的「外壳」段，令牌是 `--shell-bg` / `--banner-*` / `--nav-*`。三层，从上到下：

1. `.shell-banner`（**默认 44px 轻量档，可切 64px 经典档**，全站唯一一条深色带，`linear-gradient(105deg, brand-navy, brand-navy-2 46%, #2a5182)` + 44px 网格底纹）：两档共用同一份 `AppLayout` 与页签，只在「界面偏好」弹窗切换、**不改页签样式**；偏好存本机 `cornerstone-banner-mode`（`light` 默认 / `classic`）。
   - **轻量档（默认）**：左=品牌（`useBranding()` 的 `brandMark`/`brandName`，`brandTagline` 只挂在 title 提示上），中=当前页上下文一行（`.banner-crumb` 来路 + `/` + `.banner-title` 页名），右=`.banner-actions`（图标式全局搜索、图标式通知铃（`AnnouncementBell`）、28px 机构/校区胶囊、账号头像）。搜索与通知都是 28px 图标按钮，不带文字与 `kbd`；外观三档收进「界面偏好」弹窗。
   - **经典档（2026-12 增加，给习惯大横幅的人）**：64px，恢复品牌副标题、上下两行的来路/页名、带文字与 `Ctrl K` 的 240px 搜索框、横幅上的外观三档分段控件、34px 胶囊、账号姓名/角色常显、带「通知」文字的通知铃；≤1400px 搜索收成 168px 并隐藏 `kbd`，≤1200px 再把外观控件与姓名/角色收起（主题仍可在「界面偏好」弹窗里切），优先保住当前页与机构/校区。
   - 下面紧跟 1px `.banner-seam` 金色接缝。**深色只到接缝为止**，导航栏与内容区一律浅色，别再往横幅下面塞深色块。**横幅只承担品牌与当前页身份**：操作员的日常入口在左侧导航与页签，别再用一条大横幅占纵向空间。
2. `.shell-body` 是 `grid: var(--nav-col) minmax(0,1fr)`，`--nav-col` 由 `.app-shell.is-rail`（**68px，默认**）/ `.is-full`（232px）决定。**默认图标导航**：判据是横幅已经给出当前页与来路，那 232px 更该留给宽表。档位存 `cornerstone-nav-mode`，在「界面偏好」弹窗里切；`readStoredNavMode()` 只在值恰为 `full` 时才走宽栏，其余（含脏值）回落 rail。
3. `.app-main` 与导航列、横幅**直接拼合**（`margin:0`、无自己的边框/圆角，`padding:8px 8px 12px`），第一行是页签栏。2026-11-19 起不再是浮在 `--shell-bg` 上的卡片——外圈那条缝只占地方，客户明确要求"边边空隙不要了，完全合并上"。左右留白 2026-11-28 由 16 收到 8（见下一条）。
4. **内容区满出血，外壳不再限宽**（2026-11-28）：`.app-main > *` 不再有 `max-width:1680px`，宽度全部交给页面——1680 在 1920 屏上两侧各让出约 78px、2K 屏更多，工作台、课表与点名、列表页右侧都常年空一条，客户口径是"把所有的都贴住"。**需要收窄的内容由页面在自己的内容块上收**（如 `TimeSlotConfigForm` 的 880px），不要回外壳加统一定宽；新增页面默认就是满宽。
5. **账号下拉只留「身份 → 界面偏好… → 个人信息 → 退出登录」四行（2026-12 收敛）**：导航模式、横幅两档、主题三档、组展开策略全部收进「界面偏好」弹窗（`AppLayout.vue` 里 `preferencesVisible` 那个 `el-dialog`，原「菜单偏好」扩展而来），四组偏好同一处维护、同一句"仅保存在当前浏览器"。**不要再把这些偏好拆回下拉**——下拉塞到 13 行时客户原话是"这也太多了"；也不要为某一项偏好另起一颗顶栏按钮。弹窗里的切换即时生效、即时落本机（没有"保存/取消"），底部只留"关闭"；经典横幅上的外观三档与弹窗里的主题共用 `setTheme`，两处点哪边都要同步。

要守的口径：

- **`TableFillBox` 量到的是内容卡里页签行以下那一段**（轻量档：横幅 44 + 接缝 1 + `.app-main` 上内边距 8 + 页签行 28 + 页签下内边距 6 + 1px 分隔线 + 下外边距 8 = **96px chrome**；经典档只把横幅换成 64，chrome = **116px**）。2026-12 实测（1440×900，班型档案）：轻量档 `.app-content` **1356 × 792**、`TableFillBox` **1354 × 752**，经典档 **1356 × 772 / 1354 × 732**；1366×768：轻量 **1282 × 660 / 620**，经典 **1282 × 640 / 600**。**回归测量时按当次实测记，不要沿用旧数**。往横幅或页签行里加东西可以，**在它们下面再加一行不行**。
- **主操作区必须免滚轮**（客户反馈：有人的鼠标滚轮是坏的，反馈很不好）。纵向预算、页面分型与处置杠杆统一见下一节「页面纵向预算与分诊」，本页不再重复展开；本节只锁死**外壳的纵向占位**：往横幅或页签行里加东西可以，**在它们下面再加一行不行**。
- **悬停不是可达路径**：图标导航必须同时提供 `Ctrl/⌘+K` 全局搜索兜底（`layouts/NavSearchPalette.vue`，数据来自 `use-nav-model` 的授权页面，含分组与父级来路，空格分词全命中即匹配）。
- **图标窄栏 = 常用 + 收藏 + 「全部功能」面板（2026-11-27 改版，2026-11-28 定序）**：窄栏不再铺 `sys_menu` 分组，只放两段可直达的叶子页面——**常用**（成员取 `stores/tabs.ts` 的 `history`：最近点过的 6 个，最久没点的让位；**位置进去就固定**，新成员追加在末尾、其余不重排，顺序存本机 `cornerstone-rail-recent-order`）与**收藏**（`composables/use-favorites.ts`，在「全部功能」面板里点星加入，新的追加在末尾，上限 30，**可上下拖动排序**，排序结果就是 `favoritePaths` 的持久化顺序）。**常用不能按最后访问时间排**：每点一个页面整列就重排，图标在鼠标底下跳，客户原话是"跳来跳去看不懂"；频繁用的页面靠"不会被挤出去"留在常用里，而不是靠往上跳。`tabs.clear()` 清空历史后，下一次计算会把空顺序一并写回存储。同一页同时命中两段时只留在收藏段，避免窄栏挂两颗一样的图标；两段只存**路径**，名称/图标从 `useNavModel()` 的 `pageByPath` 实时取（后台改名、换图标跟着变），查不到（授权被收回）就不渲染。收藏存本机 `localStorage`，**退出登录不清**（浏览记录会清），换账号按当前授权过滤。窄栏里的页面**全是直达链接，没有二级页悬停浮层**——原设计"放上去弹框、有时候高有时候低、有的不弹"的客户投诉由此消除；**不要再往窄栏里加"父项 + 二级页浮层"的分组入口**，要加就走面板。**但每一项必须带 0 延迟的名称提示**（`el-tooltip`，`.rail-tip`）：不少菜单没配图标、回落图标长得一样，名字是唯一的辨识手段，用原生 `title` 要悬停约一秒才出，客户等不到。**收藏/取消收藏走右键**（`.rail-context-menu`，复用页签右键那套自绘浮层）：常用里右键"收进收藏"、收藏里右键"取消收藏"，点空白处或 Esc 收起。收藏段右键另有「上移 / 下移」（`moveFavorite`）——拖动排序不能是唯一路径，触控板不好拖、键盘用户用不了 HTML5 拖拽；菜单不自动关，可以连点挪多格。**收藏段内可上下拖动排序**：外层 `.rail-drag-item` 是拖拽命中区（锚点显式 `draggable="false"`，否则浏览器原生的"拖链接"会抢走手势），指针落在目标上半区插到它前面、下半区插到它后面，插入线用 `::before/::after` 画在外层（`.rail-trigger::before` 已被选中金条占用），拖回原位不画线；拖动中关掉 tooltip。**不做「把常用图标拖进收藏区」**——68px 的列里跨区拖拽难瞄准、和"点击打开"抢手势，收藏仍靠右键；发现成本靠「全部功能」面板顶部那句提示补。**「全部功能」入口钉在列首、显示切换钉在列底**（`.rail-head` / `.rail-tail`，都在滚动区 `.rail-nav` 之外）：找全部是导航动作，照着"往列首找入口"的习惯放最上面；图标/文字切换是显示偏好，留在列底不与业务入口争位置。**列高必须能压住内容**：`.app-nav` 是 `.shell-body` 网格的直接子项，网格项默认 `min-height:auto`，不显式写 `min-height:0` 的话常用/收藏一多整列按内容长高、溢出视口，`overflow-y:auto` 的 `.rail-nav` 永远轮不到滚动，列首的「全部功能」（`.rail-head`）与列底的图标/文字切换（`.rail-tail`）会被顶出屏幕。
- **「全部功能」是悬浮面板（`layouts/AllPagesDialog.vue`），不是整页**：整页会把人从当前工作里拽走、找完页面回去还得再点页签。宽 `min(1080px, 92vw)`、高吃满视口可用高度（`calc(100vh - 48px)`，工具栏/最近打开固定、左栏目录与右侧内容区各自内滚），全站弹窗已全局可拖动（`app.use(ElementPlus, { dialog: { draggable: true } })`）与右下角可缩放（`utils/dialog-resize.ts`），面板不自己实现拖拽。**数据必须与侧边栏同源**——`composables/use-nav-model.ts` 的 `pageGroups` 是"分组 → 页面"的唯一投影，面板、搜索面板（`searchablePages` = `pageGroups` 拍平）、窄栏的常用/收藏都从它取；**不许在组件里再按组名或路径写一份清单、也不要自己再遍历一遍 `navGroups`**（前端第二份导航事实源的老毛病，客户在「导航编排」改完就不跟着变）。版式两种、同一份数据（偏好存本机 `cornerstone.all-pages.view-mode`，默认目录式）：**目录式** = 左栏固定的分组目录（`全部页面` + 每组一行，只有左栏自己滚）+ 右侧内容区（占满剩余高度、内部滚动）——选中单组只列该组页面；选中「全部页面」用均衡多列（`columns: 240px 3; column-gap: 28px`，宽屏三列、窄下来自动退两列/单列，组块 `break-inside: avoid` 整组不被拆开）铺开，**不要用"行高取最高组"的网格**（矮组下方会被拉出一大片空白）；搜索时右侧拍平成单列结果（页名 + 组名徽标 + 星标，↑↓/回车选择）。**应用式** = 一块对齐网格的「桌面画板」：图标按分组顺序预铺（组色成簇），拖到哪放到哪（吸附网格、占用格交换），可隐藏进画板自己的「已隐藏」抽屉（只作用于画板），摆位与隐藏清单记本机（`use-app-board`）。组头是组色图标 + 组名 + 数量，颜色按分组顺序取色、**只染图标底不铺满整块**（颜色是纯表现层，**不在组件里按组名写死**，否则后台改名/加组就失配；夜档用 `:global(html.dark)` 把图标提亮、底色加浓，不另存一套色值）。**目录行/搜索结果的星标**平时半透明而不是完全隐藏（星标不出现就像坏了），点星收进/移出左侧收藏。空搜索时顶部给「最近打开」（`useTabsStore().history` → `pageByPath`，最多 6 个，授权被收回的静默跳过）；输入关键词后隐藏最近区，继续用 `matchesPageKeyword` 过滤。它没有 `sys_menu` 节点、不挂权限码、没有独立路由（原来的 `/all-pages` 整页已删除）。
- 机构与账号在深色横幅上做成**浅色胶囊**（`.banner-chip`，`rgba(255,255,255,.94)`），Element Plus 的 `el-select` 塞进芯片里并把 `.el-select__wrapper` 打成透明无边框——直接在深色背景上铺 EP 输入框永远调不清对比度，别改回去。
- 面包屑只装"来路"（分组 / 父目录），末级名已经在 `.banner-title` 上，**不重复第三遍**；顶层项自己就是组名时用 `Set` 去重（`crumbText`、`trailOf` 两处都要去重）。
- 横幅上的浅色文字统一走 `--banner-ink-dim`（alpha 0.8）。改浅之前先算对比度：底色取渐变里最浅的那一档 `rgb(42,81,130)` 叠加，正文要 ≥4.5。

### 页面纵向预算与分诊（免滚轮口径，2026-09-27 全站实测后定稿）

起因：现场客户**鼠标滚轮是坏的**，只能拖滚动条，"要滚轮才点到保存"被反馈"很不好"。所以纵向不是审美问题，是可达性问题：**全站按同一套判据分诊、同一套杠杆处置**，不许逐页吵。

**自测判据（一句话）**：鼠标进这一页，不碰滚轮能不能点到"保存 / 新增 / 提交"？能 = 达标；不能 = 要改，改动按下面的杠杆顺序走。

**预算（内容区 = `.app-content`，页签行以下那一段）**：

| 屏幕 | 预算 | 口径 |
| --- | --- | --- |
| 1440×900 | **752px（轻量）/ 732px（经典）** | **达标线**：主操作区一律排在这里（2026-12 实测，原 729px） |
| 1366×768 | **620px（轻量）/ 600px（经典）** | 允许差一行：保存按钮与它上一行的参数必须可见，再往下可以拖滚动条（2026-12 实测，原 597px） |

**页面只有四型，一型一条标准处置**：

| 型 | 长相 | 处置 | 参照 |
| --- | --- | --- | --- |
| **A 单主表页** | 按钮行 + 筛选 + 一张表 + 分页 | `TableFillBox` 吃满剩余，天然达标，**不再讨论** | 17 个页面已如此（教室/节次明细/教师/字典/用户…） |
| **B 表单/设置页** | 一堆参数，一次保存 | 标签与控件同行、分组横排；字段 >12 个分两栏；保存固定在表单尾 | `/time-slots` 的 `TimeSlotConfigForm` |
| **C 多件事堆叠页** | 主档 + 关系表 + 风险 + 另一张关系表 | **按"动作"拆页互跳**，每页一件事 | `/time-slots` ↔ `/time-slot-list`（V82） |
| **D 只读汇总页** | 工作台、总览、日课表、报表 | **允许滚，但每个块自己封顶**（定高内滚 / 只给前 N 条 + "查看全部"），首屏那块要能做出下一步动作 | `/schedule-completeness`、`/system/permission-overview` |

C 与 D 的边界判据是**"这几个块有没有非看不可的关联"**：改完主档马上要核对主讲 → 同页；只在"给某个学员打电话"时才看家长联系人 → 拆走。**不要因为"它们是同一张表的数据"就同屏**，那是后端视角。

**四级杠杆（省不出预算只许往下走一级，不许反过来）**：

1. **压排版**：标签同行、去掉重复行标题、矩阵行头压成单行、单元格 `padding: 2px 6px`（十行从 570 收到 330）——一般省 100~250px。
2. **收内容**：未选上游时**整卡收成一行提示**（空白卡照样占 48~195px）、长列表只给前 N 条 + "查看全部"跳转、动态区 `max-height` 内滚——省 150~700px。
3. **拆页不互跳**：真的两件事才拆。**`el-collapse` 折叠不算解决**（展开照样逼出滚轮，用户明确退回过一次）。**2026-12-03 起拆出的页面之间不再互跳**：入口统一由侧边栏菜单承担，页内只保留上游选择器与带当前行上下文的钻取（如学员行「在班」）；`router.push` 的工具栏互跳按钮一律不写。**菜单节点要一起授权**，只勾一边就是死链（写法见 V82：新页面节点挂读码、写码沿用既有按钮节点、`SELECT DISTINCT` 从兄弟节点带授权）。
4. 拆完还超 → 承认装不下，拆成两页、各自从菜单进入，而不是让用户在长页里找按钮。

**反复出现的毛病 → 统一处置**（同类一律同一改法，不要个别页先自由发挥）：

| 毛病 | 出现页 | 规则 |
| --- | --- | --- |
| 筛选栏控件挤成两行（140px） | `/classes` `/students` `/schedule` | 根因是档案下拉组件自带 `style="width:100%"`，在筛选栏里独占一行；宽度收在组件的 `.archive-select` 上（筛选栏 240px、弹窗表单仍 100%）。`FilterBar` 一行最多 4 个控件（`collapseAt`），第 5 个起自动折叠成「展开（N）」；折行说明这屏混了两类筛选，次级的那个该跟着拆走 |
| 卡片标题下又一行按钮、又一行说明 | `/classes`（三处）、`/campus` | 一屏每张卡最多 1 行标题 + 1 行按钮：**标题行只放标题与动态回显，按钮一律落在下一行的 `.table-toolbar`**（旧写法"主操作并进 `.education-table-head` 右侧"作废——那让 `/courses` 与 `/campus`、`/system/dicts` 长成两种样子，客户直接指认"没按规范"）。例外仍是"选中上游才长出来的工作区动作行"（班级主档），同行是为了不产生空行 |
| 标题离按钮一大截、按钮又顶着表格 | `/courses` `/campus` `/system/dicts`（2026-09-29 统一前） | 根因是每张卡自己写了一套 `gap`（16 / 12 / 卡片压根不是 flex 的 0），再叠 `.panel-title` 在 flex 行里那条 16px 下边距（行高被撑到 43px、标题比同排按钮高半截）。一律走 `--card-flow-gap`(12px)，**页面不许再覆盖 `gap`/`padding`**；按钮尺寸同理全站两档——卡内工具栏与行内操作用默认尺寸（高 32），`size="small"` 只留给弹窗表格行、树行内箭头一类密集控件（改前只有字典页用错） |
| 依赖未选的上游、空卡照样占位 | `/classes` 班级主档 / 家长联系人 | 未选中时不渲染整卡，给一行提示，选中才铺开 |
| 页面总高随数据量长 | `/schedule`（1414~2726）、`/dashboard`（3388） | 任何列表/明细块必须有 `max-height`，内部自己滚，页面总高不许被数据顶开 |
| 同一句上下文在每个卡头各写一遍 | `/campus`（三张卡各写「当前机构：X」）、`/classrooms` | 页面级信息（机构、来路、口径）只在页面按钮行右侧写一次；卡头 `.education-table-head` 只留卡标题 + 卡内动作。纯回显不了数据的开关（如校区页的「统计」展开条）直接删，它占一行却没有任何信息是别处看不到的 |
| 同类并列卡竖排 | `/campus`（曾 6 张 3606px，V85 拆走课程三张成 1156） | 同类卡两列并排；跨类（校区学期 vs 课程班型）必须换页。**两列并排时不要用 core 的 `.resource-grid`**，它给末张卡 `grid-column:1/-1`（整行铺开）又给表体钉 398px 十行保底，两张卡照它排反而装不进 752；页面自定 grid（参照 `/campus` 的 `.campus-grid`），并写 `grid-template-rows:minmax(0,1fr)`，否则行高由内容撑开、`TableFillBox` 量不到剩余空间。**并排不是目的，"同屏"才是**：辅助卡只有在"主表显示它 / 主表弹窗选它"时才同屏——V87 把 `/courses` 的班型卡拆成 `/class-types` 就是这条（课程表没有班型列、课程弹窗没有班型字段，班型的消费方是班级档案；两张卡并排各封顶三行、谁都看不全）。剩下的课程分类是课程表的列 + 弹窗下拉，所以留在同屏并独占整行补出备注列 |

**紧凑密度约定（2026-11-19 客户两轮反馈收口，新增页面一律照此写）**：

- **一行能说完的就不许两行**：分区/卡片头的标题与动态回显排在同一行（`align-items:baseline`），容器放不下用 `white-space:nowrap + text-overflow:ellipsis` 截断并给 `title` 兜全文——**不许为了放动态回显折行**；静态说明已收进帮助弹窗，不再参与这一行的排版。`/schedule`（课表与点名）的「今日执行分区」就是反例改完的参照。
- **空态不许独立成块**：表格空数据一律走 `el-table` 的 `:empty-text`（文案写在表体中央，加载中传 `''` 防闪烁），表格外**不再渲染单独的空态行**；非表格列表/卡片用一行小字（`padding:2px 0`、12.5px），不许再铺一条带底色的横幅。
- **表格不再套第二层卡**：`.app-main` 已是整块白底内容区（`margin:0`、无边框/圆角），列表页的 `.panel-card.education-panel` 与 `/courses` 的分类卡 `.course-category-card` 一律去边框、圆角、阴影并 `padding:0`，表格与上方工具栏同轴；**新增页面不要再用 `panel-card` 把表格圈起来**。
- **控件按场景分档**：手写页面的工具栏/筛选栏按钮与输入框 **28px**、分页条 **26px**、弹窗表单与正文 **32px（EP 默认）**；`ConfigurableList` 的工具栏与查询面板按方案 A+ 统一 **32px**（2026-12-27，作用域限定在 `.configurable-list-toolbar` / `.configurable-list-query`，不改手写页面 28px 口径）；`size="small"` 仍只留给密集的行内控件。新加的工具栏控件若用了默认尺寸而不在对应档位，就是这一条没遵守。
- **统计卡不做大块**：`.stat-card` 只有紧凑一档（`padding:8px 12px`、标签与数值同行、数值 20~22px、说明整行 12px），整卡约 55~60px；统计条是辅助信息，不许再按 30px 数值 + 20px 内边距铺成 110px 高的卡片，也不要为某个统计页单独放大（页面级覆盖同样走这一档）。
- **自测线**：1440×900 首屏必须看到表头 + 至少 4~5 行数据；按钮行、筛选行、空态行这些"页面外壳"合计不许超过 2 行高度。超出先按四级杠杆压排版，不要先动表格行高。

**量高探针**（内置浏览器只有 568×553 的可视面，没法真开 1440 窗口）：`evaluate_script` 注入 `.app-shell{width:1440px !important; height:900px !important} body{min-width:0 !important}`，此后 `.app-content` ≈ **1356×792**（即 1440×900 的内容区，2026-12 外壳收窄后复测）。**别用 `html{zoom}` 放大模拟**——zoom 只放大布局盒，媒体查询仍按未缩放的 `window.innerWidth`（568）判定，于是 core 的 `@media (max-width:1280px)`（`.education-table-head` 折成竖排、`.dashboard-grid` 收成两列）与页面自己的窄屏档全部命中，量出来的总高全是"降级版式"，比真实 1440 高一截（`/classes` 曾被这个假信号量成 1140px 的两卡行）。**代价：强制宽度后媒体查询依旧按 568 判定**，所以被这些窄屏档改过版式的块要额外用 `!important` 把宽屏那档的规则原样补一遍再量（`/classes` 要补 `.education-table-head{flex-direction:row}`、`.class-profile-grid{两列 + max-height}`、`.class-profile-summary{三列}`）。**要补的断点不止 1280**：core 的 `.resource-grid` 在 `@media (max-width:1400px)` 收成单列，V85 量 `/campus` 时没补这条，三张卡量成 1742（单列），补上两列才是真实的 1156。凡是量多列卡片页，先把 `.resource-grid{grid-template-columns:repeat(2,minmax(0,1fr)) !important}` 加上（页面自定的 `.course-aux-grid`/`.campus-grid` 同理，它们各自还有 `≤1280`/`≤1400` 的单列档，不补就会把并排卡量成竖叠、总高虚高 350px 以上）。**同理，按钮行的右端对齐也要补**：`.table-toolbar > .note-hint`/`.education-table-head > .note-hint` 的 `margin-left:auto` 与 `.education-table-head{flex-direction:row}` 在窄屏档里被改成 `margin-left:0` + 竖排，不补 `!important` 就会量成"问号说明没贴右端"的假缺陷（2026-09-28 这两条各骗过我一次）。另外四条陷阱：① `getBoundingClientRect()` 与 `offsetHeight` 同一坐标基准，别再叠 zoom；② `evaluate_script` 有 **15 秒超时**，一次最多跳 2~3 个路由、每页等 1000~1200ms，循环更多页就分批调用；③ 取路由用 `document.querySelector('#app').__vue_app__.config.globalProperties.$router`，`router.push()` 是 SPA 跳转（keep-alive 与探针样式都保得住），`navigate_page` 是整页重载（会话与缓存全清）。④ **这个内置浏览器页的 `document.visibilityState` 恒为 `hidden`，`ResizeObserver` 回调与 `requestAnimationFrame` 一次都不跑**（实测 `{roFired:false, rafWorks:false}`）。因此两种"看起来是 bug"的现象不必去修：`TableFillBox` 在探针里停在首次同步量到的尺寸、盒子里的 `el-table` 高度比盒子小一截（V 型布局变了也不会重测），以及 `el-dialog` 点了取消后遮罩仍留在 DOM（Vue 的过渡要 nextFrame，rAF 不回来，离场动画卡住）。**判据：一律读组件 `setupState` 或查库确认真实状态，别拿 DOM 上的动画残留当功能坏了**（`section.__vueParentComponent.setupState` 在 dev 构建可直接取）。测完移除探针 style 节点。

**现状基线（2026-09-28 复测；2026-11-21 V109 后 `/enrollments` 下线，达标页数由 25 降为 24；V201 下线 `/campus-accounts` 后为 23，回归时对照）**：2026-12 外壳收窄后预算升为 752/620（经典横幅两档各减 20：732/600）；下列各页的 729 是页面在旧口径下的实测总高（页面本身未改，轻量档仍在 752 内），回归时按新预算对照。达标 23 页 = `/classrooms` `/time-slots` `/time-slot-list` `/teachers` `/scheduling` `/schedule-completeness` `/announcements` **`/courses` 729（V87：班型卡拆走，课程分类卡独占整行 = 229、主表 480，表体 245≈6.8 行；2026-09-29 两行表头 + 统一节奏后为 分类卡 271、主表 440、表体 200≈4.5 行，整页仍 729）** **`/class-types` 729（A 型单主表，表体 603≈16 行，9 条班型一屏看全）** **`/classes` 240+309→729（档案两卡封顶 280）** **`/class-roster` 729（V109 起报名并入本页，新增入班即报名）** **`/students`（学员档案）729（V84 把原来 1401px 的三张主表拆成两页，家长联系人进抽屉；V109 起报名页下线，本页行上「在班」跳名册）** **`/campus` 729（校区与学期两卡两列并排，页面自定 `.campus-grid` 绕开 core 的 398px 十行保底）** + `/system/` 的 users roles menus dicts config data-sources invitations list-configs operlogs permission-overview。超预算 3 页 = `/dashboard` **3144**、`/schedule`（课表与点名）**1434**、`/system/institution` **1155**（最后这页只有一个保存，按 D 型豁免）。`/classes` 与 `/class-roster` 在 1366×768（预算 620）仍差约 110px，与时段模板页同档：一屏要放筛选 + 两卡 + 主表，砍到 620 就得把风险卡收进弹窗，暂不做。**同日按「按钮行 → 筛选行 → 表格」重排了 10 页**（公告中心、课程档案、校区与学期、教室、时段模板、节次明细、教师档案、排课管理、课表与点名、课时完成度 + 工作台），全站已无右端按钮；`core/styles` 的 `.page-toolbar-filters`、`.page-toolbar-actions` 两条随 `.table-filters` 一起成为无引用样式（`.table-filters` 为下游兼容保留，这两条本仓库与 achievement 均无使用方，已删）。

### 外观档与配色令牌（明亮 / 夜晚 / 跟随系统）

状态源只有一份：`packages/core/src/composables/use-theme.ts`（模块级单例，`import` 即按本机存档把 `html.dark` + `color-scheme` 刷上，不等组件 `onMounted`，所以首帧不闪）。登录页与外壳读的是同一个 `isDark`，切档内外联动。要守的：

- **取色一律走令牌，业务页不许写死浅色字面量**。`:root` 里那组语义令牌在夜档整组翻：`--page-bg` / `--shell-bg` / `--card-bg` / `--subtle-bg` / `--hover-bg` / `--tint-bg` / `--surface` / `--nav-*` / `--text-primary|-secondary|-muted|-faint|-strong` / `--tint-ink` / `--accent` / `--border` / `--line` / `--shadow-*` / `--table-*` / `--soft-{warn,danger,success,info}-{bg,ink}`。写死 `#fff`、`#fdf3cf`、`#64748b` 这类值，夜档要么是白块要么是深字压深底，**软色状态块尤其要走 `--soft-*-bg` + `--soft-*-ink` 成对取值**。
- **两组常量故意不随主题翻**：横幅的 `--banner-*` / `--chip-*`（深色带上的浅色胶囊，翻了就成"深底深字"），认证页的 `--login-*`（自己有明暗两套，靠根上的 `is-light` 覆盖）。新增样式别挪用这两组，也不要给它们加 `html.dark` 分支。
- **`html.dark` 覆写 EP 的引入顺序是硬约束**：`frontend/src/main.ts` 里 `element-plus/theme-chalk/dark/css-vars.css` 必须**早于** `@cornerstone/core/styles/index.css`。同为 `html.dark` 选择器时靠后者取胜，调个顺序暗色就整片回落成 EP 的纯灰皮。
- **夜档的实心主按钮是"亮蓝底 + 近黑字"，而且必须限定在 `.app-shell` 内**：单个主色不可能同时满足"白字压在实心主色上 ≥4.5"和"主色当文字压在深卡上 ≥4.5"（要 L≤0.183 与要 L≥0.232 互斥），夜档里主色当文字的地方更多，所以主色提亮、实心按钮反过来压深字。认证卡的主按钮自带 `--login-*` 深蓝渐变（两档都是深底白字），漏掉 `.app-shell` 限定会把它的字也压成近黑。
- **新增 `html.dark` 下的语义令牌时，同时检查 `:root` 有没有对应项**；只在一处写等于另一档拿到 `unset`。改配色后自查：内置浏览器无可视表面，用 `evaluate_script` 遍历文本节点、按 `getComputedStyle` 沿父链叠出有效背景算 WCAG 相对亮度比，`14px` 以下要 ≥4.5（`.is-disabled` / 占位符 / 灰字这类非活动组件按 1.4.3 豁免）。

### 列表页与表格视图统一规范

- **表体高度用 `TableFillBox`**（`packages/core/src/components/TableFillBox.vue`）：它自量容器高度、以**真实像素**传给默认插槽的 `:height`。手写页面的表格包一层 `<TableFillBox v-slot="{ height }">`，配置化列表已内置。**不要再给主列表传 `height="100%"`**：Element Plus 会把 `.el-table__inner-wrapper` 锁成 `bodyScrollHeight`，而父链只有 `min-height`（百分比按 auto 解析），结果是一两行数据时表体缩到内容高度、横向滚动条贴在最后一行下面而不是列表底部。弹窗内/Tab 叠放的次要表格继续用 `utils/table-view.ts` 的 `TABLE_VIEWPORT_MAX_HEIGHT`（6 行）/`TABLE_STACK_MAX_HEIGHT`（10 行）封顶。
- **主列表默认每页 20 条**（2026-11-28）：表体被 `TableFillBox` 拉满视口后，1440×900 一屏能放 19 行左右，每页 10 条会在下半屏留一大片空表体（现场观感是"表格没铺满"）。主列表的 `page-sizes` 统一 `20/50/100/200/500/1000`（后端 `PageQuery` 的 `@Max` 同步放宽到 1000，2026-12-07）；弹窗内与卡内次要表（`SchedulePlanListDialog`/`ScheduleRuleListDialog`/校历面板一类）保持 10，它们本来就按 6~10 行封顶。配置化列表的 `page_size` 存在 `sys_list_config`，默认值改动要双轨迁移（教培 `V126` + core `V125`，只改仍停在 10 的行）。
- **宽表的读行定位（不开斑马纹）**：主列表一律 `border row-key="id" highlight-current-row`，并把身份列（通常是第一列）`fixed="left"` 固定，滚动看后面列时行身份与当前行不丢。**不加 `stripe`**——表头全站固定居中之后，竖线（`border`）已经把表切成一格一格，再叠斑马纹就成了小房间格纹，排课页那种 9~12 列的宽表最明显；行节奏交给「悬停整行 + 当前行左边线」这两条更强的信号。判据：**同一张表要么靠竖线读列、要么靠斑马读行，不要两个都要。** 配置化列表走 `ListColumnConfig.fixed`（`'left'|'right'`，对应 `sys_list_config.columns_json` 的 `fixed` 键），列表配置编辑器有「固定列」下拉，后端 `ListConfigServiceImpl.validateColumn` 只放行 `left`/`right`/不填。
- **数据格对齐（按列语义自动推导，2026-12-27 方案 A+ 定稿）**：表头全站固定居中（`styles/index.css` 那条 `th.el-table__cell { text-align:center }`），对齐只作用于数据格。`ConfigurableList` 用 `resolveColumnAlign(column)`（`components/ConfigurableList/columnAlign.ts`）：**显式 `align` 优先**；缺省按列类型自动推导——`dict`/`map`/`boolean`/`tags`/`datetime` 居中，数值类 `renderer`（`amountCurrency`/`fileSize`）右对齐，其余文本左对齐。**纯文本数值列**（如组织页的「层级」「排序号」）无法从类型推导，必须在 `columns_json` 显式写 `"align":"right"`（组织页示例见 core `V192` + 教培 `V225`）；标识符（id、手机号、微信号、编码、学年）保持默认左对齐；操作列固定 `align="center"`，首列数据格略加粗。列表配置编辑器的「对齐」下拉是「跟随类型（自动）」+ 强制左/中/右覆盖，预览与真实列表同口径。手写页面直接在 `<el-table-column>` 上写 `align`（量值 `right`、操作 `center`）；后端 `ListConfigServiceImpl.validateColumn` 只放行 `left`/`center`/`right`/不填。
- **勾选列按需打开，数据格单选、复选框多选（2026-12-05）**：只有 `page_json.selectable=true` 的资源才渲染 `type="selection"`，用途是工具栏的编辑/删除/启停与批量动作（见「常用操作上移工具栏」）；只读、无批量动作的表不要加，更不要个别页面手写勾选列。点击分工：**数据格 = 只选这一行（替换现有勾选）**，单行编辑/启停/删除不用再瞄准 44px 复选框，再点已唯一选中的同一行保持不动，取消走复选框或「清空」；**复选框/勾选列 = 增删多选**，整格（44px × 整行高，含方框外的空白处）都是点击区，不用瞄准 14px 的方框（Element Plus 在复选框上 `stopPropagation`，`ConfigurableList` 在根节点捕获阶段统一处理整格点击、锚点与 Shift）；**Shift+点击（数据格或复选框）= 从锚点整段替换连选（不是追加）**，两端行须可勾选，区间内不可勾选行自动跳过。多选被单击替换时弹「原 N 行勾选已取消 · 撤销」（只恢复仍在当前页且可勾选的行），工具栏右侧常显「已选 N 行 · 清空」。操作列（含业务注入的 `row-extra`）、行内按钮/下拉/复制不参与勾选；拖选单元格文本复制（mouseup 补发 click）也不改勾选；`rowSelectable=false` 的行不响应且不给手型光标；双击只按第一次点击处理。勾选列复选框整格居中（core 表样式统一表头与表体，44px 列宽足够），不要再按单元格左对齐或额外加内边距。**树表例外**：`page_json.tree=true` 时只保留原生复选框与行点击单选，整格点击勾选、Shift 连选与「撤销替换」关闭（见「树表模式」）。
- **按钮配置三个维度各管各的（2026-12-27 方案 A+，`ConfigurableList`）**：`position` 管位置（`toolbar` 表格上方 / `row` 行内操作列）；`group` + `groupLabel` 管工具栏分区；`buttonType` 只管样式。工具栏分区：`primary` = 最左独立主操作按钮（可多个、不合并，建议 ≤2 个）；`inline`（缺省）= 连续动作合并成连体按钮组（1px 分隔、各自独立禁用）；其他任意键 = 下拉菜单分组，菜单名取 `groupLabel`（缺省回退字典名→`more`→「更多」→键名），组按首次出现顺序排；**菜单分组的候选键与显示名收在系统字典 `list_action_group`**（条目名=菜单名、条目值=分组键，项目按业务在字典页维护，不写死在编辑器代码里；教培起步条目 business/teacher/more 见 app V226，core V193 只建空槽位——底座禁含教培名词）；`position=row` 忽略 `group`。`buttonType`：`primary` 实心蓝、`default` 白底描边、`text` 文字、`danger` 危险——`danger` 随容器自适应：primary 独立按钮实心红、inline 连体组危险幽灵（白底红字、悬停红底红描边）、菜单分组红色菜单项、行内红色文字。`selectionMode` 只控制启用/禁用与原因提示，**不参与分组**；`featureKey` 是唯一鉴权字段，无权限按钮直接不渲染。后端 `ListConfigServiceImpl.validateActions` 校验 `group` 非空 ≤32 字符、`groupLabel` 非空 ≤16 字符且仅用于自定义分组、同组 `groupLabel` 必须一致。列表配置编辑器（`ActionEditor`）在表格与右侧详情提供「分区」「菜单名」编辑，预览按分区模拟工具栏。
- **表格上方的顺序固定为「按钮行 → 查询区 → 表格」**：`ConfigurableList` 按钮行 `.configurable-list-toolbar` 左侧按上述分区渲染，右侧工具区依次是勾选回显胶囊（已选 N 行 · 清空）、列设置图标、帮助图标（有 `note` 时）、圆形刷新；手写页面仍是 `.table-toolbar`（按钮靠左）+ 动态回显靠右。**按钮不许出现在行右端，也不许塞进查询区的操作按钮组**；**静态口径说明不许常驻按钮行**，一律收进 `PageHelpDialog`（见下条）。一屏多表的页面每张表各有一组表头，**卡内固定两行**：`.education-table-head` 只放标题（+ 靠右的动态回显/问号说明），按钮另起一行 `.table-toolbar`（`.education-table-head` 是 `justify-content:flex-start`，不许用 `space-between` 把按钮顶到右边）。**按钮不许与标题同行**（2026-09-29 客户口径：`/courses` 的「新增分类」贴在标题右边被指"没按规范"）；唯一例外是"选中上游才长出来的工作区动作行"（班级主档一类），它同行是为了不产生空行。
- **工具栏只放「留在本页」的动作（2026-12-03 定稿）**：跨页动线交给侧边栏菜单与上下文钻取，**工具栏里的 `router.push` 互跳按钮（「班级档案」「分班与名册」「查看课表」「节次明细」一类）一律删除**。按钮行内容：主按钮 `type="primary"` 排最前（新增/编辑/删除/导入/导出/统计开关/**打开弹窗**的入口），随后是本页的其它动作；**「帮助」按钮紧挨圆形刷新左侧**（`ConfigurableList` 里为帮助图标按钮，位于列设置图标之后），圆形刷新固定在按钮簇末尾。三条推论：① **每页都必须有圆形刷新**，包括 `ConfigurableList`（刷新按钮写在它的 `.table-toolbar` 里，绑 `fetchPage`，所以配置化列表页的按钮行恒渲染）与只读页（权限总览、表结构字典、单据血缘、接口链路等）；② **弹窗入口算"留在本页"，与帮助按钮同侧**（`模板维护`/`周期计划`/`排课规则`/`一键补排`）；③ 行内操作列的**带上下文钻取保留**（学员行「在班」→ 名册带 `studentId`、完成度行「去补排」→ 排课带班级/日期/节次），它们是"这一行的下一步"，不是页面级跳转。例外仍是「选中上游才出现的工作区动作行」（时段模板的生成/保存、校历面板）与弹窗内工具条——它们不进按钮行这套排序，但**内嵌面板自己的刷新按钮保持原样**。
- **筛选栏统一用 `FilterBar`（手写页面）与查询面板（`ConfigurableList`，2026-12-27 方案 A+），只有按钮触发查询**：手写页面继续用 `packages/core/src/components/FilterBar.vue`——一行内左=筛选控件、右=「查询」「重置」；`@change`/`@clear` 一律不许绑查询，输入框只保留 `@keyup.enter`；`resetFilters()` 清空本页控件后立即生效并保留分页 size；超过 `collapseAt`（默认 4）个自动收成一行、给「展开（N）」。`ConfigurableList` 的查询区不再用 `FilterBar`，改为自带 `.configurable-list-query` 查询面板：单行过滤条布局（2026-12-27 二次调整，label 与控件同行省纵向空间）：最左「查询方案」下拉（默认方案；我的常用方案/保存方案/管理方案为二期占位，点击提示规划中），与字段区只留空隙不加竖线（字段换行时不会悬挂孤立分隔线），查询/重置靠右、放不下时整组换行仍右对齐；字段 label 在控件左侧同行展示（13px 次要色），**控件统一 200px**（`keyword` 仍带搜索图标但不加宽；区间控件要放下两个日期放宽到 320px，自定义插槽同 200px），放不下自动换行；**查询/重置是 32px 方形纯图标按钮**（查询=放大镜 primary、重置=刷新，靠 `title`/aria-label 说明含义，2026-12-27 起按钮里不放文字）；**展示条数按宽度自适应**：先量「方案入口 + 查询/重置按钮组(含展开入口)」的实占，剩余宽度按字段宽（label 用 canvas 实测 + 控件定宽）逐个累加，放不下的收进「展开更多筛选（N）」（入口在按钮组右侧竖线后），面板宽度变化经 ResizeObserver 实时重算，量不到时兜底 4 个；条件只由查询按钮/输入框回车触发，`@change`/`@clear` 仍不自动查询；已生效条件以可移除 chips 展示（基于最近一次真正查询的快照，移除单条或「清空全部」会重新查询）。`queryFields` 的 `type=custom` 插槽（`#query-<modelKey>`）保持原协议。整页级开关（统计条展开）与页面跳转按钮同在按钮行；卡片内搜索框不挂标题右侧（`.panel-head-actions` 已删）；行内操作仍在操作列用 `.table-actions`，不参与本条。另有第三类保持原位：**选中上游才出现的工作区动作行**（时段模板的 生成/添加节次/保存），它们不是列表的查询条件，跟着自己的表走。
- **上游选择器本身也不进 `FilterBar`，而且必须「选中即载入」**：它回答的是"我要编辑哪一个"，不是"筛掉哪些行"。塞进 `FilterBar` 就意味着要点「查询」才生效，而点之前编辑器里是**默认参数 + 空网格**，客户会读成"这个模板底下没有节次"、于是又新建一个模板（`/time-slots` 的现场反馈就是这么来的，已改成下拉 `@change` 直接载入，整页没有查询条件也就不再渲染 `FilterBar`，形态是「按钮行 → 选择器行 → 编辑器」）。**`/classes`（班级档案）同一个毛病**（2026-11-24 改）：班级下拉原来在 `FilterBar` 里，选中后 `classId` 已变但档案还没请求，空态只有"没选/取不到"两档，于是立刻报"班级 X 的主档暂时取不到，可能已被删除"，还要再点一次「查询」才载入。现在同样移到按钮行下的选择器行、选中即载入；**空态必须分三档说**（未选 / 正在载入 / 真取不到并带原因），"还没请求"不许读成"班级被删了"。配套的口径：**还原出来的网格要说清来源**，已存过节次显示节次数与「改动点保存生效」，没存过就显示"这是按参数生成的、点保存才写入"——不能让"草稿"和"空"长得一样。
- **标题与条数都不重复展示**：横幅左侧的大标题显示的就是当前菜单节点名（`AppLayout.vue` 的 `.banner-title`，原来的 `h1.page-title` 已随多页签删除），所以**以页面为单位**判断——一屏只有一张主表的页面不渲染 `.panel-title`（连同空掉的 `.education-table-head` 一起删，配置化列表页由 `ConfigurableCrudPage` 统一不渲染）；一屏并排/叠放多张表的页面每张表必须保留标题作区分（校区页两张卡、课程档案页的两张辅助卡 + 主表、学员页三张表、时间段编辑器的两个面板都是）。条数全站不显示：分页表看分页器的总数，不分页的表都是刻意选定的小体量表（判据见「前端 / 小程序约定」分页条目）。`.panel-count` 类已删，唯一例外是编辑器里的规模回显（如时间段"N 个节次 × M 天"），那种要并进 `.education-context-text` 而不是复活计数类。`page_json` 的 `title`/`showCount`/`countFormat` 三键随之前端渲染一起删除（V49 清存量），**界面不渲染的配置键一律不留**。
- **卡内纵向节奏只有一个数：`--card-flow-gap`（8px，`core/src/styles/index.css` 的 `:root`；2026-11-19 由 12px 收紧）**。标题行 → 按钮行 → 筛选行 → 表格，每一步都用它，`.education-panel` 与 `.resource-card` 的 `gap` 都指向这颗 token。页面**不许再自己写 `gap:` / `padding:` 覆盖**：2026-09-29 统一前 `/courses` 的分类卡自带 `gap:12 + padding:14 16`、`/campus` 用 16、`/system/dicts` 的两张卡干脆不是 flex（工具栏与表格贴死、标题却又自带 16px 下边距），三页三种节奏，客户看到的就是"有的页标题离按钮一大截、有的页按钮顶着表格"。配套一条：`.education-table-head > .panel-title { margin-bottom: 0 }`——`.panel-title` 那 16px 下边距只属于"标题自己就是卡片首行"的静态块，放进 flex 行会把行高凭空撑到 43px、标题还比同排按钮高半截（这一条同时修掉了 `/classes`、`/schedule` 那种"标题与按钮不在一条线上"）。
- **弹窗的位置与尺寸不写在模板里**：全站 `el-dialog` 由壳工程 `src/main.ts` 统一开 `dialog.draggable`（拖标题移动），右下角拖拽改尺寸由 `packages/core/src/utils/dialog-resize.ts` 全局接管（按坐标认右下角 16px 热区，抓手样式是 core 的 `.el-dialog::after`）。**新增弹窗不要再单独写 `draggable`，也不要自己实现缩放**；全屏与 `align-center` 弹窗不参与缩放。拖拽后的尺寸写成弹窗元素的内联 `width/height/margin-left`，Element Plus 关闭弹窗只是隐藏、不销毁元素，所以同一实例重开会保留上次尺寸；`destroy-on-close` 的弹窗会回到模板尺寸（无持久化，本机刷新即重置）。
- **按钮尺寸按场景分档（2026-12-27 方案 A+ 更新）**：手写页面的工具栏（`.table-toolbar` / `.page-toolbar` / `.education-table-head`）与 `FilterBar` 里的按钮、输入框统一 **28px**（由 core 样式收口，页面不要再自己写高度），分页条 **26px**，弹窗表单与正文用 **默认 32px**；`ConfigurableList` 的工具栏与查询面板统一 **32px**（作用域限定 `.configurable-list-toolbar` / `.configurable-list-query`，含按钮、输入框、选择器、日期控件）；`size="small"` 只留给弹窗表格行、树行内上下箭头这类密集控件。行内操作用 `.system-operation-group` 包一层。新增工具栏控件若用了默认尺寸而不在对应档位，就是没遵守这条。**上游选择器行也是 `.table-toolbar`**（见上一条），所以 core 的 28px 口径必须同时覆盖里面的选择器/输入框——2026-11-24 前只收了按钮，`/time-slots` 与 `/classes` 的选择器行会比上一行按钮高 4px（`el-select__wrapper`/`el-input__wrapper` 已并入 `.table-toolbar` 的同一组规则）。
- **配置化列表的舒适密度、列设置与空结果态（2026-12-27 方案 A+）**：`ConfigurableList` 默认舒适密度——表头 40px、数据行 44px、单元格左右内边距 12px（作用域 `.configurable-list`，手写页面沿用全局紧凑档）；表头仍全站固定居中，首列数据格略加粗。工具栏右侧「列设置」图标打开浮层，可按列勾选显示/隐藏；**首列与 `status` 列锁定不可隐藏**，隐藏只影响当前页面展示、不改 `columns_json`，重新加载配置时复位。表格空态用 `el-empty`，当存在已生效查询条件时文案为「没有符合条件的数据」并给「清空筛选条件」按钮（调用 `resetQuery`）；条数仍只由分页器展示，查询面板不重复显示总数。
- **说明文案落点与口径（2026-12-03 改版）**：**静态口径说明一律收进页面「帮助」弹窗**，用 core 的 `PageHelpDialog`（`packages/core/src/components/PageHelpDialog.vue`，props：`title`、`sections: {title, text?, items?}[]`、`width`），按钮行放一颗「帮助」按钮（紧挨圆形刷新左侧）。原来常驻在 `.table-toolbar` / `.education-table-head` 右侧的 `.education-context-text` 静态句，按小节迁进弹窗后删除——这类"培养使用习惯"的说明用户用熟后不再需要，常驻每天占一行且会随页面改动过期。**动态回显不是文案**——"当前机构：X""当前校区：Y""当前模板：Z""当前范围：W"是数据，**必须保留**，仍用 `.education-context-text` 落在按钮行右侧（`styles/index.css` 的 `.table-toolbar > .education-context-text { flex:1 1 auto; min-width:0; text-align:right }`）。**这一屏一颗按钮都没有**时（只读表），帮助入口用 `FilterBar` 的 `#extra` 挂一个 link 按钮（如操作日志），`#extra` 不再放说明文字。`NoteHint` 仅保留给**需要与本表逐格对照**的长口径（悬停展开、不占常驻行，如课时完成度的统计口径），能独立成段的一般说明优先进帮助弹窗。配置化列表由 `ConfigurableCrudPage` 把 `page_json.description` 作为 `note` 传给 `ConfigurableList`，后者渲染成「帮助」按钮打开弹窗（`description` 支持换行分段），宿主页面不再自己铺一行。口径：**只写"不看就会用错"或"改完怎么生效"**，例如"删除学员会连带影响在班记录""保存后需重新登录生效""敏感信息已脱敏展示"。删掉的是两类：把按钮名字复述一遍的（"支持创建、编辑、启停"）、以及功能说明伪装成指引的（"邀请码供新账号自助注册；激活码供预建账号自设密码启用""维护全局字典类型与条目"）。
- **列表排序（单列，全站口径）**：判据是"**该列只展示一个字段 ∩ 后端白名单里有这个键**"，两者缺一就不加表头箭头。列在展示但后端白名单没有——**扩白名单，不搞页面特例**（如 `lessonWeekday`、排课规则的 `remark`）。
  - **后端**：分页查询 DTO 一律 `extends PageQuery`（自带 `sortField`/`sortOrder`）。新接口优先在实体字段上标 `@QueryField`（`cornerstone-core` 的 `common/model`），Service 用 `QueryDefinition.of(Entity.class)` 后调 `apply(QueryWrapper, query)`，conditions 与排序一次应用；列名由 `@TableId`/`@TableField`/驼峰推导，客户端字段名只当白名单键。**默认序不再在 Service 手写**：客户端未传 `sortField` 时，框架自动按 `createdAt DESC`（实体没有该字段则主键 DESC），绝大多数"新在前"的列表零代码；只有例外顺序才在字段上标 `@QueryField(defaultSort = QueryField.SortOrder.ASC/DESC)`（同一实体最多一个，且该字段必须 `sortable()`）。显式 `.defaultSort(...)`/`.stableSort(...)` 仍保留，用于覆盖注解或指定稳定列，但一般不需要。**默认序优先级：客户端表头排序 > 列表配置 `page_json.defaultSort`（前端显式下发）> 实体注解 > 框架回退。** 底座系统设置/注册凭证/文件等列表已迁到注解式（`QueryDefinition` + `QueryWrapper`，服务里不再维护字段/排序白名单）；教务、组织等带 Lambda 守卫或联表子查询的存量接口继续持有 `Map<String, SFunction<T, ?>>` 并调 `PageSortSupport.apply(wrapper, query, sortableMap, Entity::getId)`；`PageSortSupport` 也有字符串列重载供 `QueryDefinition` 使用。返回 `false` 表示"客户端没排序"，调用方继续走自己的默认序。客户端字符串只当白名单的键用，**绝不拼进 ORDER BY**；主键兜底 tiebreaker 保证同值行分页不重不漏。`PageSortSupportTest` 拦住非白名单字段与非法 `sortOrder`。**新增分页接口不接某条链路 = 静默不能排序**（表头点了没反应，前端也不知道后端缺白名单），落库前自查调用数是否等于 `extends PageQuery` 数。报错文案把可选值列出来（`不支持的排序字段：X，可选值：a、b、c`），操作员不用猜。
  - **前端**：服务端分页表用 `sortable="custom"` + `composables/use-table-sort.ts`（`useTableSort`，'descending'→'desc' 的映射、无序时不传参、`clearSort()` 回调三件事只写一份），请求参数展开 `...sort.sortParams()`；**插槽列也要写 `prop`**，否则 `sort-change` 的 payload 拿不到字段名。**配置化列表（含 `paged=false` 全量数组模式）一律走后端排序**：全量模式只是不翻页，表头仍是 `sortable="custom"`，排序参数随数组接口下发（见下条「整表开放查询」）；后端数组接口须接 `ConditionQuery` 并按白名单排序，否则点表头会 400。手写的一次性全量加载小表（课程档案页的分类卡、班级详情三张表、日课表）仍用 Element Plus 原生 `sortable` 走本地比较，**不发请求**（列表配置管理页已改为服务端分页 + 左树范围查询，排序走 `sortable="custom"`，不要按本文档旧口径改回本地排序）。`destroy-on-close` 的弹窗重开时表头箭头会消失，所以 `handleOpen()` 里要 `resetSort()`；常驻页面的表额外传 `clearTableSort`，让清筛选按钮一并清掉排序状态。**树表（菜单管理、权限码总览）与矩阵表（课时完成度的动态周列）不加排序**——行序即层级/透视结构。
  - **配置化列表**：`sys_list_config.columns_json` 的列加 `sortable: true`，`ListConfigServiceImpl.validateColumn` 只放行真布尔（非 bool 直接 `BAD_REQUEST`，不接受字符串 `"true"`）。`ConfigurableList` 按该键渲染 `sortable="custom"` 并把排序参数并进请求。**页面默认排序存 `page_json.defaultSort`**，支持单列对象 `{"field":"createdAt","order":"desc"}` 与多列数组 `[{"field":"status","order":"asc"},{"field":"createdAt","order":"desc"}]`（按数组顺序生效，第一项主排序，最多 5 列，同一字段不可重复；编辑器可增删/上移），`ListConfigServiceImpl.validatePageShell` 保存时交叉校验每一项 `field` 必须是 sortable 列，运行期仍由接口排序白名单兜底（越界返回中文 400）。前端进页面时显式下发：单列发 `sortField/sortOrder`（兼容存量接口），多列发 `sorts`（JSON 数组字符串，`PageQuery.sorts` + `PageSortSupport` 解析，最多 5 列、未知字段/重复字段/非法方向一律中文 400）。所以**配置了就以配置为准**；`resetQuery` 回到这个基准序，表头点击是单列临时覆盖（Element Plus 表头不支持多列交互），第三击清空后回到配置的基准序。**不为此新增表列**——`page_json` 本就是自由 JSON 对象，零迁移。改底座持有的那几行配置要双轨各写一份迁移且内容一字不差（教培 `V70` + core `V106`），且**用 `JSON_SET(columns_json,'$[n].sortable',TRUE)` 按索引精修**，不要整值覆盖——两份基线的 `columns_json` 存量并不完全相同，整值覆盖会让下游漂移。
  - **表头排序指示器的形状与摆位**（`styles/index.css` 的「排序指示器」段）：形状是一枚紧凑的 **⇅——上下两个 1px 细线尖对（各 9×5、中间 2px 缝），不带长杆，也不是 EP 的实心三角**（用户 2026-09-26 两轮口径："细的、不要三角形" + "不要太明显，有个地方能看出来字段能排序就够了"；这也是 shadcn / lucide `ChevronsUpDown` 的通用做法）。用 `mask-image` 画而不是 border：描边宽度与拐点精确到像素，viewBox 与元素同为 9×5 所以 `mask-size: contain` 即 1:1 落位。拐点画在 **x=4.5**（1px 描边压在 4..5 这一整列上才是实线，压在 4.5..5.5 会跨住像素边界、渲成两列半透明灰、看着像 2px 的糊线），两端收在 x=0.5 / 8.5 不外溢。**摆位靠两件事配平**：`.is-sortable` 的 `.cell` 右侧多留内边距（不对称内边距让标题轴左移一半的量），箭头盒 9px、`margin-left: 3px`、`margin-right: -22px`（行盒净占位 3+9-22 = −10px，正好把标题推回列中心），再加 `translateY(-2.3px)` 与标题共轴——EP 原本 24px 宽的 `.caret-wrapper` 会把标题推离列中心 12.5px，而绝对定位挂到列右边在竖线一开时读起来像**下一列**的符号（外部口径同样是"chevron 别干扰表头与列内容的对齐"）。**裁切线余量 = 列宽/2 − 文字宽/2 − 左外边距 − 盒宽，与 padding-right 无关**（加内边距只是把整行连同裁切线一起左挪），所以列宽安全线是 `列宽 ≥ 表头文字宽 + 24`，实库里最紧的是 90px 的「每页条数」（余量 +6.5）。盒高 12 仍在 `line-height: 23` 之内（上下各余 5.5），**加高箭头前先确认这个数不为负**。负边距是这套摆位的唯一支点，**改内边距或箭头宽度必须同步改 `margin-right`**；复测在 `docs/mockups/sort-header-check.html`（真 EP CSS，页面底部把摆位数打印出来，还会把两支 mask 画进 canvas 数像素）。当前基线（两档主题一致）：列中心偏移 −0.5px、标题与箭头净间隙 3.0px、**静置⇅与生效单支的"栈中心差"都是 0**、65px 最窄列余量 +7.0、表头行高 34px。
  - **三态语义要能被看见**：第三击回到无序 = 不传排序参数、由后端走自己的默认排序，此时表头什么都不留，光看表格无法确认"现在到底按什么排"。所以排序一旦生效，除了列头标题变主色还给**整列一层淡底**（`sort.cellClass` 出的 `col-sorted`）。淡底的优先级靠声明顺序，不用 `!important`：**悬停 > 选中行 > 排序列**（选中行是"钉住正在看的行"，比列提示更该显眼）。
  - **箭头颜色只有三档，都不许转主色**：静置用 `--table-sort-idle`（明亮 `#818c9f`、夜档 `#667589`，压在 `--table-head-bg` 上实测 3.22 / 3.20，刚过 WCAG 图形 3:1 线——不抢眼但"这列能点"看得见）；鼠标进这一列（`th.is-sortable:hover`）或排序生效时升到 `--table-head-ink`（5.13 / 7.14），`transition: color .12s`。**别改回 EP 默认的 `--el-text-color-placeholder`**（表头底上只有 2.18:1，等于没有信号）；**也不许给生效那支涂主色**（用户原话"不要亮了"），"正在按这列排"由标题主色 + 整列淡底承担，箭头只管方向。两档 idle 是各解一遍对比度得到的颜色，**不是同一个透明度**——深色底上照抄透明度会掉到 3:1 以下。
  - **方向只由形状表达，且常驻不许空**：静置 ⇅ 两支都在；排序生效后**反方向那支 `visibility: hidden`**（槽位留着、标题一格不跳），留下的那支挪到槽位正中（`(12-5)/2 = 3.5px`）与标题共轴；第三击两支都回来。**常驻可以淡，但不许空**——"图标只在悬停时出现"（MUI `hideSortIcon`、Carbon 旧实现）正是被外部投诉的那条："a sortable table is indistinguishable from a non-sortable table until a user hovers"，触屏与键盘用户无从得知，Carbon 官方因此拍板改回常驻指示器。**这条形态是拍板过的，别再往"加字 / 加颜色"方向改回去**，同一诉求四轮里被依次退回：整句常驻（判"常显太丑"）→ 小胶囊（仍占分页行）→ 悬停文字气泡（"移除掉 不要悬停提示"，`SortHeaderHint.vue` 已删）→ **纯形状**。判据：**信号能用形状自己扛就到此为止，不落成文字，也不给形状再叠一层颜色。** 实现是纯 CSS，视图与 `useTableSort` 零接线，一次性全量加载的小表与弹窗里的表自动同形态。已知缺口：第三击回到后端默认序后界面不说现在按什么排，要补得让每个分页接口报出自己的默认序，属另一批。

- **分页可配置查询条件（`conditions`，2026-12-03 起）**：`PageQuery` 自带单参数 `conditions`（JSON 字符串），所有分页 DTO 自动继承。前端用 `packages/core/src/utils/queryConditions.ts` 的 `buildConditions` 生成（**必须 `JSON.stringify` 成一个字符串参数**，传数组会被 axios 序列化成 `conditions[0][field]`、Spring 绑不进来）；报文形如 `[{"field":"studentName","op":"contains","value":"张"},{"field":"channel","op":"in","values":["referral","walk_in"]},{"field":"joinedAt","op":"gte","value":"2026-01-01"},{"field":"templateId","op":"isNull"}]`。后端统一走 `QueryConditionSupport.apply(wrapper, query.getConditions(), specs)`（`cornerstone-core` 的 `common/model`；Lambda 版支持联表/子查询 custom，字符串列名版供 `QueryDefinition` 使用），操作符 `eq/ne/gt/gte/lt/lte/contains/in` 加空值判断 `isNull/isNotNull`（不带查询值，入参大小写不敏感）；实体注解优先用 `preset` 选常用组合（`EXACT`=eq、`TEXT`=eq+contains、`KEYWORD`=contains、`ENUM`=eq+in、`RANGE`=gte+lte），`preset` 与 `ops` 二选一（同时声明启动即失败），组合仍做同样的值类型校验，只有自定义组合才手写 `ops`；限制 10 条、`in` 200 值、单值 64 字符、JSON 4096 字符；`contains` 先转义 `% _ \` 再交给 MP 的 `like`（**不要手包 `%`**，手写子查询里才包）。**安全边界**：字段/列只来自服务端白名单（`Map<String, FieldSpec>` 或实体 `@QueryField` 注解），客户端字符串绝不拼 SQL；**机构/校区不进白名单**，`OrgScopeGuard` → `DepartmentScopeGuard` → `InstitutionScopeGuard` → `CampusScopeGuard` → 可见班级/学员子查询等强制范围**必须先应用**（守卫需要的列名用 `QueryDefinition.column("institutionId")` 取，不注解也能取到），`conditions` 只能收窄。**关键字 `keyword` 两套语义按链路区分（2026-12-29 起，客户口径：配置查询的部分配置了什么就是什么，代码做明确禁止而非范围缩小）**：① `of()` 白名单模式（手写 Service）维持原样——实体用 `@QueryField(keyword = true)`（必须同时支持 `contains`）声明候选字段，Service 调 `QueryDefinition.applyKeyword(wrapper, query.getKeyword(), query.getKeywordFields())`，不传 `keywordFields` 匹配全部候选，请求可传 `keywordFields`（JSON 数组字符串）选子集，越界/空数组/重复字段中文 400 并列出可选值。② **通用列表（配置驱动）是配置即事实源**：匹配字段由 `query_json` 里 `field=keyword` 控件的 `keywordFields` 显式声明，配了什么就匹配什么；**未配置则该页关键字不生效**（不回退注解候选集，app V235 / core V202 已给 system-users-miniapp/system-organizations/system-departments 三条存量配置按原生效字段补齐）；请求参数**不再**传 `keywordFields`（`GenericListPageQuery`/`GenericListConditionQuery` 已删字段，前端 ConfigurableList 只平铺发 `keyword`），后端从配置自取（`GenericListService.parseConfiguredKeywordFields`）；代码只做明确禁止（`QueryDefinition.applyConfiguredKeyword`）：列不存在/不开放列（机构/审计/敏感命名/ignore）/非字符串列/加密未开模糊搜索 → 中文 400 并列出可选值，最多 20 字段与重复拒绝是防配置错误的护栏。已接入的分页服务：班级学员、学员、家长联系人、教师（导出共用）、课程、课次（含待补课）、排课计划、用户、角色、注册凭证、系统参数；操作日志、用户、角色、注册凭证、系统参数、文件已改为实体注解 + `QueryDefinition`（2026-12-05，服务里不再手写白名单）。`BaseEntity.createdAt` 统一标了 `@QueryField(RANGE)`，所以走注解式的实体天然支持按创建时间过滤/排序；各实体自己的可查字段仍只来自各自的 `@QueryField`。未接入的接口会静默忽略 `conditions`，所以前端 `ConfigurableList` 只有宿主显式打开 `queryConditions` 才走该协议（默认关闭；打开后所有筛选项含 eq 都并入 conditions，区间拆 gte/lte）。`ValueType` 支持 `STRING/LONG/LOCAL_DATE/LOCAL_DATE_TIME/LOCAL_TIME/BOOLEAN/BIG_DECIMAL`（`AUTO` 只用于注解缺省推断）；时间列接受 `HH:mm:ss` 与 `HH:mm`。新增分页接口若要支持非 `eq` 的可见筛选项，按实体注解或同样方式注册白名单，并补服务层测试。
- **整表开放查询（`QueryDefinition.open`，2026-12-17 起）**：`of(Entity.class)` 仍是白名单式（只开放 `@QueryField` 字段）；**新增一张要通用查询的表时优先用 `open(Entity.class)`**：持久化列默认全部可查可排，值类型与默认操作符按 Java 类型推断（String→eq/ne/contains/in，数值与 LocalDate/LocalDateTime/LocalTime→eq/ne/gt/gte/lt/lte/in，Boolean→eq/ne，全部加 isNull/isNotNull），`@QueryField` 降级为细化（改名、收窄操作符、关键字、默认序、sortable）与显式排除（`ignore = true`）。自动不开放：`@TableLogic` 列、主键、审计列（createdBy/updatedBy/updatedAt/version）、**机构/校区范围列**（institutionId/campusId，AGENTS 安全边界口径不变，列名仍可用 `column(...)` 取到给守卫），以及 password/secret/token/hash/salt/credential 等敏感命名；无法推断类型的列（枚举/集合）静默跳过。两类定义按实体分别缓存、可同时存在，存量 `of` 接口行为不变。**非分页（`paged=false` 全量数组）接口接同一套协议**：Controller 固定加一个 `ConditionQuery query` 参数（不再为每个筛选项加 `@RequestParam`）；`ConditionQuery` 与 `PageQuery` 同实现 `ListQuery`（conditions + sortField/sortOrder/sorts），Service 固定一行 `QUERY.apply(wrapper, query)` 同时应用 conditions、客户端排序与默认序（未传排序时落到 `defaultSorts`，主键自动作稳定兜底）；此后加普通列筛选或排序只改列表配置，后端字段层面零改动。字典类型/条目、编号规则这类多表拼装的内存视图用 `PageSortSupport.sortList(items, query, sortableMap)`，白名单与 400 报错文案和 SQL 排序一致。列表配置的查询下拉选项可带 `options[].op`（如「手工新增」→ `isNull`），选项级操作符优先于字段级 `operator`，不带值的选项不发送 `value`；`ListConfigServiceImpl` 保存时校验 `options[].op` 在词表内。**分页接口（`/page`，`PageQuery` 子类 + `PageResult.of`）**用 `QueryDefinition.apply(wrapper, query)` 一次应用 conditions + 客户端排序（`sortField/sortOrder` 或 `sorts`），未传排序时落到定义的 `defaultSorts`；数组接口与分页接口共用一套范围收窄（如 `scopedWrapper`）。注意整表开放排除了机构/校区范围列，列表若原本给「校区」这类列开了 `sortable`，接入后端排序前要在配置里关掉（如 V200 节次「适用校区」、V212 教室「校区」），否则点表头会报「字段不在查询白名单」的 400。

### 多页签与页面缓存（keep-alive）

内容区第一行是页签栏（`packages/core/src/stores/tabs.ts` + `AppLayout.vue`）：打开过的页面各占一个页签，来回切换不丢现场（表单草稿、已加载数据、滚动位置），刷新只在页签右键菜单里，**不做进入页签自动重拉**。

- **页签按 `route.path` 唯一**，同一路径换查询参数（工作台跳课表带 `?date=`、列表带 `?editId=`）不另开页签，只更新该页签记的 `fullPath`。所以**新页面的路由必须有 `name`**，没有 name 的记录（纯 redirect）不登记页签。
- **缓存 key 是 `path#seq`**：`seq` 在刷新、关闭后重开时自增，换号即让 keep-alive 认不出旧实例、重挂干净页面。**不用 `include`**，因为 include 认组件 name 而路由组件全是懒加载的，页签只拿得到路径；代价是关掉/刷新过的页签会留一个失活实例在缓存里，由 `:max`（`cachedPageLimit(tabs.length)`，见下条）按 LRU 挤出，这是可接受的。
- **页面不能再依赖"每次进入都重新挂载"来拉数**：进页面即拉数的写法只在首次生效，切回来是旧数据。要在同页查询参数变化时响应，就 `watch(() => route.query, ...)` 并**必须用 `if (route.name !== '自己的路由名') return` 守卫**（失活期间路由也会变，排课 `ScheduleManageView`、考勤 `ScheduleAttendanceView` 是参照实现）。
- **切换/重置机构要 `tabs.refreshAll()`**：失活页面的 `watch(currentInstitutionId)` 在缓存期间不会补跑，不换 key 就会把上一个机构的数据留在页签里。退出登录 `tabs.clear()`。
- **页签交互固定四件**（照浏览器习惯，别自创）：左键切换、中键关闭、拖拽换顺序、右键菜单。**页签上只暴露 × 一个操作图标，刷新不放外面**（用户反馈：外露的刷新按钮总是误操作，右键菜单里已经有了）。菜单项就五条且顺序不动：**刷新页面 / 关闭当前 / 关闭其他 / 关闭左侧 / 关闭右侧**，范围一律**相对被右键的那个页签**算（和浏览器一致，也对齐 `closeGroup(mode, path)` 的四种 mode）；用不了的置灰而不是隐藏。菜单是自绘的 `.tab-context-menu`（`position: fixed` 跟随鼠标），不用 `el-dropdown`：页签行有 `overflow-x: auto`，弹层会被裁掉。
- **不提供"关闭全部"**：底座不知道首页在哪（`/dashboard` 是壳工程 `src/router/index.ts` 的 redirect，core 不许 import 壳），关空了内容区就没东西可渲染。同理**只剩一个页签时不给关闭**（× 不渲染、菜单四条关闭全置灰）。要加这条必须先给 core 一个"回得去的那一页"的扩展点，别在个别页面偷偷写死 `/dashboard`。
- 拖拽排序只改列表顺序，**不改缓存 key**（key 是 `path#seq`），所以挪页签不会把页面重挂一遍。
- 页签列表存本机 `localStorage` key `cornerstone-open-tabs`（与界面偏好、导航模式、横幅模式同类，只影响当前浏览器，不随账号同步）；**不设数量上限、不淘汰页签**（2026-12 取消原 `MAX_OPEN_TABS = 10` 淘汰，用户想开多少开多少），keep-alive 的 `:max` 由 `cachedPageLimit(tabs.length)` 按打开的页签数 + 余量动态给，保证打开的页签都能切回来不丢现场；只剩一个页签时不提供关闭（底座不知道首页路径）。
- **页面自定义页签名走 `meta.ownTitle`**：带这个标记的路由（如列表配置编辑页 `/system/list-configs/edit/:id`）不走 `titleOfPath` 菜单前缀匹配（否则会被认成「列表配置」），页签名由页面用 `tabs.setLabel(path, label)` 按数据改写；菜单树晚到重算标题时跳过这类页签。配 `meta.hideInHistory` 的路由不进「最近查看」。需要“未保存草稿保护”的页面用 `tabs.registerCloseGuard(path, guard)` 登记关闭前守卫：`AppLayout` 在关闭页签（×/中键/右键关闭/关闭其他·左右侧）与右键刷新前逐条 `await confirmClose`，任一条拒绝则整个取消；当前页会被带走时先导航到幸存页签、导航成功后再 `closeGroup`（不要先删页签再跳转，守卫拦下时页签已经没了）。
- **「最近查看」入口固定在页签行尾**（`tabs.history` + `.app-tab-history`）：页签会被上限静默淘汰、也会被自己关掉，这条列表是"回得去刚才那几页"的唯一线索。口径：按路径去重、每次访问提到最前（**是 LRU 不是访问堆栈**），上限 `MAX_VISITED_PAGES = 20`，存本机 `cornerstone-visited-pages`，`clear()` 时和页签一起清（同属上一个账号的浏览现场），`onMounted` 与页签一样用 `router.resolve(...).matched` 剪掉进不去的条目。条目标题同样走 `titleOfPath`（菜单树晚到时 `renameVisits` 补）。**已经开着的条目前面点圆点**——点它是切回原现场，不是新开一页。**它不参与横向滚动**：`.app-tabbar` 是行容器，`.app-tab-strip` 才是滚的那一段，入口在滚动区外面（否则页签一多它就被滚走，失去意义）。下拉用自绘的 `.tab-context-menu` 复用样式，理由同右键菜单。加/减这类"访问现场"记录只动 `stores/tabs.ts`，不要在页面里另起一份。
- **页签行是内容卡的第一行，不是顶栏**：`.app-tabbar` 是行容器（不滚），`.app-tab-strip` 才是横向滚的那一段，行尾的「最近查看」入口在滚动区外面。页签是**下划线样式**（高 28、宽度随页名伸缩、上限 168px；选中态 = 文字变深 + 淡底 + 下沿 2px 品牌蓝下划线，下划线用 `::after` 画在页签内），`.app-tabbar` 行底保留 1px 分隔线把导航层与页面内容分开。2026-12 改版后不再使用深色实心胶囊，也不再加粗选中文字（少一个宽度变量）。往这一行里加东西可以，另起一行不行（纵向 chrome 见「应用外壳」）。
- **页签宽度随页名伸缩、关闭 × 只在激活/悬停时出现（2026-12 改版，取代 2026-11-28 的"定宽 120px + 每颗 × 常显"）**：定宽 120px 是为解决当时"点关闭时后面的 × 跳来跳去"，但换成下划线样式后，一排同宽胶囊 + 每颗常显小叉更像一排按钮，页名短的还留大片空宽。现在宽度回到随内容伸缩（上限 168px，超出省略），**只保留激活页签那颗 × 常显，其余页签悬停才出现**（静息 0 / 激活与悬停 0.6 / 自身悬停 1，热区 18px）。同屏最多一颗常显 ×；关闭后激活落到下一颗，× 跟着它落在自己的右缘，不会再在鼠标底下长出一排小叉。中键关闭仍在，不想找 × 就用中键。**不要改回定宽 120、也不要把每颗 × 改回常显**；行高仍是 28px，不要为了放两行字抬高（纵向 chrome 见「应用外壳」）。

## 实体 / DTO 字段说明规范（软规范）

### 背景

项目已集成 `springdoc-openapi-starter-webmvc-ui 2.8.13`，Controller 已使用 `@Tag`，但实体与 DTO 的字段缺少中文说明，导致 IDEA 悬停看不到语义、Swagger UI 字段名是英文、枚举字段调用方不知道取值。

### 约定内容

1. 所有 `domain/entity/*` 与 `dto/*`（Request/Response/View）的公共字段必须添加 `@Schema(description="中文说明")`。
2. **枚举型字段**额外用 `allowableValues` 列码值，`description` 给“码=含义”对照：

   ```java
   @Schema(description = "出勤状态(present=出勤,absent=缺勤,late=迟到,leave=请假)",
           allowableValues = {"present", "absent", "late", "leave"})
   private String attendanceStatus;
   ```

3. 继承 `BaseEntity` 的公共字段（`id`/`createdAt`/`createdBy`/`updatedAt`/`updatedBy`/`deleted`）由基类统一定义，子类不重复声明。
4. 必填字段标注 `requiredMode = Schema.RequiredMode.REQUIRED`。
5. Java record DTO 的 `@Schema` 直接写在 record 组件上，与其他注解并列。
6. `@Schema` 的中文与对应表/字段 COMMENT 保持一致。

适用注解 `io.swagger.v3.oas.annotations.media.Schema`（springdoc 已带依赖，无需新增）。落地：新建实体/DTO 同步加、不留存量；存量按域补齐；暂不强制 Checkstyle/ArchUnit。验证：`swagger-ui.html` 里字段说明应展示中文，`/v3/api-docs` 的字段 `description` 应已写入。

## 接口中文说明规范（@Operation，软规范）

所有 Controller 的每个接口方法必须写：

```java
@Operation(summary = "新建教师", description = "按登录机构落库，姓名与手机号必填")
@PostMapping
public ApiResponse<TeacherEntity> create(@Valid @RequestBody TeacherUpsertRequest request) { ... }
```

- 业务读取接口按 V113 登录即可、不挂功能键，但 `@Operation` 仍必须写；写接口的功能键在控制器类级或方法级声明 `@FeatureApi("teacher-create")`（见「页面功能 → 接口授权」），本节不重复示例。

- `summary` 简洁中文短语，展示在 Swagger 列表与「权限总览」页（总览按 `@FeatureApi` 绑定的接口目录展示，`@Operation.summary` 就是接口的中文说明；缺 `@Operation` 总览页“说明”列为空）。`description` 可选，补充入参/筛选细节；两者都用中文。
- 公开接口（如 `HealthController`）同样建议补，保持文档完整。
- 覆盖度自查（注意类级 `@RequestMapping` 会被计入 mapping 数，应相差 1）：

  ```bash
  grep -c "@Operation" **/*Controller.java
  grep -cE "@(Get|Post|Put|Delete|Request)Mapping" **/*Controller.java
  ```

- 验证：`http://localhost:9080/swagger-ui.html` 接口显示中文 summary；总览页“说明”列非空即为补齐。

## 数据库表 / 字段中文注释规范（必填）

建新表/加新列时表注释与字段注释**必须有**，缺注释视为未完成；存量按域补齐。

1. 新表建表语句末行 `COMMENT='中文说明'`（说明业务用途）；存量表用 `ALTER TABLE \`表名\` COMMENT = '...';`。
2. 每个字段列定义后跟 `COMMENT '中文说明'`；存量补注释用 `MODIFY COLUMN` 且**必须与原列定义完全一致**（类型 / NULL / DEFAULT），否则 MySQL 隐式改列。
3. 枚举/布尔字段在 COMMENT 给码值对照：

   ```sql
   status  VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态(active=启用,disabled=停用)',
   deleted TINYINT(1)  NOT NULL DEFAULT 0        COMMENT '逻辑删除标识(0=未删除,1=已删除)'
   ```

4. 通用审计字段（`id`/`created_at`/`created_by`/`updated_at`/`updated_by`/`deleted`）每表都要有 COMMENT，文案与 `BaseEntity` 的 `@Schema` 一致。
5. 表/字段注释中文与实体 `@Schema(description=...)` 一致，避免“表里一个说法、代码里另一个说法”。

自查：

```bash
# 找没有末行 COMMENT 的建表
grep -rlE "ENGINE=InnoDB" backend/app/src/main/resources/db/migration | xargs grep -L "COMMENT"
# 列注释非空验证
# SHOW CREATE TABLE / INFORMATION_SCHEMA.COLUMNS.COLUMN_COMMENT
```

完整示例见 `V31__add_miniapp_rel_table_notes.sql`。

## 文档索引

动接口或菜单前先查 `docs/`（分类索引见 `docs/README.md`）：

- `docs/后端交付说明.md` — 接口/权限矩阵（权限串照此命名）
- `docs/前端交付说明.md` — 页面/路由与接口映射
- `docs/核心实体清单.md`（按模块分组的现行表清单）、`docs/后端主数据与成班规则落点说明.md`
- `docs/前端页面开发手册.md` — 前端规范的执行细则（落点表 / 反模式对照 / 四型骨架 / 新建页 checklist），写页面前先读
- `docs/miniapp.md`、`docs/list-config-guide.md`、`docs/config-contract.md`
- `docs/底座数据字典与可维护性方案.md` — 实施/运维向：系统设置「表结构字典」页（表/字段/注释/维护入口，内容全部运行时生成）、无代码维护边界与分期
- `docs/接口链路与系统运作说明.md` — 实施/运维向：系统设置「接口链路」页（按钮→权限码→接口→控制器→服务→表）、声明依赖与执行记录的区别、样例验收与分期
- `docs/新增字段操作手册.md` — 开发向：加字段的纵切流程（归属判断 → 迁移 → 实体/DTO → 前端 → 验收）、字段变更单与迁移门禁口径
- `docs/业务单据链路.md` — 业务/实施向：系统设置「业务链路」页（所有表都有节点、未登记关系的标「仅表」、外键自动补引用、显式声明的生成/汇总/核销关系、触发入口）与收费域待业务确认的问题
- `docs/业务链路关系图方案.md` — 已实施（2026-12-13）：业务链路页默认关系图、三栏降为「清单」——自绘 SVG + dagre 左到右分层、业务/技术双视图、范围选择（预设/勾选/包含 1 跳）、悬停高亮全链路、核销反向与自环处理；含与 Demo 的差异和未做项
- `docs/操作留痕与敏感数据说明.md` — 审计与脱敏链路
- `docs/生产部署说明.md`、`docs/生产环境MySQL重建与安全加固方案.md`、`docker/prod.env.example` — 生产部署（`docker-compose.prod.yml.example` 模板 + 各服务器本地实例 `docker-compose.prod.yml`（gitignore）+ `deploy.sh`）
- `docs/archive/` — 历史过程方案归档（首批建模、菜单重组、班级变动提示范围等），勿作为现行口径引用
