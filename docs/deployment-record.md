# 生产部署记录（2026-12-01）

> 本文件记录一次真实的服务器部署与验证结果，不含任何密码/JWT 密钥。

## 1. 目标环境

| 项 | 值 |
|---|---|
| 服务器 | `36.137.99.178`，SSH 端口 `30000` |
| 系统 | BigCloud Enterprise Linux 22.10 LTS，Docker 28.3.2，Docker Compose v5.6.1 |
| 工作目录 | `/data/lixiangjia/dsh/project/person-demo` |
| 对外访问 | `http://36.137.99.178:30030/` |
| 对外端口 | 30030 → nginx:80（`HTTP_PORT`） |
| app 宿主端口 | `127.0.0.1:18080` → 容器 8080（`APP_HOST_PORT`） |
| MySQL / Redis / Nacos | 仅绑定 `127.0.0.1`（3306 / 6379 / 8848、9848） |

## 2. 部署拓扑与产物

- Compose 五服务：`personnel-mysql`（mysql:8.0）、`personnel-redis`（redis:7）、`personnel-nacos`（nacos/nacos-server:v2.2.3）、`personnel-app`（personnel-app:1.0.0）、`personnel-nginx`（nginx:1.25-alpine）。
- 镜像：`personnel-app:1.0.0`，由 `backend/Dockerfile`（`FROM amazoncorretto:8-alpine`）构建，
  运行 `openjdk version "1.8.0_514"`（Amazon Corretto 8），与需求指定运行时一致。
- Nacos：新建命名空间 `personnel-prod`，导入 `common.yaml` 与 `personnel-service.yaml`。
- 密钥：`deploy/.env`（权限 600）由服务器本地生成，未提交 Git；仓库仅保留 `.env.example`。

## 3. 端口让位

`30030` 原由 `pdm-11-pdm-portal` 占用且为安全组唯一放行的业务端口。按用户指示已停止该容器：

```bash
docker stop pdm-11-pdm-portal
```

恢复命令（会重新占用 30030，需先停本系统 nginx）：

```bash
docker stop personnel-nginx && docker start pdm-11-pdm-portal
```

## 4. 部署与验证结果（2026-12-01 22:32–22:40）

Flyway 在 MySQL 8.0 上自动执行 `V1__init.sql`、`V2__seed.sql`，2 个迁移 `success=1`，种子员工 5 人。

通过 `http://36.137.99.178:30030` 实测：

| 用例 | 结果 |
|---|---|
| `GET /` | 200，标题「人员管理系统」 |
| 匿名 `GET /api/employees` | 401 UNAUTHORIZED |
| `admin / Admin@12345` 登录 | 200，`tokenType=Bearer`、`expiresIn=28800`、`mustChangePassword=true` |
| ADMIN 员工列表 | 200，`total=5`，`page=1`、`size=20` |
| EMPLOYEE 列表 | 200，仅本人 1 条 |
| EMPLOYEE `DELETE /api/employees/1` | 403 FORBIDDEN |
| MANAGER 列表 | 200，仅部门 1 共 2 条 |
| MANAGER 跨部门 `GET /api/employees/5` | 403 FORBIDDEN |
| HR 新增 | 201，`Location: /api/employees/6` |
| HR 重复工号 | 409 EMPLOYEE_NO_DUPLICATED |
| HR 非法邮箱 | 400 VALIDATION_FAILED |
| HR 删除 | 204 |
| 不存在 `GET /api/employees/9999` | 404 |
| CSV 导出 | 200，UTF-8 BOM，8 列表头 |
| 审计查询（ADMIN） | 200，含 CREATE / DELETE / EXPORT |
| 连续错误密码第 6 次 | 429 RATE_LIMITED（前 5 次均 401） |
| 登出 | 204；同一 token 再用 401（Redis 黑名单生效） |

容器状态：mysql/redis/nacos/app 均 `healthy`，nginx `Up`。

## 5. 已知限制

- 前端为构建产物 `frontend/dist`，未做浏览器级 E2E；仅验证页面可加载与接口契约。
- Nacos 控制台未开启鉴权且仅监听 `127.0.0.1`；对外暴露前必须开启鉴权。
- 备份/恢复脚本已在 MySQL 8 环境完成过演练（见 `ops-report.md`），本次服务器部署未重复执行。
- 首登强制改密目前仅前端引导（review F2），服务端未拦截。
- CSV 导出存在公式注入面（review F4）。
