# 人员管理系统 v1 运维手册（runbook）

> 适用版本：backend `personnel-service` 1.0.0；生产依赖 MySQL 8.0、Redis 7、Nacos 2.2.3、Docker Compose。
> 本文命令均在仓库根目录执行；真实密钥只放在 `.env` / 环境变量 / Nacos，不提交 Git。

## 1. 交付物与拓扑

| 文件 | 用途 |
|---|---|
| `deploy/docker-compose.yml` | mysql / redis / nacos / app / nginx 五服务 |
| `deploy/nginx.conf` | 托管 `frontend/dist`，`/api/` 反代 app |
| `deploy/.env.example` | 环境变量模板（仅占位符） |
| `deploy/nacos/common.yaml` | Nacos shared-configs：日志、JWT 时长、分页、时区 |
| `deploy/nacos/personnel-service.yaml` | 数据源、Redis、端口、权限缓存、改密策略 |
| `scripts/backup.sh` / `restore.sh` | mysqldump 备份 / 校验恢复 |
| `scripts/healthcheck.sh` | `/actuator/health` 探活 |
| `scripts/deploy.sh` | 发布 + 健康检查失败自动回滚 |
| `backend/Dockerfile` | app 镜像（Corretto 8 + curl） |

## 2. 前置条件

- Java 8（Corretto 8）、Maven 3.8.7（构建机）
- Docker 24+ / Docker Compose v2（生产机）
- MySQL 8.0（库/账号已创建）、Redis 7、Nacos 2.2.3
- 生产域名或内网 IP + 对外端口（默认 `30030`，由 `HTTP_PORT` 控制）

## 3. 配置与密钥

1. `cp deploy/.env.example deploy/.env`，填入真实值（至少 `MYSQL_PASSWORD`、`MYSQL_ROOT_PASSWORD`、`REDIS_PASSWORD`、`JWT_SECRET`）。
2. `JWT_SECRET` 至少 32 字节随机值；轮换会使全部 token 失效。
3. dev/prod 使用不同 Nacos namespace；`NACOS_NAMESPACE` 在 `.env` 指定。v1 Compose 默认关闭 Nacos 自带鉴权且仅绑定 `127.0.0.1:8848`；对外暴露前必须开启鉴权并给客户端配置账号。
4. MySQL/Redis/app/Nacos 端口均绑定 `127.0.0.1`，仅 nginx 80 对外；如需远程运维用 SSH 隧道。
4. 禁止把 `.env`、真实密码、JWT 密钥提交到 Git。

## 4. 启动方式

### 4.1 test profile（零外部依赖，验收/排障）

```bash
cd backend && mvn -B -q verify
java -jar target/personnel-service.jar \
  --spring.profiles.active=test --server.port=18080 \
  --spring.cloud.nacos.config.enabled=false
curl -s http://127.0.0.1:18080/actuator/health   # {"status":"UP"}
```

H2 使用 `MODE=MySQL` + `db/migration-h2`；黑名单/限流为进程内实现；关闭 Nacos/Redis 健康检查。

### 4.2 local profile（本机 MySQL/Redis）

```bash
export DB_URL='jdbc:mysql://127.0.0.1:3306/personnel?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true'
export DB_USERNAME=personnel DB_PASSWORD='...' JWT_SECRET='至少32字节'
java -jar backend/target/personnel-service.jar --spring.profiles.active=local
```

`application-local.yml` 关闭 Nacos 并提供本地兜底；数据库迁移仍执行 `db/migration`。

### 4.3 生产（Docker Compose + Nacos）

```bash
cd backend && mvn -B -q -DskipTests package
docker build -t personnel-app:1.0.0 backend
cd deploy && docker compose --env-file .env up -d mysql redis nacos
# 等 Nacos healthy 后导入配置（见 §5）
docker compose --env-file .env up -d app nginx
docker compose ps
```

app 容器关键环境变量：`SPRING_PROFILES_ACTIVE=prod`、`NACOS_ADDR=nacos:8848`、`NACOS_NAMESPACE`、`DB_*`、`REDIS_*`、`JWT_SECRET`、`TOKEN_STORE=redis`、`RATE_LIMIT_STORE=redis`、`FORCE_PASSWORD_CHANGE=true`。
`spring.cloud.compatibility-verifier.enabled=false` 已在 `bootstrap.yml` 固定（SCA 2021.0.5.0 与 Boot 2.7.18）。

## 5. Nacos 配置导入

Nacos 控制台：配置管理 → 新建配置，或使用 OpenAPI：

