package com.cornerstone.core.system.upgrade;

import com.cornerstone.core.system.domain.entity.UpgradeMigrationArchiveEntity;
import com.cornerstone.core.system.mapper.UpgradeMigrationArchiveMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 迁移档案扫描器（升级治理一期）：启动期扫描 classpath 两轨迁移文件，
 * 逐文件跑 {@link MigrationLintRules}（shell lint 的 Java 同口径实现），
 * upsert 进 {@code sys_upgrade_migration_archive}。
 *
 * <p>只读迁移文件、只写档案表，不执行任何迁移语句、不改任何业务数据。
 * 幽灵行（档案有、classpath 没有——开发期删脚本重编的场景）物理删除，
 * 口径见实体类注释。放在 {@code @Order(150)}：Flyway 迁移与功能播种
 * （{@code @Order(100)}）都已完成，档案扫描不参与装配顺序博弈。</p>
 */
@Slf4j
@Component
@Order(150)
public class MigrationArchiveScanner implements ApplicationRunner {

    /** 文件名 → 版本号 + 描述段，如 V241__department_generic_list.sql → 241 + 部门管理页… */
    private static final Pattern FILE_NAME = Pattern.compile("^V(\\d+)__(.+)\\.sql$");

    /** 轨道 → classpath 位置（classpath* 跨 jar，双轨各一个目录） */
    private static final Map<String, String> LOCATIONS = Map.of(
        "app", "classpath*:/db/migration/*.sql",
        "core", "classpath*:/cornerstone/migration/*.sql");

    private final UpgradeMigrationArchiveMapper archiveMapper;
    private final TransactionTemplate transactionTemplate;
    private final PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();

    public MigrationArchiveScanner(UpgradeMigrationArchiveMapper archiveMapper,
                                   TransactionTemplate transactionTemplate) {
        this.archiveMapper = archiveMapper;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        Integer changed;
        try {
            changed = transactionTemplate.execute(status -> {
                try {
                    return rescan();
                } catch (IOException e) {
                    throw new UncheckedIOException("迁移档案扫描失败", e);
                }
            });
        } catch (Exception e) {
            // 档案表还没建（迁移未执行的全新库/下游未升级）时跳过本轮扫描，不能反过来挡启动
            log.warn("迁移档案扫描跳过：档案表暂不可用（{}）——对应迁移执行后重启即补扫", e.getMessage());
            return;
        }
        if (changed != null && changed > 0) {
            log.info("迁移档案扫描完成：新增/更新/清理共 {} 条", changed);
        }
    }

    /** 全量重扫两轨：upsert 本批、物理删幽灵行，返回变更行数。 */
    private int rescan() throws IOException {
        record Scanned(String track, int version, UpgradeMigrationArchiveEntity entity) {
        }
        List<Scanned> scanned = new ArrayList<>();
        for (Map.Entry<String, String> location : LOCATIONS.entrySet()) {
            String track = location.getKey();
            for (Resource resource : resolver.getResources(location.getValue())) {
                String fileName = resource.getFilename();
                if (fileName == null) {
                    continue;
                }
                Matcher matcher = FILE_NAME.matcher(fileName);
                if (!matcher.matches()) {
                    continue;
                }
                int version = Integer.parseInt(matcher.group(1));
                String sql = read(resource);
                UpgradeMigrationArchiveEntity entity = toEntity(track, version, fileName,
                    matcher.group(2).replace('_', ' '), sql);
                scanned.add(new Scanned(track, version, entity));
            }
        }

        Set<String> seen = new HashSet<>();
        int changed = 0;
        for (Scanned item : scanned) {
            changed += upsert(item.entity());
            seen.add(item.track() + ":" + item.version());
        }

        // 幽灵行清理：档案里有、classpath 里没有的 (track, version) 物理删除
        for (UpgradeMigrationArchiveEntity existing : archiveMapper.selectList(null)) {
            String key = existing.getTrack() + ":" + existing.getVersion();
            if (!seen.contains(key)) {
                archiveMapper.deleteByKeyPhysically(existing.getTrack(), existing.getVersion());
                changed++;
                log.warn("迁移档案清理幽灵行：track={} version={}（classpath 已无对应文件）",
                    existing.getTrack(), existing.getVersion());
            }
        }
        return changed;
    }

    private UpgradeMigrationArchiveEntity toEntity(String track, int version,
                                                   String fileName, String title, String sql) {
        MigrationLintRules.Result result = MigrationLintRules.analyze(sql);
        UpgradeMigrationArchiveEntity entity = new UpgradeMigrationArchiveEntity();
        entity.setTrack(track);
        entity.setVersion(version);
        entity.setTitle(title);
        entity.setFileName(fileName);
        entity.setCategory(result.category());
        entity.setSeedTables(result.seedTables());
        entity.setGuarded(result.guarded());
        entity.setViolations(result.violations());
        entity.setViolationDetail(result.violationDetail().isEmpty() ? null : result.violationDetail());
        entity.setDestructive(result.destructive());
        entity.setScannedAt(LocalDateTime.now());
        return entity;
    }

    /** 按 (track, version) upsert：行存在（含软删）刷新并复活，不存在插入。 */
    private int upsert(UpgradeMigrationArchiveEntity entity) {
        UpgradeMigrationArchiveEntity existing = archiveMapper.selectByKeyIncludingDeleted(
            entity.getTrack(), entity.getVersion());
        if (existing == null) {
            archiveMapper.insert(entity);
            return 1;
        }
        entity.setId(existing.getId());
        archiveMapper.updateById(entity);
        return 1;
    }

    private String read(Resource resource) {
        try (var in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("读取迁移文件失败：" + resource.getFilename(), e);
        }
    }
}
