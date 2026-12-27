package com.cornerstone.core.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.cornerstone.core.auth.scope.DataScopePermissionHandler;
import com.cornerstone.core.common.security.SensitiveFieldMetaObjectHandler;
import com.cornerstone.core.config.properties.CornerstoneProperties;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PostConstruct;
import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.flywaydb.core.Flyway;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.annotation.MapperScan;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 业务主数据源与 MyBatis-Plus 配置。
 *
 * <p>日志库引入第二个数据源(AuditDataSourceConfig)后,Spring Boot 的
 * DataSourceAutoConfiguration / MybatisPlusAutoConfiguration 因容器中出现
 * 多个 DataSource 而自动退避,主 DataSource、SqlSessionFactory、事务管理器
 * 必须在此显式声明,并以 @Primary 标记为业务默认。</p>
 */
@Configuration
@MapperScan(
    basePackages = {
        "com.cornerstone.core.auth.mapper",
        "com.cornerstone.core.system.mapper",
        "com.cornerstone.core.tenant.mapper",
        "com.cornerstone.core.file.mapper"
    },
    sqlSessionFactoryRef = "primarySqlSessionFactory",
    sqlSessionTemplateRef = "primarySqlSessionTemplate")
public class MybatisPlusConfig {

    private static final Logger log = LoggerFactory.getLogger(MybatisPlusConfig.class);

    public static final String PRIMARY_DS = "primaryDataSource";
    public static final String PRIMARY_FACTORY = "primarySqlSessionFactory";
    public static final String PRIMARY_SESSION = "primarySqlSessionTemplate";
    public static final String PRIMARY_TX = "primaryTransactionManager";

    @Value("${spring.datasource.url}")
    private String url;

    @Value("${spring.datasource.username}")
    private String username;

    @Value("${spring.datasource.password}")
    private String password;

    @Value("${spring.datasource.driver-class-name}")
    private String driverClassName;

    private final CornerstoneProperties cornerstoneProperties;
    private final ObjectProvider<DataScopePermissionHandler> dataScopePermissionHandlerProvider;

    public MybatisPlusConfig(CornerstoneProperties cornerstoneProperties,
                             ObjectProvider<DataScopePermissionHandler> dataScopePermissionHandlerProvider) {
        this.cornerstoneProperties = cornerstoneProperties;
        this.dataScopePermissionHandlerProvider = dataScopePermissionHandlerProvider;
    }

    /**
     * 主业务数据源(Hikari,基于 spring.datasource.* 配置)。
     * 原先由 Spring Boot 自动配置提供;引入多数据源后自动配置退避,这里显式建档并命名为
     * primaryDataSource,audit 数据源(com.cornerstone.core.config.AuditDataSourceConfig)与之隔离。
     */
    @Bean(name = PRIMARY_DS, destroyMethod = "close")
    @Primary
    public DataSource primaryDataSource() {
        HikariConfig config = new HikariConfig();
        config.setDriverClassName(driverClassName);
        config.setJdbcUrl(url);
        config.setUsername(username);
        config.setPassword(password);
        config.setPoolName("cornerstone-primary-pool");
        config.setMaximumPoolSize(10);
        config.setMinimumIdle(1);
        return new HikariDataSource(config);
    }

    /** 主 MyBatis-Plus SqlSessionFactory,业务 Mapper 绑定到此 factory。 */
    @Bean(name = PRIMARY_FACTORY)
    @Primary
    public SqlSessionFactory primarySqlSessionFactory(
        @Qualifier(PRIMARY_DS) DataSource primaryDataSource) throws Exception {
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(primaryDataSource);
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        factory.setConfiguration(configuration);
        // 敏感字段模糊搜索伴生令牌填充：随实体写入自动维护 xxx_search 列
        GlobalConfig globalConfig = new GlobalConfig();
        globalConfig.setMetaObjectHandler(new SensitiveFieldMetaObjectHandler());
        factory.setGlobalConfig(globalConfig);
        factory.setPlugins(mybatisPlusInterceptor());
        factory.afterPropertiesSet();
        return factory.getObject();
    }

    /** 主 SqlSessionTemplate。 */
    @Bean(name = PRIMARY_SESSION)
    @Primary
    public SqlSessionTemplate primarySqlSessionTemplate(
        @Qualifier(PRIMARY_FACTORY) SqlSessionFactory primarySqlSessionFactory) {
        return new SqlSessionTemplate(primarySqlSessionFactory);
    }

    /** 主事务管理器:业务 @Transactional 走主库。 */
    @Bean(name = PRIMARY_TX)
    @Primary
    public PlatformTransactionManager primaryTransactionManager(
        @Qualifier(PRIMARY_DS) DataSource primaryDataSource) {
        return new DataSourceTransactionManager(primaryDataSource);
    }

    /**
     * 业务库主 Flyway。引入日志库后 Spring Boot 主 Flyway 自动配置退避,
     * 这里显式声明并绑定主数据源。
     *
     * <p>关闭占位符替换:业务迁移里会存事件模板原文({@code ${列名}}),
     * Flyway 默认会把 {@code ${...}} 当迁移占位符并直接报错。仓库内没有任何迁移
     * 依赖 Flyway 占位符,关掉后历史脚本行为不变;迁移里要写美元占位符时按原文存即可。</p>
     *
     * <p>迁移目录由 {@code cornerstone.flyway.locations} 指定:存量脚本在 app 模块的
     * {@code classpath:db/migration},要用底座自带基线时追加 {@code classpath:cornerstone/migration},
     * 某模块要自带脚本时同样只需在配置里追加该 jar 内目录,不需要改这里的代码。
     * 开关关掉的模块其 jar 不在 classpath,对应目录自然缺失,Flyway 会忽略。</p>
     */
    @Bean(name = "primaryFlyway", initMethod = "migrate")
    public Flyway primaryFlyway(@Qualifier(PRIMARY_DS) DataSource primaryDataSource) {
        return Flyway.configure()
            .dataSource(primaryDataSource)
            .locations(cornerstoneProperties.getFlyway().getLocations().toArray(String[]::new))
            .baselineOnMigrate(true)
            .placeholderReplacement(false)
            .load();
    }

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        DataScopePermissionHandler dataScopeHandler = dataScopePermissionHandlerProvider.getIfAvailable();
        if (dataScopeHandler != null) {
            interceptor.addInnerInterceptor(new DataPermissionInterceptor(dataScopeHandler));
        }
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        return interceptor;
    }

    @PostConstruct
    void logDataSource() {
        log.info("业务主数据源已显式配置:{}", url);
    }
}