```bash
NACOS=http://127.0.0.1:8848
NS=public   # 生产改为 prod namespace ID
curl -sS -X POST "$NACOS/nacos/v1/cs/configs" \
  --data-urlencode "dataId=common.yaml" --data-urlencode "group=DEFAULT_GROUP" \
  --data-urlencode "tenant=$NS" --data-urlencode "type=yaml" \
  --data-urlencode "content@deploy/nacos/common.yaml"
curl -sS -X POST "$NACOS/nacos/v1/cs/configs" \
  --data-urlencode "dataId=personnel-service.yaml" --data-urlencode "group=DEFAULT_GROUP" \
  --data-urlencode "tenant=$NS" --data-urlencode "type=yaml" \
  --data-urlencode "content@deploy/nacos/personnel-service.yaml"
```

- `common.yaml` 通过 `shared-configs` 加载；`personnel-service.yaml` 为应用主配置。
- Nacos 中 `${DB_PASSWORD}` / `${REDIS_PASSWORD}` / `${JWT_SECRET}` 由容器环境变量解析。
- 改配置后 app 需重启（v1 未启用自动刷新）；权限缓存 TTL 60 秒，角色变更主动失效。

## 6. 数据库迁移与种子

- Flyway 启动时自动执行 `db/migration/V1__init.sql`、`V2__seed.sql`（MySQL 8），`validate-on-migrate=true`、`clean-disabled=true`。
- 种子：3 部门、5 员工、4 角色、8 权限、4 账号（BCrypt）。生产首登必须改密。
- 禁止 `flyway clean`；回滚数据库使用备份恢复（§7）。
- 手工核对：

```bash
mysql -h127.0.0.1 -upersonnel -p personnel -e \
 "SELECT COUNT(*) FROM employee; SELECT version,success FROM flyway_schema_history;"
```

## 7. 备份与恢复

```bash
# 备份（产出 .sql.gz + .sha256 + .counts）
DB_HOST=127.0.0.1 DB_PORT=3306 DB_NAME=personnel DB_USER=personnel DB_PASSWORD='...' \
  ./scripts/backup.sh

# 恢复（先校验 sha256，再导入并核对关键表行数）
DB_HOST=127.0.0.1 DB_PORT=3306 DB_NAME=personnel DB_USER=personnel DB_PASSWORD='...' \
  ./scripts/restore.sh backups/personnel-YYYYmmdd-HHMMSS.sql.gz
```

- 建议每日全量 + 异地保留；备份文件含业务数据，按敏感数据管理。
- 恢复演练使用独立库（如 `personnel_restore`）验证后再切生产。
- 脚本输出 `BACKUP_OK` / `RESTORE_OK`；行数不一致时 `RESTORE_FAILED` 并非零退出。

## 8. 健康检查

```bash
HEALTHCHECK_URL=http://127.0.0.1:18080/actuator/health ./scripts/healthcheck.sh
```

成功输出 `HEALTH_OK ... {"status":"UP"}`；失败非零退出。Compose 内 app 健康检查使用同一端点。
对外访问经 nginx：`HTTP_PORT`（默认 30030）→ 容器 80；app 宿主端口为 `APP_HOST_PORT`（默认 18080），仅绑定 `127.0.0.1`。

## 9. 发布与回滚

```bash
APP_IMAGE=registry/personnel-app:1.0.1 ./scripts/deploy.sh
```

流程：记录当前容器镜像 → `compose up -d --no-deps app` → 健康检查（默认 30 次 × 2 秒）→ 失败自动把上一镜像 `up` 回来并复检，输出 `ROLLBACK_OK` / `ROLLBACK_FAILED`。
首次发布无上一镜像时回滚跳过，直接失败退出。

## 10. 日志、审计与监控

- 日志：容器 stdout（`docker compose logs -f app`），`X-Request-Id` 与 MDC `requestId` 对应。
- 审计：`audit_log` 只追加；ADMIN 通过 `GET /api/audit-logs` 查询，支持 actor/action/targetType/targetId/from/to。
- 监控：`/actuator/health`；禁止把 actuator 暴露到公网（nginx 仅允许内网段）。
- 告警建议：健康检查失败、登录 429 激增、审计写入失败日志、磁盘/备份失败。

## 11. 安全注意事项

