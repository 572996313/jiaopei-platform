package com.cornerstone.core.config.properties;

import com.cornerstone.core.auth.scope.DataScopeRuntimeMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cornerstone")
public class CornerstoneProperties {

    private final Security security = new Security();
    private final Modules modules = new Modules();
    private final Auth auth = new Auth();
    private final AuditDb auditDb = new AuditDb();
    private final Flyway flyway = new Flyway();
    private final FileStorage file = new FileStorage();
    private final DataScope dataScope = new DataScope();

    public Security getSecurity() {
        return security;
    }

    public Modules getModules() {
        return modules;
    }

    public Auth getAuth() {
        return auth;
    }

    public AuditDb getAuditDb() {
        return auditDb;
    }

    public Flyway getFlyway() {
        return flyway;
    }

    public FileStorage getFile() {
        return file;
    }

    public DataScope getDataScope() {
        return dataScope;
    }

    /**
     * 数据范围拦截器运行模式（{@code cornerstone.data-scope.mode}）。
     *
     * <p>部署期灰度开关：默认 shadow（只记录不改写 SQL），验证后按模块切 enforce。</p>
     */
    public static class DataScope {

        private DataScopeRuntimeMode mode = DataScopeRuntimeMode.SHADOW;

        public DataScopeRuntimeMode getMode() {
            return mode;
        }

        public void setMode(DataScopeRuntimeMode mode) {
            this.mode = mode == null ? DataScopeRuntimeMode.SHADOW : mode;
        }
    }

    /**
     * 文件存储配置（{@code cornerstone.file.*}）。
     *
     * <p>这里只放**部署期参数**（连接哪个对象存储）。大小上限、扩展名白名单、孤儿保留时长
     * 是运维运行时可能调整的，按 AGENTS.md「系统参数优先入库」放 {@code sys_system_config}，
     * 经 {@code SystemConfigService} 读取，不要往这里加。</p>
     */
    public static class FileStorage {

        /** 存储实现：minio=对象存储，local=本地磁盘（仅开发/兜底，生产必须用 minio） */
        private String provider = "local";

        /** 对象存储桶名 */
        private String bucket = "jiaopei-files";

        /** 对象存储服务地址，容器内用服务名，如 http://minio:9000 */
        private String endpoint = "http://127.0.0.1:9000";

        private String accessKey = "";

        private String secretKey = "";

        /** 区域，MinIO 不校验但签名需要，保持默认即可 */
        private String region = "us-east-1";

        /** local 实现落盘目录 */
        private String localDir = "./data/files";

        public String getProvider() {
            return provider;
        }

        public void setProvider(String provider) {
            this.provider = provider;
        }

        public String getBucket() {
            return bucket;
        }

        public void setBucket(String bucket) {
            this.bucket = bucket;
        }

        public String getEndpoint() {
            return endpoint;
        }

        public void setEndpoint(String endpoint) {
            this.endpoint = endpoint;
        }

        public String getAccessKey() {
            return accessKey;
        }

        public void setAccessKey(String accessKey) {
            this.accessKey = accessKey;
        }

        public String getSecretKey() {
            return secretKey;
        }

        public void setSecretKey(String secretKey) {
            this.secretKey = secretKey;
        }

        public String getRegion() {
            return region;
        }

        public void setRegion(String region) {
            this.region = region;
        }

        public String getLocalDir() {
            return localDir;
        }

        public void setLocalDir(String localDir) {
            this.localDir = localDir;
        }
    }

    /**
     * 两套 Flyway 实例的迁移目录。
     *
     * <p>必须是 {@code @ConfigurationProperties} 而不是 {@code @Value}：配置写成 YAML 列表时
     * 只有 relaxed binding 能解析出来（{@code @Value} 按占位符取的是标量属性，取不到列表就静默
     * 回落到默认值，症状是"配置了却没生效"）。YAML 列表与逗号分隔单行两种写法都支持。</p>
     */
    public static class Flyway {

        /** 业务库迁移目录，第一个放项目自己的脚本，需要引用底座基线时追加 {@code classpath:cornerstone/migration}。 */
        private List<String> locations = new ArrayList<>(List.of("classpath:db/migration"));

        /** 日志库迁移目录，默认只扫项目自己的目录；用底座自带审计表时追加 {@code classpath:cornerstone/audit-migration}。 */
        private List<String> auditLocations = new ArrayList<>(List.of("classpath:db/audit-migration"));

        public List<String> getLocations() {
            return locations;
        }

        public void setLocations(List<String> locations) {
            this.locations = locations;
        }

        public List<String> getAuditLocations() {
            return auditLocations;
        }

        public void setAuditLocations(List<String> auditLocations) {
            this.auditLocations = auditLocations;
        }
    }

    public static class Security {

        private List<String> publicPaths = new ArrayList<>();

        /**
         * 敏感数据加解密密钥(cornerstone.security.data-key),经 SHA-256 派生为 AES-256 密钥。
         * 生产环境必须用环境变量 DATA_ENCRYPT_KEY 覆盖,禁止使用 application.yml 中的开发默认值。
         */
        private String dataKey = "";

        public List<String> getPublicPaths() {
            return publicPaths;
        }

        public void setPublicPaths(List<String> publicPaths) {
            this.publicPaths = publicPaths;
        }

        public String getDataKey() {
            return dataKey;
        }

        public void setDataKey(String dataKey) {
            this.dataKey = dataKey;
        }
    }

    /**
     * 业务模块开关集合：{@code cornerstone.modules.enabled.<模块码>=false} 关闭对应模块。
     *
     * <p>底座只存"码 → 开关"的映射，不认识任何具体模块（阶段五-1 回灌：原来是
     * {@code organizationEnabled}/{@code educationEnabled} 两个写死字段，等于底座记住了教培的模块名）。
     * 未配置视为开启，与各模块 {@code @ConditionalOnProperty(matchIfMissing = true)} 的口径一致。</p>
     */
    public static class Modules {

        private final Map<String, Boolean> enabled = new LinkedHashMap<>();

        public Map<String, Boolean> getEnabled() {
            return enabled;
        }

        public boolean isEnabled(String moduleCode) {
            return enabled.getOrDefault(moduleCode, true);
        }
    }

    public static class Auth {

        private final Jwt jwt = new Jwt();

        public Jwt getJwt() {
            return jwt;
        }
    }

    public static class Jwt {

        /**
         * HS256 签名密钥,长度不得少于 32 字节。
         * 生产环境必须通过 AUTH_JWT_SECRET 环境变量覆盖,禁止使用 application.yml 中的开发默认值。
         */
        private String secret;

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }
    }

    /**
     * 操作日志库连接配置,与业务库同实例、独立 database。
     * 库名属各项目自己的部署标识,底座只给中性默认值,部署方用 DB_AUDIT_NAME / cornerstone.audit-db.database 覆盖。
     * 通过 DB_AUDIT_* 环境变量覆盖,默认复用业务库账号(root/密码见 DB_PASSWORD)。
     */
    public static class AuditDb {

        private String host = "127.0.0.1";
        private int port = 3306;
        private String database = "cornerstone_log";
        private String username = "root";
        private String password = "";

        public String getHost() {
            return host;
        }

        public void setHost(String host) {
            this.host = host;
        }

        public int getPort() {
            return port;
        }

        public void setPort(int port) {
            this.port = port;
        }

        public String getDatabase() {
            return database;
        }

        public void setDatabase(String database) {
            this.database = database;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }
}
