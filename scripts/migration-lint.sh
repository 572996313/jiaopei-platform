#!/usr/bin/env bash
# 迁移脚本 lint：新迁移提交前跑一遍，抓升级安全红线（产品→项目升级口径，见 AGENTS.md）。
#
# 规则一（阻断）：种子表上不带守卫的 INSERT（WHERE NOT EXISTS 或 INSERT IGNORE 两种写法都认）
#                 ——升级重放会插回项目删过/改过的行
# 规则二（阻断）：种子表上的 UPDATE / REPLACE INTO / ON DUPLICATE KEY——升级会覆盖项目定制，
#                 纠正产品配置的错误一律走人工核对清单，不写进迁移
# 规则三（提醒）：破坏性 DDL（DROP TABLE/COLUMN、MODIFY/CHANGE COLUMN）——单独成文件、
#                 头部注释标注、升级前逐项目评估
# 规则四（阻断）：CREATE TABLE 未显式写 COLLATE（随服务器默认漂移成 0900）
#
# 用法：
#   bash scripts/migration-lint.sh [文件...]         # 只查指定文件（CI 门禁用这个）
#   bash scripts/migration-lint.sh                   # 默认窗口：V241(app)/V206(core) 起的新迁移
#   bash scripts/migration-lint.sh --since 230       # 改窗口起点（两轨同值，升项目时看增量用）
#   bash scripts/migration-lint.sh --all             # 全量历史扫描（存量迁移大量 UPDATE 是
#                                                    # 项目分发出现前的产物，只当现状报告看）
#
# 种子表清单在 scripts/lib/seed-tables.sh 维护（CI 门禁读这份脚本清单；升级治理三期起
# 系统侧扫描器优先读库里的 sys_upgrade_seed_table，新增种子表两处要同步）。
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
# shellcheck source=lib/seed-tables.sh
. "$ROOT/scripts/lib/seed-tables.sh"

# 种子表判重用关联数组
declare -A is_seed
for t in "${SEED_TABLES[@]}"; do is_seed["$t"]=1; done

since_app=241   # 纪律生效水位线：种子纪律落定之前的存量迁移不按门禁论
since_core=206
all=0
files=()
while [ $# -gt 0 ]; do
  case "$1" in
    --all) all=1 ;;
    --since) shift; since_app="$1"; since_core="$1" ;;
    *) files+=("$1") ;;
  esac
  shift
done