- 生产改密策略 `security.force-password-change=true`；前端首次登录强制引导，后端 test profile 关闭拦截。
- JWT 登出写 Redis 黑名单至 exp；Redis 不可用时登出会失败，应告警。
- 登录失败 5 次锁 15 分钟（username+IP）；代理需正确传 `X-Forwarded-For`。
- 仅 ADMIN 可恢复员工、改角色、查审计；HR 可软删不可恢复；MANAGER 限本部门；EMPLOYEE 仅本人。
- 审计 detail 已排除密码/token/登录用户对象；仍应按敏感数据保护。

## 12. 故障排查

| 现象 | 排查 |
|---|---|
| 启动报 `security.jwt.secret 必须至少 32 字节` | 设置 `JWT_SECRET` |
| 启动报 `Unsupported Database: MySQL 8.0` | 确认 jar 含 `flyway-mysql-8.5.13.jar`（本项目已加依赖） |
| Nacos 连接失败 | 检查 `NACOS_ADDR/NAMESPACE`、网络、Nacos healthy；临时可用 local/test 兜底 |
| Redis 连接失败 | 检查 `REDIS_HOST/PASSWORD`；test/local 用进程内实现 |
| 401 全部请求 | 检查 `Authorization: Bearer`、JWT 过期、是否已登出进黑名单 |
| 403 跨部门 | 正常数据范围；检查 app_user.department_id / employee_id |
| 健康检查失败 | `curl -v /actuator/health`、看 app 日志、DB/Redis/Nacos 依赖 |
| 回滚未生效 | 检查 `deploy/.deploy/previous-image`、镜像是否仍存在、compose 日志 |

## 13. 已知限制

- 本沙箱无 Docker daemon：`deploy.sh` 仅用 PATH 桩验证“健康失败→回滚”，未做真实容器部署。
- Nacos/Redis 未在沙箱启动；生产需按 §4/§5 复跑并做启动冒烟。
- MySQL 演练使用 8.0.33 二进制包（非包管理器安装），备份工具为 MariaDB 10.11.19 客户端；真实生产建议同版本 mysqldump。
- H2 与 MySQL 在排序/时间精度/大小写上存在差异；H2 结果不能替代 MySQL 8 验证。
- `must_change_password` 由前端强制引导，后端 test profile 不拦截；生产如需硬拦截需在网关/过滤器补充。

## 11. 自动化发布与部署脚本（供 LOOP 节点调用）

> 两个脚本都只从环境变量读取凭据，不把 token/密码写入仓库、git 配置或 remote URL。

### 11.1 `scripts/publish-github.sh`

| 变量 | 必填 | 说明 |
|---|---|---|
| `GITHUB_TOKEN` | 是 | 有 `repo` 权限的 token，仅进程内使用 |
| `BRANCH` | 否 | 默认当前分支；禁止 main/master |
| `BASE` | 否 | 默认 `main` |
| `REPO_SLUG` | 否 | 默认 `jiageli/person-demo` |
| `PR_TITLE` / `PR_BODY_FILE` | 否 | PR 标题/正文文件 |

```bash
GITHUB_TOKEN=*** BRANCH=feature/xxx BASE=main ./scripts/publish-github.sh
```

幂等行为：PR 已 open → `PR_EXISTS`；已合并且分支无新提交 → `PR_MERGED`；否则创建并输出 `PR_CREATED`。

### 11.2 `scripts/deploy-server.sh`

| 变量 | 必填 | 默认 |
|---|---|---|
| `DEPLOY_HOST` | 是 | - |
| `DEPLOY_PORT` | 否 | `30000` |
| `DEPLOY_USER` | 否 | `root` |
| `DEPLOY_DIR` | 否 | `/data/lixiangjia/dsh/project/person-demo` |
| `DEPLOY_SSH_KEY` | 否 | `$HOME/.ssh/id_ed25519` |
| `HTTP_PORT` / `APP_HOST_PORT` | 否 | `30030` / `18080` |
| `APP_TAG` | 否 | `personnel-app:1.0.0` |
| `SMOKE_ADMIN_USER` / `SMOKE_ADMIN_PASSWORD` | 否 | 设置后追加登录冒烟 |

```bash
DEPLOY_HOST=36.137.99.178 DEPLOY_SSH_KEY=/root/.ssh/id_ed25519 \
HTTP_PORT=30030 APP_HOST_PORT=18080 ./scripts/deploy-server.sh
```

流程：打包 `jar`/`dist`/`deploy`/`scripts` → scp → 服务器 `docker build` → 依赖容器健康 → `--force-recreate app` → nginx → 健康/首页/匿名 401/登录冒烟。目标机 `deploy/.env` 必须已存在，脚本不会创建或覆盖。
