#!/usr/bin/env bash
# 升级影响清单：项目从迁移版本 A 升到 B 之前，生成区间内每条迁移的影响分类，
# 把"盲盒升级"变成"先看清单再动手"。种子表操作与破坏性 DDL 是升级前必须人工核对的重点。
#
# 用法：bash scripts/upgrade-plan.sh <fromVersion> [toVersion] [track]
#   fromVersion  项目当前所在迁移版本号（如 210），取自项目库 flyway_schema_history 的最大值
#   toVersion    目标版本号（默认：本仓库该轨道最新迁移）
#   track        app | core（默认 app）
#
# 输出说明：
#   [SEED]   种子表 INSERT 补缺——守卫保证只插缺失行不覆盖，但项目删过/改名过的行会被重新
#            插回来，人工确认一遍
#   [FIX]    种子表 UPDATE——会直接覆盖项目定制，逐条人工核对（存量迁移常见，新迁移已禁）
#   [DDL]    加表/加列/加索引——additive，一般安全
#   [BREAK]  破坏性 DDL（DROP/ALTER MODIFY）——必须逐条人工评估，必要时单独摘出
#   [DML]    非种子表的普通数据迁移——一般安全
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
# shellcheck source=lib/seed-tables.sh
. "$ROOT/scripts/lib/seed-tables.sh"

from="$1"
to="${2:-}"
track="${3:-app}"

case "$track" in
  app) dir="$ROOT/backend/app/src/main/resources/db/migration" ;;
  core) dir="$ROOT/backend/cornerstone-core/src/main/resources/cornerstone/migration" ;;
  *) echo "未知轨道：$track（可选 app|core）" >&2; exit 2 ;;
esac

if [ -z "$to" ]; then
  to=$(ls "$dir" | grep -oE '^V[0-9]+' | grep -oE '[0-9]+' | sort -n | tail -1)
fi
if ! [[ "$from" =~ ^[0-9]+$ ]] || ! [[ "$to" =~ ^[0-9]+$ ]]; then
  echo "用法：bash scripts/upgrade-plan.sh <fromVersion> [toVersion] [track]" >&2
  exit 2
fi

seed_re="($(printf '%s|' "${SEED_TABLES[@]}" | sed 's/|$//'))"

echo "升级影响清单：$track 轨道 V$from → V$to（共 $((to - from)) 个版本）"
echo "重点核对：[SEED] 种子表写入（项目改过同表配置要人工确认）、[BREAK] 破坏性 DDL"
echo ""

counts_seed=0; counts_fix=0; counts_break=0; counts_ddl=0; counts_dml=0
for f in $(ls "$dir" | grep -E "^V[0-9]+__.*\.sql$" | sort -t V -k2 -n); do
  v=$(echo "$f" | grep -oE '^V[0-9]+' | grep -oE '[0-9]+')
  [ "$v" -le "$from" ] && continue
  [ "$v" -gt "$to" ] && break
  path="$dir/$f"

  tags=""
  # 种子表操作分两类：INSERT（补缺，需看守卫）与 UPDATE（覆盖，升级前必须人工核对）
  ins_seed=$(grep -oiE '^[[:space:]]*INSERT[[:space:]]+(IGNORE[[:space:]]+)?INTO[[:space:]]+`?([a-z_0-9]+)`?' "$path" \
    | sed -E 's/.*[[:space:]]`?([A-Za-z_0-9]+)`?$/\1/' | sort -uf \
    | grep -iE "^$seed_re\$" | tr '\n' ',' | sed 's/,$//' || true)
  upd_seed=$(grep -oiE '^[[:space:]]*UPDATE[[:space:]]+`?([a-z_0-9]+)`?' "$path" \
    | sed -E 's/.*[[:space:]]`?([A-Za-z_0-9]+)`?$/\1/' | sort -uf \
    | grep -iE "^$seed_re\$" | tr '\n' ',' | sed 's/,$//' || true)
  guards=$(grep -icE 'where[[:space:]]+not[[:space:]]+exists|insert[[:space:]]+ignore' "$path" || true)
  guard_note=""
  [ -n "$ins_seed" ] && { tags="$tags[SEED:$ins_seed] "; counts_seed=$((counts_seed+1)); }
  [ -n "$ins_seed" ] && [ "$guards" -eq 0 ] && guard_note="  << INSERT 无守卫，违反种子纪律（migration-lint 看详情）>>"
  [ -n "$upd_seed" ] && { tags="$tags[FIX:$upd_seed] "; counts_fix=$((counts_fix+1)); }

  break_ddl=$(grep -iE 'DROP[[:space:]]+(TABLE|COLUMN)|MODIFY[[:space:]]+COLUMN|CHANGE[[:space:]]+COLUMN' "$path" | head -3 || true)
  [ -n "$break_ddl" ] && { tags="$tags[BREAK] "; counts_break=$((counts_break+1)); }

  add_ddl=$(grep -icE '^\s*(CREATE[[:space:]]+(TABLE|INDEX|UNIQUE[[:space:]]+INDEX)|ALTER[[:space:]]+)' "$path" || true)
  [ "$add_ddl" -gt 0 ] && [ -z "$break_ddl" ] && { tags="$tags[DDL] "; counts_ddl=$((counts_ddl+1)); }

  [ -z "$ins_seed" ] && [ -z "$upd_seed" ] && [ -z "$break_ddl" ] && [ "$add_ddl" -eq 0 ] && { tags="[DML] "; counts_dml=$((counts_dml+1)); }

  echo "V$v  $tags$guard_note"
  [ -n "$break_ddl" ] && echo "$break_ddl" | cut -c1-120 | sed 's/^/      /'
done

echo ""
echo "汇总：种子补缺 $counts_seed | 种子改写(人工核对) $counts_fix | 破坏性 $counts_break | 普通DDL $counts_ddl | 数据迁移 $counts_dml"
echo "升级顺序约定：备份 → 本清单人工核对（SEED/FIX/BREAK 逐条过）→ 干净库回放到目标版本 → 升级 → 新功能默认关闭（菜单 visible=0、功能不绑角色），验收后再开"