if [ ${#files[@]} -eq 0 ]; then
  # 逐文件判轨道与版本号（纯 bash 正则，不起子进程——Windows 下进程开销高，默认窗口要秒级）
  while IFS= read -r f; do
    rel="${f#"$ROOT"/}"
    if [[ "$rel" == *cornerstone-core* ]]; then track=core; else track=app; fi
    if [ "$all" -eq 0 ]; then
      [[ "$f" =~ V([0-9]+)__ ]] || continue
      v="${BASH_REMATCH[1]}"
      window_var="since_${track}"
      [ "$v" -ge "${!window_var}" ] || continue
    fi
    files+=("$f")
  done < <(ls "$ROOT"/backend/app/src/main/resources/db/migration/*.sql \
             "$ROOT"/backend/cornerstone-core/src/main/resources/cornerstone/migration/*.sql 2>/dev/null | sort -t V -k2 -n)
fi

errors=0
warns=0
for f in "${files[@]}"; do
  rel="${f#"$ROOT"/}"

  # 语句级预处理：段落模式合并续行、剥注释，再按分号断句——多行 INSERT/UPDATE 整句识别。
  # 断句后行号信息丢失，报错只报到文件；lint 是提交前自查工具，这个粒度够用。
  stmts=$(awk 'BEGIN{RS=""; FS="\n"} {buf=""; for(i=1;i<=NF;i++){l=$i; sub(/--.*/,"",l); gsub(/^[ \t]+|[ \t]+$/,"",l); if(l!="") buf=(buf==""?l:buf" "l)} if(buf!="") print buf}' "$f" \
    | tr ';' '\n' | sed 's/^[[:space:]]*//;s/[[:space:]]*$//' | grep -v '^$')
  [ -z "$stmts" ] && continue

  err_list=""
  fix_list=""
  while IFS= read -r stmt; do
    low="${stmt,,}"
    case "$low" in
      insert*)
        tbl=$(printf '%s' "$stmt" | sed -E 's/^[Ii][Nn][Ss][Ee][Rr][Tt][[:space:]]+[Ii][Gg][Nn][Oo][Rr][Ee][[:space:]]+[Ii][Nn][Tt][Oo][[:space:]]+`?([A-Za-z_0-9]+)`?.*/\1/; t; s/^[Ii][Nn][Ss][Ee][Rr][Tt][[:space:]]+[Ii][Nn][Tt][Oo][[:space:]]+`?([A-Za-z_0-9]+)`?.*/\1/')
        [ -n "${is_seed[$tbl]:-}" ] || continue
        case "$low" in
          insert\ ignore*) ;;                            # INSERT IGNORE 按主键缺了才插，合规
          *not\ exists*) ;;                              # NOT EXISTS 判重（WHERE/AND 前缀都认），合规
          *) err_list="${err_list}INSERT 无守卫 → $tbl：${stmt:0:110}\n"; errors=$((errors+1)) ;;
        esac ;;
      update*)
        tbl=$(printf '%s' "$stmt" | sed -E 's/^[Uu][Pp][Dd][Aa][Tt][Ee][[:space:]]+`?([A-Za-z_0-9]+)`?.*/\1/')
        [ -n "${is_seed[$tbl]:-}" ] || continue
        fix_list="${fix_list}UPDATE 种子表 → $tbl：${stmt:0:110}\n"; errors=$((errors+1)) ;;
      replace*)
        tbl=$(printf '%s' "$stmt" | sed -E 's/^[Rr][Ee][Pp][Ll][Aa][Cc][Ee][[:space:]]+[Ii][Nn][Tt][Oo][[:space:]]+`?([A-Za-z_0-9]+)`?.*/\1/')
        [ -n "${is_seed[$tbl]:-}" ] || continue
        err_list="${err_list}REPLACE INTO 种子表 → $tbl：${stmt:0:110}\n"; errors=$((errors+1)) ;;
    esac
  done <<< "$stmts"
  [ -z "$err_list" ] || { echo "❌ $rel：种子表写入不合规（升级会覆盖/复活项目定制）："; printf '%b' "$err_list" | sed 's/^/    /'; }
  [ -z "$fix_list" ] || { echo "❌ $rel：种子表 UPDATE（一律禁止，纠正走人工核对清单）："; printf '%b' "$fix_list" | sed 's/^/    /'; }

  # 破坏性 DDL 提醒（不阻断）：只认以 DROP/ALTER 开头的语句，避免建表注释里的词样误报
  destructive=$(echo "$stmts" | grep -iE '^(DROP|ALTER)[[:space:]]' \
    | grep -iE 'DROP[[:space:]]+(TABLE|COLUMN)|MODIFY[[:space:]]+COLUMN|CHANGE[[:space:]]+COLUMN' || true)
  if [ -n "$destructive" ]; then
    echo "⚠️  $rel：含破坏性 DDL——按约定单独成文件、头部注释标注、升级前逐项目评估："
    echo "$destructive" | cut -c1-110 | sed 's/^/    /'
    warns=$((warns + 1))
  fi

  # 建表缺 COLLATE（阻断）
  nocollate=$(echo "$stmts" | grep -iE 'CREATE[[:space:]]+TABLE' | grep -ivE 'COLLATE[=_[:space:]]' || true)
  if [ -n "$nocollate" ]; then
    echo "❌ $rel：CREATE TABLE 未显式写 COLLATE（会随服务器默认漂移成 0900）："
    echo "$nocollate" | cut -c1-110 | sed 's/^/    /'
    errors=$((errors + 1))
  fi
done

echo ""
echo "检查文件 ${#files[@]} 个：errors=$errors warns=$warns"
[ "$errors" -eq 0 ] || exit 1
echo "✔ 无违规"
